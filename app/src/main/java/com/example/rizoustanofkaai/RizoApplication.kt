package com.example.rizoustanofkaai

import android.app.Application
import androidx.room.Room
import com.example.rizoustanofkaai.products.data.ExcelExport
import com.example.rizoustanofkaai.products.data.InventoryDatabase
import com.example.rizoustanofkaai.products.data.JsonProductRepository
import com.example.rizoustanofkaai.products.data.RoomInstallationRepository
import com.example.rizoustanofkaai.products.domain.InstallationRepository
import com.example.rizoustanofkaai.products.domain.ProductExporter
import com.example.rizoustanofkaai.voice.data.AndroidVoiceRecorder
import com.example.rizoustanofkaai.voice.data.PreferenceServerSettings
import com.example.rizoustanofkaai.voice.data.RizoTranscriptionRepository
import com.example.rizoustanofkaai.voice.domain.ServerAddress
import com.example.rizoustanofkaai.voice.domain.ServerSettings
import com.example.rizoustanofkaai.voice.domain.TranscribeRecording
import com.example.rizoustanofkaai.voice.domain.VoiceRecorder

internal class RizoApplication : Application() {
    val installations: InstallationRepository by lazy {
        val database = Room.databaseBuilder(this, InventoryDatabase::class.java, "rizo-inventory.db").build()
        RoomInstallationRepository(database, JsonProductRepository(filesDir), getString(R.string.legacy_installation))
    }
    val productExporter: ProductExporter = ExcelExport
    val serverSettings: ServerSettings by lazy {
        PreferenceServerSettings(
            getSharedPreferences("rizo-server", MODE_PRIVATE),
            BuildConfig.RIZO_API_BASE_URL,
            BuildConfig.DEBUG,
        )
    }

    fun transcribeRecording(address: ServerAddress): TranscribeRecording =
        TranscribeRecording(RizoTranscriptionRepository(address.url))

    fun voiceRecorder(): VoiceRecorder = AndroidVoiceRecorder(this)
}
