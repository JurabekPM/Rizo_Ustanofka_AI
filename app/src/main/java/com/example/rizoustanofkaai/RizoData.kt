package com.example.rizoustanofkaai

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.util.concurrent.TimeUnit

internal data class Product(val id: String, val name: String)

private val sentencePeriods = Regex("""(?<![\p{L}\p{Nd}])\.|\.(?![\p{L}\p{Nd}])""")
private val nonDecimalCommas = Regex("""(?<!\p{Nd}),|,(?!\p{Nd})""")
private val whitespace = Regex("""\s+""")

internal fun cleanVoiceProductName(text: String): String = text
    .replace(sentencePeriods, " ")
    .replace(nonDecimalCommas, " ")
    .replace(whitespace, " ")
    .trim()

internal class ProductStore(context: Context) {
    private val file = AtomicFile(File(context.filesDir, "products.json"))

    fun read(): List<Product> {
        val bytes = try {
            file.readFully()
        } catch (_: FileNotFoundException) {
            return emptyList()
        }
        val rows = JSONArray(bytes.toString(Charsets.UTF_8))
        return List(rows.length()) { index ->
            val row = rows.getJSONObject(index)
            Product(row.getString("id"), row.getString("name"))
        }
    }

    fun write(products: List<Product>) {
        val rows = JSONArray()
        products.forEach { product ->
            rows.put(JSONObject().put("id", product.id).put("name", product.name))
        }
        val stream = file.startWrite()
        try {
            stream.write(rows.toString().toByteArray(Charsets.UTF_8))
            file.finishWrite(stream)
        } catch (error: IOException) {
            file.failWrite(stream)
            throw error
        }
    }
}

internal class TranscriptionError(
    val messageRes: Int,
    val canRetry: Boolean,
    val retryDelayMs: Long? = null,
) : Exception()

internal suspend fun <T> retryTemporaryTranscription(action: suspend () -> T): T {
    try {
        return action()
    } catch (error: TranscriptionError) {
        delay(error.retryDelayMs ?: throw error)
        return action()
    }
}

internal data class TranscriptionStatus(val text: String?, val delayMs: Long)

internal class TranscriptionClient(private val baseUrl: String) {
    private val http = OkHttpClient.Builder()
        .callTimeout(16, TimeUnit.SECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    suspend fun submit(audio: File, requestId: String): String = retryTemporaryTranscription {
        val (result) = request("submit", "/transcriptions") {
            header("Idempotency-Key", requestId)
            post(audio.asRequestBody("audio/mp4".toMediaType()))
        }
        result.optString("id").takeIf(jobId::matches)
            ?: protocolError("submit", "missing_job_id")
    }

    suspend fun status(id: String): TranscriptionStatus = retryTemporaryTranscription {
        val (result, delayMs) = request("status", "/transcriptions/$id")
        when (result.optString("status")) {
            "queued", "processing" -> TranscriptionStatus(null, delayMs)
            "completed" -> {
                val text = (result.opt("text") as? String)?.let(::cleanVoiceProductName)
                    ?: protocolError("status", "missing_text")
                if (text.isEmpty()) throw TranscriptionError(R.string.speech_not_found, false)
                TranscriptionStatus(text, 0)
            }
            else -> protocolError("status", "unknown_job_status")
        }
    }

    private suspend fun request(
        operation: String,
        path: String,
        configure: Request.Builder.() -> Unit = {},
    ): Pair<JSONObject, Long> = withContext(Dispatchers.IO) {
        if (baseUrl.isBlank()) throw TranscriptionError(R.string.provider_setup, true)
        val request = Request.Builder().url(baseUrl + path).apply(configure).build()

        try {
            http.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                val json = try { JSONObject(body) } catch (_: JSONException) { null }
                if (!response.isSuccessful) {
                    val code = json?.optString("error")?.takeIf(errorCode::matches).orEmpty()
                    val diagnostic = json?.optString("diagnostic")?.takeIf(errorCode::matches).orEmpty()
                    Log.w(LogTag, "$operation: HTTP ${response.code} $code $diagnostic")
                    throw providerError(code, response.code)
                }
                val retrySeconds = response.header("Retry-After")?.toLongOrNull()?.coerceIn(1, 10) ?: 1
                (json ?: protocolError(operation, "non_json_response")) to retrySeconds * 1000
            }
        } catch (error: IOException) {
            Log.w(LogTag, "$operation: ${error.javaClass.simpleName}")
            throw TranscriptionError(R.string.connection_error, true, RetryDelayMs)
        }
    }

    private fun providerError(code: String, httpStatus: Int): TranscriptionError = when (code) {
        "provider_not_configured", "provider_credentials" -> TranscriptionError(R.string.provider_setup, true)
        "provider_credits" -> TranscriptionError(R.string.provider_credits, true)
        "provider_busy" -> TranscriptionError(R.string.provider_busy, true)
        "provider_unavailable", "internal_error" -> TranscriptionError(R.string.server_unavailable, true, RetryDelayMs)
        "invalid_provider_response" -> TranscriptionError(R.string.server_response_error, true, RetryDelayMs)
        "device_not_allowed" -> TranscriptionError(R.string.lan_device_not_allowed, true)
        "transcription_failed", "invalid_audio", "audio_too_large", "missing_audio" -> TranscriptionError(R.string.speech_not_found, false)
        "conflicting_audio", "job_missing" -> TranscriptionError(R.string.record_again_error, false)
        else -> when (httpStatus) {
            408 -> TranscriptionError(R.string.connection_error, true, RetryDelayMs)
            429 -> TranscriptionError(R.string.provider_busy, true)
            500, 502, 503, 504 -> TranscriptionError(R.string.server_unavailable, true, RetryDelayMs)
            else -> TranscriptionError(R.string.server_response_error, true)
        }
    }

    private fun protocolError(operation: String, reason: String): Nothing {
        Log.w(LogTag, "$operation: $reason")
        throw TranscriptionError(R.string.server_response_error, true, RetryDelayMs)
    }

    private companion object {
        const val LogTag = "RizoTranscription"
        const val RetryDelayMs = 1_000L
        val jobId = Regex("stt_[A-Za-z0-9_-]{1,96}")
        val errorCode = Regex("[a-z0-9_]{1,64}")
    }
}
