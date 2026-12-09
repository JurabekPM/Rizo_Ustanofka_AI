package com.example.rizoustanofkaai.voice.domain

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class TranscribeRecordingTest {
    @Test
    fun retryAfterUploadFailureSubmitsTheSameRecordingAndRequestId() = runBlocking {
        val error = TranscriptionException(TranscriptionFailure.Connection)
        val repository = TestRepository()
        repository.submitResult = { throw error }
        val recording = PendingTranscription(TestAudio)
        val transcribe = TranscribeRecording(repository, wait = {})

        assertSame(error, runCatching { transcribe(recording) }.exceptionOrNull())
        repository.submitResult = { "stt_test" }

        assertEquals("Nasos 200-2", transcribe(recording))
        assertEquals(listOf(TestAudio, TestAudio), repository.uploads.map { it.first })
        assertEquals(1, repository.uploads.map { it.second }.distinct().size)
    }

    @Test
    fun retryAfterStatusFailureResumesTheSameJobWithoutUploadingAgain() = runBlocking {
        val error = TranscriptionException(TranscriptionFailure.UnreadableResponse)
        val repository = TestRepository()
        repository.statusResult = { throw error }
        val recording = PendingTranscription(TestAudio)
        val transcribe = TranscribeRecording(repository, wait = {})

        assertSame(error, runCatching { transcribe(recording) }.exceptionOrNull())
        repository.statusResult = { TranscriptionStatus.Completed("Nasos,200-2.") }

        assertEquals("Nasos 200-2", transcribe(recording))
        assertEquals(1, repository.uploads.size)
        assertEquals(listOf("stt_test", "stt_test"), repository.polls)
    }

    @Test
    fun timeoutAllowsRetryingTheExistingJob() = runBlocking {
        val repository = TestRepository()
        repository.statusResult = { TranscriptionStatus.InProgress(10_000L) }
        var now = 0L
        val transcribe = TranscribeRecording(repository, nowMillis = { now }, wait = { now += it })
        val recording = PendingTranscription(TestAudio)

        val error = runCatching { transcribe(recording) }.exceptionOrNull() as? TranscriptionException
        assertEquals(TranscriptionFailure.Timeout, error?.failure)
        assertEquals(3, repository.polls.size)
        repository.statusResult = { TranscriptionStatus.Completed("Nasos 200-2") }

        assertEquals("Nasos 200-2", transcribe(recording))
        assertEquals(1, repository.uploads.size)
        assertEquals(List(4) { "stt_test" }, repository.polls)
    }

    private class TestRepository : TranscriptionRepository {
        val uploads = mutableListOf<Pair<RecordedAudio, String>>()
        val polls = mutableListOf<String>()
        var submitResult: () -> String = { "stt_test" }
        var statusResult: () -> TranscriptionStatus = { TranscriptionStatus.Completed("Nasos 200-2") }

        override suspend fun submit(audio: RecordedAudio, requestId: String): String {
            uploads += audio to requestId
            return submitResult()
        }

        override suspend fun status(jobId: String): TranscriptionStatus {
            polls += jobId
            return statusResult()
        }
    }

    private object TestAudio : RecordedAudio {
        override val length = 0L
        override fun openStream() = byteArrayOf().inputStream()
        override fun close() = Unit
    }
}
