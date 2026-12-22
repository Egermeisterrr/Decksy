package dev.egermeister.decksy.presentation.tts

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/** Route-owned offline speech. All callbacks are marshalled to Main and invalidated on close. */
class TrainingSpeech(
    context: Context,
    private val ready: () -> Unit,
    private val unavailable: () -> Unit,
) : SpeechPlayer {
    private val handler = Handler(Looper.getMainLooper())
    private var closed = false
    private var usable = false
    private var active: String? = null
    private var sequence = 0L
    private val engine =
        TextToSpeech(context.applicationContext) { status ->
            handler.post { if (!closed) initialize(status) }
        }

    private fun initialize(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val voice =
                engine.voices
                    .orEmpty()
                    .filter {
                        it.locale.language == Locale.ENGLISH.language &&
                            !it.isNetworkConnectionRequired &&
                            TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty()
                    }.sortedWith(compareBy({ it.locale != Locale.US }, { it.name }))
                    .firstOrNull()
            usable = voice != null && engine.setVoice(voice) == TextToSpeech.SUCCESS
        }
        engine.setOnUtteranceProgressListener(
            object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit

                override fun onDone(utteranceId: String?) = Unit

                @Deprecated("Required by Android TTS")
                override fun onError(utteranceId: String?) {
                    handler.post { if (!closed && active == utteranceId) unavailable() }
                }
            },
        )
        ready()
    }

    override fun speak(
        term: String,
        manual: Boolean,
    ) {
        stop()
        if (closed) return
        if (!usable) {
            if (manual) unavailable()
            return
        }
        val id = "decksy-${sequence++}"
        active = id
        if (engine.speak(term, TextToSpeech.QUEUE_FLUSH, null, id) == TextToSpeech.ERROR && manual) unavailable()
    }

    override fun stop() {
        active = null
        if (!closed) engine.stop()
    }

    override fun close() {
        stop()
        closed = true
        engine.shutdown()
        handler.removeCallbacksAndMessages(null)
    }
}
