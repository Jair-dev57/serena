package com.example.serena.audio

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

/**
 * La voz de Seri: usa la voz en español que ya trae el teléfono (gratis y sin internet).
 * Más adelante se puede cambiar por una voz de mejor calidad sin tocar las pantallas.
 */
class SeriVoice(context: Context) {
    private val appContext = context.applicationContext
    private fun warn(text: String) = main.post { android.widget.Toast.makeText(appContext, text, android.widget.Toast.LENGTH_LONG).show() }

    private var ready = false
    private var rate = 0.9f

    /** true mientras Seri está hablando: las pantallas lo usan para mover su boca. */
    var speaking by mutableStateOf(false)
        private set
    private var pending: String? = null
    private var pendingDone: (() -> Unit)? = null
    private var onDone: (() -> Unit)? = null
    private val main = Handler(Looper.getMainLooper())
    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        if (status == TextToSpeech.SUCCESS) {
            val t = tts
            val colombia = t.setLanguage(Locale("es", "CO"))
            if (colombia == TextToSpeech.LANG_MISSING_DATA || colombia == TextToSpeech.LANG_NOT_SUPPORTED) {
                val es = t.setLanguage(Locale("es"))
                if (es == TextToSpeech.LANG_MISSING_DATA || es == TextToSpeech.LANG_NOT_SUPPORTED) {
                    warn("Tu teléfono no tiene voz en español. Ve a Ajustes > Texto a voz y descarga español.")
                }
            }
            // Un poco más lenta y cálida
            t.setSpeechRate(rate)
            t.setPitch(1.05f)
            t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) { main.post { speaking = true } }
                override fun onDone(utteranceId: String?) { fire() }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) { fire() }
            })
            ready = true
            pending?.let { speak(it, pendingDone) }
            pending = null
            pendingDone = null
        } else {
            warn("Seri no puede hablar: el teléfono no tiene motor de texto a voz (Ajustes > Texto a voz).")
            // Para que la pantalla no se quede esperando, se da por terminado lo que iba a decir
            pendingDone?.let { cb -> main.post { cb() } }
            pendingDone = null
        }
    }

    private fun fire() {
        main.post { speaking = false }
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

    /**
     * Dice el texto y espera a que Seri termine (para que la pantalla siga después).
     * Si el teléfono no responde, no se queda esperando para siempre.
     */
    suspend fun say(text: String) {
        if (text.isBlank()) return
        withTimeoutOrNull(4000L + text.length * 200L) {
            suspendCancellableCoroutine<Unit> { cont ->
                speak(text) { if (cont.isActive) cont.resume(Unit) }
                cont.invokeOnCancellation { stop() }
            }
        }
        speaking = false
    }

    /** Velocidad de la voz: 1.0 normal, 0.5 muy lenta. */
    fun setRate(rate: Float) {
        this.rate = rate
        if (ready) tts.setSpeechRate(rate)
    }

    fun stop() { onDone = null; tts.stop(); main.post { speaking = false } }

    fun shutdown() {
        tts.stop()
        tts.shutdown()
    }
}
