import assert from 'node:assert/strict';
import { once } from 'node:events';
import { createServer } from 'node:http';
import test from 'node:test';
import { createRizoServer } from './server.mjs';

const RequestId = '44c855e4-4c73-4d59-ac76-6eeae3ae29ae';
const JobId = 'stt_test_1';
const upload = {
  method: 'POST',
  headers: { 'Content-Type': 'audio/mp4', 'Idempotency-Key': RequestId },
  body: new Uint8Array([0, 17, 32]),
};

async function listen(t, server) {
  server.listen(0, '127.0.0.1');
  await once(server, 'listening');
  t.after(() => new Promise(resolve => server.close(resolve)));
  return 'http://127.0.0.1:' + server.address().port;
}

test('uploads Uzbek audio with a stable id and pulls the unmodified text', async t => {
  const requests = [];
  const provider = await listen(t, createServer(async (request, response) => {
    if (request.method === 'POST') {
      const form = await new Request('http://localhost', {
        method: request.method,
        headers: request.headers,
        body: request,
        duplex: 'half',
      }).formData();
      requests.push({
        path: request.url,
        key: request.headers.authorization,
        id: request.headers['idempotency-key'],
        language: form.get('language'),
        speakers: form.get('include_speakers'),
        bytes: Array.from(new Uint8Array(await form.get('audio').arrayBuffer())),
      });
      response.writeHead(202, { 'Content-Type': 'application/json' });
      return response.end(JSON.stringify({ id: JobId, status: 'queued' }));
    }
    requests.push(request.url);
    const processing = requests.length === 2;
    response.writeHead(200, { 'Content-Type': 'application/json', 'Retry-After': '2' });
    response.end(JSON.stringify(processing
      ? { status: 'processing' }
      : { status: 'completed', transcript: 'Nasos 0021-2', audio_url: 'https://private.invalid' }));
  }));
  const base = await listen(t, createRizoServer({ apiKey: 'local-test', voiceLabUrl: provider }));
  const submitted = await fetch(base + '/transcriptions', upload);
  assert.equal(submitted.status, 202);
  assert.deepEqual(await submitted.json(), { id: JobId });
  const processing = await fetch(base + '/transcriptions/' + JobId);
  assert.equal(processing.headers.get('retry-after'), '2');
  assert.deepEqual(await processing.json(), { status: 'processing' });
  const completed = await fetch(base + '/transcriptions/' + JobId);
  assert.deepEqual(await completed.json(), { status: 'completed', text: 'Nasos 0021-2' });
  assert.deepEqual(requests, [
    { path: '/v1/stt', key: 'Bearer local-test', id: RequestId, language: 'uz', speakers: 'false', bytes: [0, 17, 32] },
    '/v1/stt/transcriptions/' + JobId,
    '/v1/stt/transcriptions/' + JobId,
  ]);
});

test('reports an unconfigured provider without making an upstream request', async t => {
  const base = await listen(t, createRizoServer({}));
  const result = await fetch(base + '/transcriptions', upload);
  assert.equal(result.status, 503);
  assert.deepEqual(await result.json(), { error: 'provider_not_configured' });
});

test('propagates a failed recognition job as a user-recoverable error', async t => {
  const provider = await listen(t, createServer((_, response) => {
    response.end(JSON.stringify({ id: JobId, status: 'failed' }));
  }));
  const base = await listen(t, createRizoServer({ apiKey: 'local-test', voiceLabUrl: provider }));
  const result = await fetch(base + '/transcriptions/' + JobId);
  assert.equal(result.status, 422);
  assert.deepEqual(await result.json(), { error: 'transcription_failed' });
});

