package com.example.rizoustanofkaai

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class TranscriptionRetryTest {
    @Test
    fun repeatsTheSameOperationAfterATemporaryResponse() = runBlocking {
        val requestId = "stable-recording-id"
        val requests = mutableListOf<String>()
        val result = retryTemporaryTranscription {
            requests += requestId
            if (requests.size == 1) throw TranscriptionError(R.string.server_response_error, true, 0L)
            "Nasos 200-2"
        }
        assertEquals("Nasos 200-2", result)
        assertEquals(listOf(requestId, requestId), requests)
    }

    @Test
    fun reportsPersistentErrorsAfterOneRetry() = runBlocking {
        var attempts = 0
        val error = TranscriptionError(R.string.server_response_error, true, 0L)
        val result = runCatching {
            retryTemporaryTranscription {
                attempts++
                throw error
            }
        }
        assertSame(error, result.exceptionOrNull())
        assertEquals(2, attempts)
    }

    @Test
    fun skipsAutomaticRetryForPersistentConfigurationErrors() = runBlocking {
        var attempts = 0
        val error = TranscriptionError(R.string.provider_setup, true)
        val result = runCatching {
            retryTemporaryTranscription {
                attempts++
                throw error
            }
        }
        assertSame(error, result.exceptionOrNull())
        assertEquals(1, attempts)
    }
}
