package com.example.serena.audio

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/**
 * La voz de Seri: usa la voz en español que ya trae el teléfono (gratis y sin internet).
 * Más adelante se puede cambiar por una voz de mejor calidad sin tocar las pantallas.
 */
class SeriVoice(context: Context) {
    private var ready = false
    private var pending: String? = null
    private var pendingDone: (() -> Unit)? = null
    private var onDone: (() -> Unit)? = null
    private val main = Handler(Looper.getMainLooper())
    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        if (status == TextToSpeech.SUCCESS) {
            val t = tts
            val colombia = t.setLanguage(Locale("es", "CO"))
            if (colombia == TextToSpeech.LANG_MISSING_DATA || colombia == TextToSpeech.LANG_NOT_SUPPORTED) {
                t.setLanguage(Locale("es"))
            }
            // Un poco más lenta y cálida
            t.setSpeechRate(0.9f)
            t.setPitch(1.05f)
            t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) { fire() }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) { fire() }
            })
            ready = true
            pending?.let { speak(it, pendingDone) }
            pending = null
            pendingDone = null
        }
    }

    private fun fire() {
        val cb = onDone
        onDone = null
        if (cb != null) main.post { cb() }
    }

    /** Dice el texto; [done] se llama (en el hilo principal) cuando Seri termina de hablar. */
    fun speak(text: String, done: (() -> Unit)? = null) {
        if (!ready) { pending = text; pendingDone = done; return }
        onDone = done
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "seri")
    }

    fun stop() { onDone = null; tts.stop() }

    fun shutdown() {
        tts.stop()
        tts.shutdown()
    }
}
