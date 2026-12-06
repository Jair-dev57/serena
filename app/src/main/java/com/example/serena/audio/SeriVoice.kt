package com.example.serena.audio

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * La voz de Seri: usa la voz en español que ya trae el teléfono (gratis y sin internet).
 * Más adelante se puede cambiar por una voz de mejor calidad sin tocar las pantallas.
 */
class SeriVoice(context: Context) {
    private var ready = false
    private var pending: String? = null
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
            ready = true
            pending?.let { speak(it) }
            pending = null
        }
    }

    fun speak(text: String) {
        if (!ready) { pending = text; return }
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "seri")
    }

    fun stop() { tts.stop() }

    fun shutdown() {
        tts.stop()
        tts.shutdown()
    }
}
