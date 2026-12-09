package com.example.rizoustanofkaai.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.rizoustanofkaai.R
import com.example.rizoustanofkaai.products.domain.Product
import com.example.rizoustanofkaai.products.domain.ProductExporter
import com.example.rizoustanofkaai.products.domain.ProductRepository
import com.example.rizoustanofkaai.voice.domain.MaximumRecordingMillis
import com.example.rizoustanofkaai.voice.domain.PendingTranscription
import com.example.rizoustanofkaai.voice.domain.TranscribeRecording
import com.example.rizoustanofkaai.voice.domain.TranscriptionException
import com.example.rizoustanofkaai.voice.domain.TranscriptionFailure
import com.example.rizoustanofkaai.voice.domain.VoiceRecorder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.IOException
import java.io.OutputStream
import kotlin.time.TimeSource

internal enum class CapturePhase { Ready, Recording, Transcribing, Retry }

internal data class ProductDraft(
    val text: String,
    val productId: String? = null,
    val fromVoice: Boolean = false,
) {
    val nameToSave: String? get() = Product.nameForSaving(text)
    val nameTooLong: Boolean get() = text.trim().length > Product.MaxNameLength
}

internal data class RizoState(
    val products: List<Product> = emptyList(),
    val capture: CapturePhase = CapturePhase.Ready,
    val seconds: Int = 0,
    val draft: ProductDraft? = null,
    val notice: Int? = null,
    val loading: Boolean = true,
    val loadFailed: Boolean = false,
    val writing: Boolean = false,
) {
    val available: Boolean get() = !loading && !loadFailed && !writing
    val canStart: Boolean get() = available && draft == null && capture == CapturePhase.Ready
}