test('restricts the Wi-Fi listener to configured client addresses', async t => {
  const blocked = await listen(t, createRizoServer({ allowedClients: new Set(['192.168.1.20']) }));
  const denied = await fetch(blocked + '/health');
  assert.equal(denied.status, 403);
  assert.deepEqual(await denied.json(), { error: 'device_not_allowed' });

  const allowed = await listen(t, createRizoServer({ allowedClients: new Set(['127.0.0.1']) }));
  const accepted = await fetch(allowed + '/health');
  assert.equal(accepted.status, 200);
  assert.deepEqual(await accepted.json(), { provider: 'VoiceLab', configured: false });
});

test('identifies an incomplete response and retrieves the same transcription on retry', async t => {
  let checks = 0;
  const provider = await listen(t, createServer((request, response) => {
    assert.equal(request.method, 'GET');
    assert.equal(request.url, '/v1/stt/transcriptions/' + JobId);
    checks++;
    response.end(JSON.stringify(checks === 1
      ? { id: JobId, status: 'completed', transcript: null }
      : { id: JobId, status: 'completed', transcript: 'Nasos 200-2' }));
  }));
  const base = await listen(t, createRizoServer({ apiKey: 'local-test', voiceLabUrl: provider }));
  const url = base + '/transcriptions/' + JobId;
  const first = await fetch(url);
  assert.equal(first.status, 502);
  assert.deepEqual(await first.json(), {
    error: 'invalid_provider_response',
    diagnostic: 'voicelab_missing_transcript',
  });
  const second = await fetch(url);
  assert.equal(second.status, 200);
  assert.deepEqual(await second.json(), { status: 'completed', text: 'Nasos 200-2' });
});

test('reuses the Android request ID when an upload is sent again', async t => {
  const keys = [];
  const provider = await listen(t, createServer(async (request, response) => {
    keys.push(request.headers['idempotency-key']);
    for await (const chunk of request) {
      // Drain the multipart upload before responding.
    }
    if (keys.length === 1) {
      response.writeHead(503).end();
    } else {
      response.writeHead(202).end(JSON.stringify({ id: JobId }));
    }
  }));
  const base = await listen(t, createRizoServer({ apiKey: 'local-test', voiceLabUrl: provider }));

  const first = await fetch(base + '/transcriptions', upload);
  assert.equal(first.status, 503);
  assert.deepEqual(await first.json(), { error: 'provider_unavailable' });
  const retry = await fetch(base + '/transcriptions', upload);
  assert.equal(retry.status, 202);
  assert.deepEqual(await retry.json(), { id: JobId });
  assert.deepEqual(keys, [RequestId, RequestId]);
});

test('rejects invalid upload requests before forwarding and preserves the provider error contract', async t => {
  let providerCalls = 0;
  const provider = await listen(t, createServer(async (request, response) => {
    providerCalls++;
    for await (const chunk of request) {
      // Drain the multipart upload before responding.
    }
    response.writeHead(422).end();
  }));
  const endpoint = (await listen(t, createRizoServer({ apiKey: 'local-test', voiceLabUrl: provider }))) + '/transcriptions';
  const invalidId = await fetch(endpoint, {
    ...upload,
    headers: { 'Content-Type': 'application/octet-stream', 'Idempotency-Key': 'invalid-id' },
  });
  assert.equal(invalidId.status, 400);
  assert.deepEqual(await invalidId.json(), { error: 'invalid_request_id' });

  const invalidMedia = await fetch(endpoint, {
    ...upload,
    headers: { ...upload.headers, 'Content-Type': 'application/octet-stream' },
  });
  assert.equal(invalidMedia.status, 415);
  assert.deepEqual(await invalidMedia.json(), { error: 'invalid_audio' });

  const missingAudio = await fetch(endpoint, { ...upload, body: new Uint8Array() });
  assert.equal(missingAudio.status, 400);
  assert.deepEqual(await missingAudio.json(), { error: 'missing_audio' });
  assert.equal(providerCalls, 0);

  const rejected = await fetch(endpoint, upload);
  assert.equal(rejected.status, 422);
  assert.deepEqual(await rejected.json(), { error: 'invalid_audio' });
  assert.equal(providerCalls, 1);
});
