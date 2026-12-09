package com.example.rizoustanofkaai.voice.data

import android.util.Log
import com.example.rizoustanofkaai.voice.domain.RecordedAudio
import com.example.rizoustanofkaai.voice.domain.TranscriptionException
import com.example.rizoustanofkaai.voice.domain.TranscriptionFailure
import com.example.rizoustanofkaai.voice.domain.TranscriptionRepository
import com.example.rizoustanofkaai.voice.domain.TranscriptionStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import okio.source
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

internal suspend fun <T> retryTemporaryTranscription(action: suspend () -> T): T {
    try {
        return action()
    } catch (error: TranscriptionException) {
        delay(error.retryDelayMillis ?: throw error)
    }
    return action()
}

internal class RizoTranscriptionRepository(private val baseUrl: String) : TranscriptionRepository {
    private val http = OkHttpClient.Builder()
        .callTimeout(16, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    override suspend fun submit(audio: RecordedAudio, requestId: String): String = retryTemporaryTranscription {
        val (result) = request("submit", "/transcriptions") {
            header("Idempotency-Key", requestId)
            post(AudioRequestBody(audio))
        }
        result.optString("id").takeIf(validJobId::matches)
            ?: protocolError("submit", "missing_job_id")
    }

    override suspend fun status(jobId: String): TranscriptionStatus = retryTemporaryTranscription {
        val (result, delayMs) = request("status", "/transcriptions/$jobId")
        when (result.optString("status")) {
            "queued", "processing" -> TranscriptionStatus.InProgress(delayMs)
            "completed" -> {
                val text = result.opt("text") as? String
                    ?: protocolError("status", "missing_text")
                TranscriptionStatus.Completed(text)
            }
            else -> protocolError("status", "unknown_job_status")
        }
    }

    private suspend fun request(
        operation: String,
        path: String,
        configure: Request.Builder.() -> Unit = {},
    ): Pair<JSONObject, Long> = withContext(Dispatchers.IO) {
        if (baseUrl.isBlank()) throw TranscriptionException(TranscriptionFailure.Configuration)
        val request = Request.Builder().url(baseUrl + path).apply(configure).build()

        try {
            http.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                val json = try { JSONObject(body) } catch (_: JSONException) { null }
                if (!response.isSuccessful) {
                    val code = json?.optString("error")?.takeIf(errorCode::matches).orEmpty()
                    val diagnostic = json?.optString("diagnostic")?.takeIf(errorCode::matches).orEmpty()
                    Log.w(LogTag, "$operation: HTTP ${response.code} $code $diagnostic")
                    throw providerException(code, response.code)
                }
                val retrySeconds = response.header("Retry-After")?.toLongOrNull()?.coerceIn(1, 10) ?: 1
                (json ?: protocolError(operation, "non_json_response")) to retrySeconds * 1000
            }
        } catch (error: IOException) {
            Log.w(LogTag, "$operation: ${error.javaClass.simpleName}")
            throw temporary(TranscriptionFailure.Connection)
        }
    }

    private fun providerException(code: String, httpStatus: Int): TranscriptionException = when (code) {
        "provider_not_configured", "provider_credentials" -> TranscriptionException(TranscriptionFailure.Configuration)
        "provider_credits" -> TranscriptionException(TranscriptionFailure.Credits)
        "provider_busy" -> TranscriptionException(TranscriptionFailure.Busy)
        "provider_unavailable", "internal_error" -> temporary(TranscriptionFailure.ServiceUnavailable)
        "invalid_provider_response" -> temporary(TranscriptionFailure.UnreadableResponse)
        "device_not_allowed" -> TranscriptionException(TranscriptionFailure.DeviceNotAllowed)
        "transcription_failed", "invalid_audio", "audio_too_large", "missing_audio" ->
            TranscriptionException(TranscriptionFailure.NoSpeech)
        "conflicting_audio", "job_missing" -> TranscriptionException(TranscriptionFailure.RecordingRequired)
        else -> when (httpStatus) {
            408 -> temporary(TranscriptionFailure.Connection)
            429 -> TranscriptionException(TranscriptionFailure.Busy)
            500, 502, 503, 504 -> temporary(TranscriptionFailure.ServiceUnavailable)
            else -> TranscriptionException(TranscriptionFailure.UnreadableResponse)
        }
    }

    private fun protocolError(operation: String, reason: String): Nothing {
        Log.w(LogTag, "$operation: $reason")
        throw temporary(TranscriptionFailure.UnreadableResponse)
    }

    private fun temporary(failure: TranscriptionFailure) = TranscriptionException(failure, retryDelayMillis = 1_000L)

    private class AudioRequestBody(private val audio: RecordedAudio) : RequestBody() {
        override fun contentType() = AudioMimeType

        override fun contentLength(): Long = audio.length

        override fun writeTo(sink: BufferedSink) {
            audio.openStream().source().use { sink.writeAll(it) }
        }
    }

    private companion object {
        const val LogTag = "RizoTranscription"
        val AudioMimeType = "audio/mp4".toMediaType()
        val validJobId = Regex("stt_[A-Za-z0-9_-]{1,96}")
        val errorCode = Regex("[a-z0-9_]{1,64}")
    }
}
