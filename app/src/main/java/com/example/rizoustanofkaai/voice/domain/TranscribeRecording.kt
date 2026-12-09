package com.example.rizoustanofkaai.voice.domain

import kotlinx.coroutines.delay
import java.util.UUID

internal class PendingTranscription(private val audio: RecordedAudio) : AutoCloseable {
    private val requestId: String = UUID.randomUUID().toString()
    private var jobId: String? = null

    suspend fun job(repository: TranscriptionRepository): String =
        jobId ?: repository.submit(audio, requestId).also { jobId = it }

    override fun close() = audio.close()
}

internal class TranscribeRecording(
    private val repository: TranscriptionRepository,
    private val nowMillis: () -> Long = { System.nanoTime() / 1_000_000L },
    private val wait: suspend (Long) -> Unit = { delay(it) },
) {
    suspend operator fun invoke(recording: PendingTranscription): String {
        val id = recording.job(repository)
        val start = nowMillis()
        wait(1_000L)
        while (nowMillis() - start < 30_000L) {
            when (val status = repository.status(id)) {
                is TranscriptionStatus.InProgress -> wait(status.retryAfterMillis)
                is TranscriptionStatus.Completed -> {
                    val name = cleanVoiceProductName(status.text)
                    if (name.isEmpty()) throw TranscriptionException(TranscriptionFailure.NoSpeech)
                    return name
                }
            }
        }
        throw TranscriptionException(TranscriptionFailure.Timeout)
    }
}
