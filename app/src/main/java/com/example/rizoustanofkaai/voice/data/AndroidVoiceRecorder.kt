package com.example.rizoustanofkaai.voice.data

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import com.example.rizoustanofkaai.voice.domain.MinimumRecordingMillis
import com.example.rizoustanofkaai.voice.domain.RecordedAudio
import com.example.rizoustanofkaai.voice.domain.VoiceRecorder
import java.io.File
import java.io.IOException
import kotlin.math.sqrt

internal class AndroidVoiceRecorder(private val context: Context) : VoiceRecorder {
    private var recorder: MediaRecorder? = null
    private var output: File? = null
    private var startedAt = 0L

    @Suppress("DEPRECATION")
    override fun start() {
        val directory = File(context.cacheDir, "rizo-audio").apply { mkdirs() }
        val file = File.createTempFile("rizo-", ".m4a", directory)
        output = file
        try {
            val active = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                MediaRecorder()
            }
            recorder = active
            active.setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
            active.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            active.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            active.setAudioChannels(1)
            active.setAudioSamplingRate(16_000)
            active.setAudioEncodingBitRate(48_000)
            active.setOutputFile(file.absolutePath)
            active.prepare()
            active.start()
            startedAt = SystemClock.elapsedRealtime()
        } catch (error: Exception) {
            close()
            throw error
        }
    }

    override fun level(): Float {
        val peak = try {
            recorder?.maxAmplitude ?: 0
        } catch (_: IllegalStateException) {
            0
        }
        return (sqrt((peak / 32767f).coerceIn(0f, 1f)) * 1.5f).coerceAtMost(1f)
    }

    override fun finish(): RecordedAudio? {
        val file = checkNotNull(output)
        try {
            if (SystemClock.elapsedRealtime() - startedAt < MinimumRecordingMillis) return null
            checkNotNull(recorder).stop()
            if (file.length() == 0L) throw IOException("Recording is empty")
            output = null
            return FileRecordedAudio(file)
        } finally {
            close()
        }
    }

    override fun close() {
        try {
            recorder?.release()
        } finally {
            recorder = null
            output?.delete()
            output = null
        }
    }

    private class FileRecordedAudio(private val file: File) : RecordedAudio {
        override val length: Long = file.length()

        override fun openStream() = file.inputStream()

        override fun close() {
            file.delete()
        }
    }
}