internal class RizoViewModel(
    private val products: ProductRepository,
    private val productExporter: ProductExporter,
    private val recorder: VoiceRecorder,
    private val transcribeRecording: TranscribeRecording,
) : ViewModel() {
    private var pending: PendingTranscription? = null
    private var timer: Job? = null

    var state by mutableStateOf(RizoState())
        private set

    var microphoneLevel by mutableFloatStateOf(0f)
        private set

    init {
        reload()
    }

    fun reload() {
        state = state.copy(loading = true, loadFailed = false, notice = null)
        viewModelScope.launch {
            try {
                val rows = products.load()
                state = state.copy(products = rows, loading = false)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                state = state.copy(loading = false, loadFailed = true, notice = R.string.load_error)
            }
        }
    }

    fun permissionDenied() {
        state = state.copy(notice = R.string.microphone_permission)
    }

    fun localNetworkDenied() {
        state = state.copy(notice = R.string.local_network_permission)
    }

    fun startRecording(): Boolean {
        if (!state.canStart) return false
        return try {
            recorder.start()
            state = state.copy(capture = CapturePhase.Recording, seconds = 0, notice = null)
            val startedAt = TimeSource.Monotonic.markNow()
            timer = viewModelScope.launch {
                while (true) {
                    val elapsed = startedAt.elapsedNow()
                    if (elapsed.inWholeMilliseconds >= MaximumRecordingMillis) break
                    val seconds = elapsed.inWholeSeconds.toInt()
                    if (seconds != state.seconds) state = state.copy(seconds = seconds)
                    microphoneLevel = 0.55f * microphoneLevel + 0.45f * recorder.level()
                    delay(66)
                }
                finishRecording()
            }
            true
        } catch (_: Exception) {
            state = state.copy(notice = R.string.microphone_error)
            false
        }
    }

    fun finishRecording() {
        if (state.capture != CapturePhase.Recording) return
        timer?.cancel()
        microphoneLevel = 0f
        val audio = try {
            recorder.finish()
        } catch (_: Exception) {
            state = state.copy(capture = CapturePhase.Ready, notice = R.string.record_again_error)
            return
        }
        if (audio == null) {
            state = state.copy(capture = CapturePhase.Ready, notice = R.string.hold_to_record_hint)
            return
        }
        pending = PendingTranscription(audio)
        transcribe()
    }

    fun pauseRecording() {
        if (state.capture != CapturePhase.Recording) return
        timer?.cancel()
        microphoneLevel = 0f
        recorder.close()
        state = state.copy(capture = CapturePhase.Ready, notice = R.string.recording_interrupted)
    }

    fun retryRecording() {
        if (state.capture == CapturePhase.Retry) transcribe()
    }

    fun discardRecording() {
        if (state.capture != CapturePhase.Retry) return
        clearRecording()
        state = state.copy(capture = CapturePhase.Ready, notice = null)
    }

    private fun transcribe() {
        val recording = pending ?: return
        state = state.copy(capture = CapturePhase.Transcribing, notice = null)
        viewModelScope.launch {
            try {
                val text = transcribeRecording(recording)
                clearRecording()
                state = state.copy(capture = CapturePhase.Ready, draft = ProductDraft(text, fromVoice = true))
            } catch (error: TranscriptionException) {
                val failure = error.failure
                if (!failure.canRetry) clearRecording()
                state = state.copy(
                    capture = if (failure.canRetry) CapturePhase.Retry else CapturePhase.Ready,
                    notice = failure.messageRes,
                )
            }
        }
    }

    fun openDraft(product: Product? = null) {
        if (!state.canStart) return
        state = state.copy(draft = ProductDraft(product?.name.orEmpty(), product?.id), notice = null)
    }

    fun changeDraft(text: String) {
        val draft = state.draft ?: return
        if (state.writing) return
        state = state.copy(draft = draft.copy(text = text), notice = null)
    }

    fun closeDraft() {
        if (!state.writing) state = state.copy(draft = null, notice = null)
    }

    fun saveDraft() {
        val draft = state.draft ?: return
        val name = draft.nameToSave ?: return
        if (state.available) writeProducts { products.save(draft.productId, name) }
    }

    fun removeProduct() {
        val id = state.draft?.productId ?: return
        if (state.available) writeProducts { products.remove(id) }
    }

    private fun writeProducts(save: suspend () -> List<Product>) {
        state = state.copy(writing = true, notice = null)
        viewModelScope.launch {
            try {
                val saved = save()
                state = state.copy(products = saved, draft = null, writing = false)
            } catch (_: IOException) {
                state = state.copy(writing = false, notice = R.string.save_error)
            }
        }
    }

    fun export(openDestination: () -> OutputStream) {
        val rows = state.products
        if (rows.isEmpty() || !state.available) return
        state = state.copy(writing = true, notice = null)
        viewModelScope.launch {
            val result = try {
                productExporter.export(rows, openDestination)
                R.string.export_success
            } catch (_: IOException) {
                R.string.export_error
            } catch (_: SecurityException) {
                R.string.export_error
            }
            state = state.copy(writing = false, notice = result)
        }
    }

    private fun clearRecording() {
        pending?.close()
        pending = null
    }

    override fun onCleared() {
        recorder.close()
        clearRecording()
    }
}

private val TranscriptionFailure.messageRes: Int
    get() = when (this) {
        TranscriptionFailure.Connection -> R.string.connection_error
        TranscriptionFailure.Configuration -> R.string.provider_setup
        TranscriptionFailure.Credits -> R.string.provider_credits
        TranscriptionFailure.Busy -> R.string.provider_busy
        TranscriptionFailure.ServiceUnavailable -> R.string.server_unavailable
        TranscriptionFailure.UnreadableResponse -> R.string.server_response_error
        TranscriptionFailure.DeviceNotAllowed -> R.string.lan_device_not_allowed
        TranscriptionFailure.Timeout -> R.string.transcription_timeout
        TranscriptionFailure.NoSpeech -> R.string.speech_not_found
        TranscriptionFailure.RecordingRequired -> R.string.record_again_error
    }
