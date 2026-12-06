package com.example.serena.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/**
 * Sonido de respiración generado en el teléfono (sin archivos): ruido suave filtrado
 * que sube al inhalar y baja al exhalar, con el largo exacto de cada fase.
 */
object BreathSound {
    private const val RATE = 22050
    private var track: AudioTrack? = null

    /** Crea las muestras: [inhale] sube de aire suave a más abierto; exhalar hace lo contrario. */
    fun samples(seconds: Float, inhale: Boolean): ShortArray {
        val n = (seconds * RATE).toInt().coerceAtLeast(RATE / 4)
        val out = ShortArray(n)
        val rnd = Random(if (inhale) 1 else 2)
        var low = 0f
        for (i in 0 until n) {
            val t = i / (n - 1f)                       // 0..1 dentro de la fase
            val env = sin(PI * t).toFloat().let { it * it } // empieza y termina en silencio
            // coeficiente del filtro: más alto = más brillante. Inhalar abre, exhalar cierra.
            val k = if (inhale) 0.04f + 0.22f * t else 0.26f - 0.22f * t
            val white = rnd.nextFloat() * 2f - 1f
            low += k * (white - low)
            val gain = if (inhale) 0.55f + 0.35f * t else 0.9f - 0.45f * t
            out[i] = (low * env * gain * 9000f).toInt().coerceIn(-32000, 32000).toShort()
        }
        return out
    }

    fun play(seconds: Float, inhale: Boolean) {
        stop()
        val data = samples(seconds, inhale)
        val t = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(data.size * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        t.write(data, 0, data.size)
        t.play()
        track = t
    }

    fun stop() {
        track?.let {
            runCatching { it.stop() }
            runCatching { it.release() }
        }
        track = null
    }
}
