export const MAX_AUDIO_BYTES = 2 * 1024 * 1024;

const REQUEST_ID = /^[\da-f]{8}-[\da-f]{4}-[\da-f]{4}-[\da-f]{4}-[\da-f]{12}$/i;
const JOB_ID = /^stt_[A-Za-z0-9_-]{1,96}$/;

export class TranscriptionError extends Error {
  constructor(code, diagnostic) {
    super(code);
    this.code = code;
    this.diagnostic = diagnostic;
  }
}

export function isTranscriptionId(value) {
  return typeof value === 'string' && JOB_ID.test(value);
}

export function createTranscriptionService(provider) {
  function requireProvider() {
    if (!provider.configured) throw new TranscriptionError('provider_not_configured');
  }

  return {
    configured: provider.configured,

    async submit(requestId, readAudio) {
      requireProvider();
      if (typeof requestId !== 'string' || !REQUEST_ID.test(requestId)) {
        throw new TranscriptionError('invalid_request_id');
      }
      const audio = await readAudio();
      if (audio.length < 1) throw new TranscriptionError('missing_audio');
      if (audio.length > MAX_AUDIO_BYTES) throw new TranscriptionError('audio_too_large');
      return provider.submit(audio, requestId);
    },

    async status(jobId) {
      requireProvider();
      const result = await provider.status(jobId);
      if (result.status === 'failed') throw new TranscriptionError('transcription_failed');
      return result;
    },
  };
}
