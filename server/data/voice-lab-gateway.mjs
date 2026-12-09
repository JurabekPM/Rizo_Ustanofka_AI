import { isTranscriptionId, TranscriptionError } from '../domain/transcription.mjs';

const providerErrors = new Map([
  [400, 'provider_rejected_audio'],
  [401, 'provider_credentials'],
  [402, 'provider_credits'],
  [403, 'provider_credentials'],
  [404, 'job_missing'],
  [409, 'conflicting_audio'],
  [415, 'provider_rejected_audio'],
  [422, 'provider_rejected_audio'],
  [429, 'provider_busy'],
]);

export function createVoiceLabGateway({ apiKey, baseUrl = 'https://api.voicelab.uz' }) {
  async function request(path, options = {}) {
    let response;
    try {
      response = await fetch(`${baseUrl}${path}`, {
        ...options,
        headers: { Authorization: `Bearer ${apiKey}`, ...options.headers },
        redirect: 'error',
        signal: AbortSignal.timeout(12_000),
      });
    } catch {
      throw new TranscriptionError('provider_unavailable');
    }

    if (!response.ok) {
      await response.body?.cancel();
      throw new TranscriptionError(providerErrors.get(response.status) ?? 'provider_unavailable');
    }

    try {
      return { payload: await response.json(), retryAfter: response.headers.get('retry-after') };
    } catch {
      throw new TranscriptionError('invalid_provider_response', 'voicelab_non_json');
    }
  }

  return {
    configured: Boolean(apiKey),

    async submit(audio, requestId) {
      const body = new FormData();
      body.set('audio', new Blob([audio], { type: 'audio/mp4' }), 'product.m4a');
      body.set('language', 'uz');
      body.set('include_speakers', 'false');
      const { payload } = await request('/v1/stt', {
        method: 'POST',
        headers: { 'Idempotency-Key': requestId },
        body,
      });
      if (!isTranscriptionId(payload?.id)) {
        throw new TranscriptionError('invalid_provider_response', 'voicelab_missing_job_id');
      }
      return { id: payload.id };
    },

    async status(jobId) {
      const { payload, retryAfter } = await request(`/v1/stt/transcriptions/${jobId}`);
      switch (payload?.status) {
        case 'queued':
        case 'processing':
          return { status: payload.status, retryAfter };
        case 'completed':
          if (typeof payload.transcript !== 'string') {
            throw new TranscriptionError('invalid_provider_response', 'voicelab_missing_transcript');
          }
          return { status: 'completed', text: payload.transcript };
        case 'failed':
          return { status: 'failed' };
        default:
          throw new TranscriptionError('invalid_provider_response', 'voicelab_unexpected_status');
      }
    },
  };
}
