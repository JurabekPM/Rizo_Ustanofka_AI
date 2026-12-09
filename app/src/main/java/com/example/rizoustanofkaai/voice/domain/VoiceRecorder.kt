package com.example.rizoustanofkaai.voice.domain

import java.io.InputStream

internal const val MinimumRecordingMillis = 650L
internal const val MaximumRecordingMillis = 15_000L

internal interface VoiceRecorder : AutoCloseable {
    fun start()
    fun level(): Float

    /** Finishes capture and transfers ownership of the audio. A short press returns null. */
    fun finish(): RecordedAudio?
}

internal interface RecordedAudio : AutoCloseable {
    val length: Long

    /** Each upload attempt must be able to open the audio from the beginning. */
    fun openStream(): InputStream
}
