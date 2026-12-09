package com.example.rizoustanofkaai

import android.app.Application
import com.example.rizoustanofkaai.products.data.ExcelExport
import com.example.rizoustanofkaai.products.data.JsonProductRepository
import com.example.rizoustanofkaai.products.domain.ProductExporter
import com.example.rizoustanofkaai.products.domain.ProductRepository
import com.example.rizoustanofkaai.voice.data.AndroidVoiceRecorder
import com.example.rizoustanofkaai.voice.data.RizoTranscriptionRepository
import com.example.rizoustanofkaai.voice.domain.TranscribeRecording
import com.example.rizoustanofkaai.voice.domain.VoiceRecorder

internal class RizoApplication : Application() {
    val products: ProductRepository by lazy { JsonProductRepository(filesDir) }
    val productExporter: ProductExporter = ExcelExport
    val transcribeRecording: TranscribeRecording by lazy {
        TranscribeRecording(RizoTranscriptionRepository(BuildConfig.RIZO_API_BASE_URL))
    }

    fun voiceRecorder(): VoiceRecorder = AndroidVoiceRecorder(this)
}
