package com.example.rizoustanofkaai

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.key
import androidx.core.content.ContextCompat
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.rizoustanofkaai.presentation.RizoViewModel
import com.example.rizoustanofkaai.presentation.ui.InstallationHome
import com.example.rizoustanofkaai.presentation.ui.RizoScreen
import com.example.rizoustanofkaai.presentation.ui.theme.RizoUstanofkaAITheme
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val ExcelMimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

class MainActivity : ComponentActivity() {
    private val model: RizoViewModel by viewModels {
        val app = application as RizoApplication
        viewModelFactory {
            initializer {
                RizoViewModel(
                    app.installations,
                    app.productExporter,
                    app.voiceRecorder(),
                    app.serverSettings,
                    app::transcribeRecording,
                    createSavedStateHandle(),
                )
            }
        }
    }
    private val microphone = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) model.permissionDenied()
    }
    private val localNetwork = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) requestMicrophoneIfNeeded() else model.localNetworkDenied()
    }
    private val document = registerForActivityResult(ActivityResultContracts.CreateDocument(ExcelMimeType)) { uri ->
        model.export(uri?.let {
            {
                application.contentResolver.openOutputStream(it, "wt") ?: throw IOException("Couldn't open document")
            }
        })
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            RizoUstanofkaAITheme {
                val installation = model.state.installation
                if (installation == null) {
                    InstallationHome(model)
                } else {
                    BackHandler(onBack = model::closeInstallation)
                    key(installation.id) {
                        RizoScreen(model, onMicrophone = ::record, onExport = ::export)
                    }
                }
            }
        }
    }

    private fun record(): Boolean {
        if (model.serverAddress?.usesLocalNetwork == true && Build.VERSION.SDK_INT >= 37 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_LOCAL_NETWORK) != PackageManager.PERMISSION_GRANTED
        ) {
            localNetwork.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
            return false
        }
        return requestMicrophoneIfNeeded() && model.startRecording()
    }

    private fun requestMicrophoneIfNeeded(): Boolean {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            return true
        }
        microphone.launch(Manifest.permission.RECORD_AUDIO)
        return false
    }

    private fun export() {
        val installation = model.prepareExport() ?: return
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date())
        val name = installation.name.take(72).map {
            if (it.isISOControl() || it in "\\/:*?\"<>|") '-' else it
        }.joinToString("")
        document.launch("rizo-$name-$date.xlsx")
    }

    override fun onStop() {
        if (!isChangingConfigurations) model.pauseRecording()
        super.onStop()
    }
}
