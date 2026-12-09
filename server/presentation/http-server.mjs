import { createServer } from 'node:http';
import { isTranscriptionId, MAX_AUDIO_BYTES, TranscriptionError } from '../domain/transcription.mjs';

const statusByError = new Map([
  ['missing_audio', 400],
  ['invalid_request_id', 400],
  ['invalid_audio_body', 400],
  ['job_missing', 404],
  ['conflicting_audio', 409],
  ['audio_too_large', 413],
  ['unsupported_audio_type', 415],
  ['provider_rejected_audio', 422],
  ['transcription_failed', 422],
  ['provider_busy', 429],
  ['invalid_provider_response', 502],
  ['provider_unavailable', 503],
  ['provider_not_configured', 503],
  ['provider_credentials', 503],
  ['provider_credits', 503],
]);
const invalidAudioErrors = new Set(['invalid_audio_body', 'unsupported_audio_type', 'provider_rejected_audio']);
const transcriptionsPath = '/transcriptions';

function json(response, status, body, headers = {}) {
  response.writeHead(status, {
    'Content-Type': 'application/json; charset=utf-8',
    'Cache-Control': 'no-store',
    ...headers,
  });
  response.end(JSON.stringify(body));
}

async function readAudio(request) {
  if (request.headers['content-type'] !== 'audio/mp4') {
    throw new TranscriptionError('unsupported_audio_type');
  }
  const length = Number(request.headers['content-length']);
  if (!Number.isSafeInteger(length) || length < 1) throw new TranscriptionError('missing_audio');
  if (length > MAX_AUDIO_BYTES) throw new TranscriptionError('audio_too_large');

  const chunks = [];
  for await (const chunk of request) chunks.push(chunk);
  const audio = Buffer.concat(chunks);
  if (audio.length !== length) throw new TranscriptionError('invalid_audio_body');
  return audio;
}

export function createHttpServer({ transcriptions, allowedClients, getLanAddress }) {
  return createServer({ requestTimeout: 15_000, headersTimeout: 10_000 }, async (request, response) => {
    try {
      if (allowedClients && !allowedClients.has(request.socket.remoteAddress)) {
        return json(response, 403, { error: 'device_not_allowed' });
      }
      if (request.method === 'GET' && request.url === '/health') {
        return json(response, 200, {
          provider: 'VoiceLab',
          configured: transcriptions.configured,
          lanAddress: getLanAddress?.(),
        });
      }
      if (request.method === 'POST' && request.url === transcriptionsPath) {
        const job = await transcriptions.submit(request.headers['idempotency-key'], () => readAudio(request));
        return json(response, 202, job);
      }

      const jobPath = transcriptionsPath + '/';
      if (request.method === 'GET' && request.url?.startsWith(jobPath)) {
        const jobId = request.url.slice(jobPath.length);
        if (isTranscriptionId(jobId)) {
          const { retryAfter, ...result } = await transcriptions.status(jobId);
          if (result.status !== 'completed') {
            return json(response, 200, result, { 'Retry-After': retryAfter || '1' });
          }
          return json(response, 200, result);
        }
      }
      return json(response, 404, { error: 'route_missing' });
    } catch (error) {
      if (response.destroyed) return;
      const status = error instanceof TranscriptionError ? statusByError.get(error.code) : undefined;
      if (!status) return json(response, 500, { error: 'internal_error' });
      return json(response, status, {
        error: invalidAudioErrors.has(error.code) ? 'invalid_audio' : error.code,
        diagnostic: error.diagnostic,
      });
    }
  });
}
