package dev.egermeister.decksy.presentation.tts

import android.content.Context

/** Small route-owned boundary so unavailable and delayed speech can be exercised without a device voice. */
internal interface SpeechPlayer : AutoCloseable {
    fun speak(term: String, manual: Boolean)

    fun stop()
}

internal fun interface SpeechFactory {
    fun create(context: Context, ready: () -> Unit, unavailable: () -> Unit): SpeechPlayer
}
