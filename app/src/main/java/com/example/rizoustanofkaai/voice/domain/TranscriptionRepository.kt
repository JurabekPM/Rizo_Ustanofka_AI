package com.example.rizoustanofkaai.voice.domain

internal interface TranscriptionRepository {
    suspend fun submit(audio: RecordedAudio, requestId: String): String
    suspend fun status(jobId: String): TranscriptionStatus
}

internal sealed interface TranscriptionStatus {
    data class InProgress(val retryAfterMillis: Long) : TranscriptionStatus
    data class Completed(val text: String) : TranscriptionStatus
}

internal enum class TranscriptionFailure(val canRetry: Boolean = true) {
    Connection,
    Configuration,
    Credits,
    Busy,
    ServiceUnavailable,
    UnreadableResponse,
    DeviceNotAllowed,
    Timeout,
    NoSpeech(canRetry = false),
    RecordingRequired(canRetry = false),
}

internal class TranscriptionException(
    val failure: TranscriptionFailure,
    val retryDelayMillis: Long? = null,
) : Exception()
