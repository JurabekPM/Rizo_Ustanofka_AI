import { createServer } from 'node:http';
import { isIPv4 } from 'node:net';
import { pathToFileURL } from 'node:url';

const MAX_AUDIO_BYTES = 2 * 1024 * 1024;
const UUID = /^[\da-f]{8}-[\da-f]{4}-[\da-f]{4}-[\da-f]{4}-[\da-f]{12}$/i;
const JOB_ID = /^stt_[A-Za-z0-9_-]{1,96}$/;

class RequestError extends Error {
  constructor(status, code, diagnostic) {
    super(code);
    this.status = status;
    this.diagnostic = diagnostic;
  }
}

function json(response, status, body, headers = {}) {
  response.writeHead(status, {
    'Content-Type': 'application/json; charset=utf-8',
    'Cache-Control': 'no-store',
    ...headers,
  });
  response.end(JSON.stringify(body));
}

async function readAudio(request) {
  // The Android client sends a known-size file so incomplete uploads can be rejected.
  const length = Number(request.headers['content-length']);
  if (!Number.isSafeInteger(length) || length < 1) {
    throw new RequestError(400, 'missing_audio');
  }
  if (length > MAX_AUDIO_BYTES) throw new RequestError(413, 'audio_too_large');

  const chunks = [];
  for await (const chunk of request) chunks.push(chunk);
  const audio = Buffer.concat(chunks);
  if (audio.length !== length) throw new RequestError(400, 'invalid_audio');
  return audio;
}

export function createRizoServer({
  apiKey,
  voiceLabUrl = 'https://api.voicelab.uz',
  allowedClients,
  getLanAddress,
}) {
  async function callVoiceLab(path, options = {}) {
    let result;
    try {
      result = await fetch(`${voiceLabUrl}${path}`, {
        ...options,
        headers: { Authorization: `Bearer ${apiKey}`, ...options.headers },
        redirect: 'error',
        signal: AbortSignal.timeout(12000),
      });
    } catch {
      throw new RequestError(503, 'provider_unavailable');
    }

    if (!result.ok) {
      await result.body?.cancel();
      if ([401, 403].includes(result.status)) throw new RequestError(503, 'provider_credentials');
      if (result.status === 402) throw new RequestError(503, 'provider_credits');
      if (result.status === 429) throw new RequestError(429, 'provider_busy');
      if (result.status === 409) throw new RequestError(409, 'conflicting_audio');
      if ([400, 415, 422].includes(result.status)) throw new RequestError(422, 'invalid_audio');
      if (result.status === 404) throw new RequestError(404, 'job_missing');
      throw new RequestError(503, 'provider_unavailable');
    }

    try {
      return { payload: await result.json(), retryAfter: result.headers.get('retry-after') };
    } catch {
      throw new RequestError(502, 'invalid_provider_response', 'voicelab_non_json');
    }
  }

  return createServer({ requestTimeout: 15000, headersTimeout: 10000 }, async (request, response) => {
    try {
      if (allowedClients && !allowedClients.has(request.socket.remoteAddress)) {
        return json(response, 403, { error: 'device_not_allowed' });
      }
      if (request.method === 'GET' && request.url === '/health') {
        return json(response, 200, { provider: 'VoiceLab', configured: Boolean(apiKey), lanAddress: getLanAddress?.() });
      }

      if (request.method === 'POST' && request.url === '/transcriptions') {
        if (!apiKey) throw new RequestError(503, 'provider_not_configured');
        const idempotencyKey = request.headers['idempotency-key'];
        if (!UUID.test(idempotencyKey ?? '')) throw new RequestError(400, 'invalid_request_id');
        if (request.headers['content-type'] !== 'audio/mp4') {
          throw new RequestError(415, 'invalid_audio');
        }

        const audio = await readAudio(request);
        const form = new FormData();
        form.set('audio', new Blob([audio], { type: 'audio/mp4' }), 'product.m4a');
        form.set('language', 'uz');
        form.set('include_speakers', 'false');
        const { payload } = await callVoiceLab('/v1/stt', {
          method: 'POST',
          headers: { 'Idempotency-Key': idempotencyKey },
          body: form,
        });
        if (!JOB_ID.test(payload?.id ?? '')) {
          throw new RequestError(502, 'invalid_provider_response', 'voicelab_missing_job_id');
        }
        return json(response, 202, { id: payload.id });
      }

      const jobId = request.url?.match(/^\/transcriptions\/(stt_[A-Za-z0-9_-]{1,96})$/)?.[1];
      if (request.method === 'GET' && jobId) {
        if (!apiKey) throw new RequestError(503, 'provider_not_configured');
        const { payload, retryAfter } = await callVoiceLab(`/v1/stt/transcriptions/${jobId}`);
        switch (payload?.status) {
          case 'queued':
          case 'processing':
            return json(response, 200, { status: payload.status }, {
              'Retry-After': retryAfter || '1',
            });
          case 'completed':
            if (typeof payload.transcript !== 'string') {
              throw new RequestError(502, 'invalid_provider_response', 'voicelab_missing_transcript');
            }
            return json(response, 200, { status: 'completed', text: payload.transcript });
          case 'failed':
            throw new RequestError(422, 'transcription_failed');
          default:
            throw new RequestError(502, 'invalid_provider_response', 'voicelab_unexpected_status');
        }
      }

      return json(response, 404, { error: 'route_missing' });
    } catch (error) {
      if (!response.destroyed) {
        json(response, error instanceof RequestError ? error.status : 500, {
          error: error instanceof RequestError ? error.message : 'internal_error',
          diagnostic: error instanceof RequestError ? error.diagnostic : undefined,
        });
      }
    }
  });
}

function isPrivateAddress(address) {
  if (!isIPv4(address)) return false;
  const [first, second] = address.split('.').map(Number);
  return first === 10 || (first === 192 && second === 168) || (first === 172 && second >= 16 && second <= 31);
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  const apiKey = process.env.VOICELAB_API_KEY?.trim();
  const port = Number(process.env.PORT ?? 8787);
  const lanHost = process.env.RIZO_LAN_HOST?.trim();
  const lanClients = (process.env.RIZO_LAN_CLIENTS || '').split(',').map(value => value.trim()).filter(Boolean);
  const lanPort = 8788;
  if (lanHost && (!isPrivateAddress(lanHost) || !lanClients.length || !lanClients.every(isPrivateAddress))) {
    throw new Error('The Wi-Fi listener requires a private IPv4 address and a list of allowed phones.');
  }

  let lanAddress;
  const server = createRizoServer({ apiKey, getLanAddress: () => lanAddress });
  server.listen(port, '127.0.0.1', () => {
    console.log(`Rizo: http://127.0.0.1:${server.address().port}`);
    if (!apiKey) console.log('VoiceLab kaliti sozlanmagan. Qo‘lda kiritish ishlaydi.');
  });
  if (lanHost) {
    const lanServer = createRizoServer({ apiKey, allowedClients: new Set([lanHost, ...lanClients]) });
    lanServer.on('error', error => console.error('Rizo Wi-Fi listener:', error.code));
    lanServer.listen(lanPort, lanHost, () => {
      lanAddress = `${lanHost}:${lanPort}`;
      console.log(`Rizo Wi-Fi: http://${lanAddress}`);
    });
  }
}
