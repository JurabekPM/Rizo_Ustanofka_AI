package com.example.rizoustanofkaai.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.rizoustanofkaai.R
import com.example.rizoustanofkaai.products.domain.Installation
import com.example.rizoustanofkaai.products.domain.InstallationRepository
import com.example.rizoustanofkaai.products.domain.Product
import com.example.rizoustanofkaai.products.domain.ProductExporter
import com.example.rizoustanofkaai.products.domain.ProductRepository
import com.example.rizoustanofkaai.voice.domain.MaximumRecordingMillis
import com.example.rizoustanofkaai.voice.domain.PendingTranscription
import com.example.rizoustanofkaai.voice.domain.ServerAddress
import com.example.rizoustanofkaai.voice.domain.ServerSettings
import com.example.rizoustanofkaai.voice.domain.TranscribeRecording
import com.example.rizoustanofkaai.voice.domain.TranscriptionException
import com.example.rizoustanofkaai.voice.domain.TranscriptionFailure
import com.example.rizoustanofkaai.voice.domain.VoiceRecorder
import com.example.rizoustanofkaai.voice.domain.addressFromServerQr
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
    val installations: List<Installation> = emptyList(),
    val installation: Installation? = null,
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
    val canLeave: Boolean get() = !writing && draft == null && capture == CapturePhase.Ready
    val canStart: Boolean get() = installation != null && available && canLeave
}

internal class RizoViewModel(
    private val installations: InstallationRepository,
    private val productExporter: ProductExporter,
    private val recorder: VoiceRecorder,
    private val serverSettings: ServerSettings,
    private val transcriberFor: (ServerAddress) -> TranscribeRecording,
    private val savedState: SavedStateHandle,
) : ViewModel() {
    private var pending: PendingTranscription? = null
    private var activeTranscriber: TranscribeRecording? = null
    private var timer: Job? = null
    private var reading: Job? = null

    var state by mutableStateOf(RizoState(writing = savedState.contains(ExportingInstallation)))
        private set

    var microphoneLevel by mutableFloatStateOf(0f)
        private set

    init {
        reload()
    }

    val serverAddress: ServerAddress? get() = serverSettings.address

    fun scannedServerAddress(code: String): String? = addressFromServerQr(code, serverSettings::parse)?.url

    fun saveServerAddress(input: String): Boolean {
        if (state.installation != null || !state.canLeave) return false
        val address = serverSettings.parse(input) ?: return false
        serverSettings.save(address)
        return true
    }

    fun reload() {
        reading?.cancel()
        state = state.copy(loading = true, loadFailed = false, notice = null)
        reading = viewModelScope.launch {
            try {
                val active = state.installation
                if (active != null) {
                    loadProducts(active)
                } else {
                    val list = installations.list()
                    val restored = list.firstOrNull { it.id == savedState.get<String>(OpenInstallation) }
                    if (restored == null) {
                        savedState.remove<String>(OpenInstallation)
                    }
                    state = state.copy(installations = list, loading = false)
                    if (restored != null) loadProducts(restored)
                }
            } catch (_: IOException) {
                state = state.copy(loading = false, loadFailed = true, notice = R.string.load_error)
            }
        }
    }

    fun createInstallation(input: String) {
        if (state.installation != null || !state.available) return
        val name = Installation.nameForSaving(input) ?: return
        state = state.copy(writing = true, notice = null)
        viewModelScope.launch {
            try {
                val created = installations.create(name)
                savedState[OpenInstallation] = created.id
                state = state.copy(installation = created, products = emptyList(), writing = false)
            } catch (_: IOException) {
                state = state.copy(writing = false, notice = R.string.save_error)
            }
        }
    }

    fun openInstallation(installation: Installation) {
        if (state.installation != null || !state.available) return
        savedState[OpenInstallation] = installation.id
        state = state.copy(installation = installation, products = emptyList())
        reload()
    }

    fun closeInstallation() {
        if (!state.canLeave) return
        savedState.remove<String>(OpenInstallation)
        state = state.copy(installation = null, products = emptyList())
        reload()
    }

    private suspend fun loadProducts(installation: Installation) {
        state = state.copy(installation = installation, loading = true)
        val rows = installations.products(installation.id).load()
        state = state.copy(products = rows, loading = false)
    }

    private fun currentProducts(): ProductRepository? =
        state.installation?.let { installations.products(it.id) }

    fun permissionDenied() {
        state = state.copy(notice = R.string.microphone_permission)
    }

    fun localNetworkDenied() {
        state = state.copy(notice = R.string.local_network_permission)
    }

    fun startRecording(): Boolean {
        if (!state.canStart) return false
        val address = serverAddress ?: run {
            state = state.copy(notice = R.string.server_address_missing)
            return false
        }
        return try {
            recorder.start()
            activeTranscriber = transcriberFor(address)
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
            recorder.close()
            activeTranscriber = null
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
            activeTranscriber = null
            state = state.copy(capture = CapturePhase.Ready, notice = R.string.record_again_error)
            return
        }
        if (audio == null) {
            activeTranscriber = null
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
        activeTranscriber = null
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
        val transcribeRecording = activeTranscriber ?: return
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
        val products = currentProducts() ?: return
        if (state.available) writeProducts { products.save(draft.productId, name) }
    }

    fun removeProduct() {
        val id = state.draft?.productId ?: return
        val products = currentProducts() ?: return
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

    fun prepareExport(): Installation? {
        val installation = state.installation ?: return null
        if (!state.canStart || state.products.isEmpty()) return null
        savedState[ExportingInstallation] = installation.id
        state = state.copy(writing = true, notice = null)
        return installation
    }

    fun export(openDestination: (() -> OutputStream)?) {
        val installationId = savedState.remove<String>(ExportingInstallation) ?: return
        if (openDestination == null) {
            state = state.copy(writing = false)
            return
        }
        viewModelScope.launch {
            val result = try {
                val rows = installations.products(installationId).load()
                if (rows.isEmpty()) throw IOException("The selected installation is empty")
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
        activeTranscriber = null
    }

    private companion object {
        const val OpenInstallation = "open_installation"
        const val ExportingInstallation = "exporting_installation"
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
