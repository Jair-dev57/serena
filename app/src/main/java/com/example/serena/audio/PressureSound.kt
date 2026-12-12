package com.example.serena.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Presión y distracción opcionales para los ejercicios (se activan en Configuración > Practicar con presión).
 * Todo se genera en el teléfono, sin archivos:
 *  - Ruido de fondo: murmullo grave que sube y baja, como un café o la calle, con algún "clin" de vez en cuando.
 *  - Prisa: un reloj que hace tic-tac rápido.
 * Suena bajito para que Seri se siga oyendo.
 */
object PressureSound {
    private const val RATE = 22050
    private const val LOOP_SECONDS = 8
    private const val PREFS = "serena_presion"
    private var track: AudioTrack? = null

    fun noiseOn(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("ruido", false)
    fun rushOn(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("prisa", false)
    fun setNoise(c: Context, on: Boolean) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("ruido", on).apply()
    fun setRush(c: Context, on: Boolean) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("prisa", on).apply()

    /** Ejercicios donde tiene sentido: hablar o leer. No en Respirar, Pensar, la evaluación ni la charla con Seri (la escucha se confundiría). */
    fun appliesTo(shortName: String) = shortName in setOf(
        "Suave", "Alargar", "Contacto", "Voluntario", "Lectura", "Metronomo", "Ritmo", "Inicio", "Bloqueo", "PullOut"
    )

    private fun samples(noise: Boolean, rush: Boolean): ShortArray {
        val n = LOOP_SECONDS * RATE
        val out = FloatArray(n)
        val rnd = Random(7)
        if (noise) {
            var low = 0f
            var mid = 0f
            for (i in 0 until n) {
                val t = i.toFloat() / RATE
                val white = rnd.nextFloat() * 2f - 1f
                low += 0.02f * (white - low)          // retumbe grave
                mid += 0.12f * (white - mid)          // "voces" lejanas
                // Sube y baja lento, y vuelve al mismo punto al final para que el bucle no se note
                val swell = 0.65f + 0.35f * sin(2 * PI * t / LOOP_SECONDS).toFloat() * sin(2 * PI * 3 * t / LOOP_SECONDS).toFloat()
                val chatter = 0.5f + 0.5f * sin(2 * PI * 5 * t / LOOP_SECONDS + 1.3).toFloat()
                out[i] += (low * 2.2f + mid * 0.5f * chatter) * swell
            }
            // Algunos "clin" de tazas o cubiertos
            repeat(3) {
                val start = rnd.nextInt(RATE, n - RATE)
                val freq = 1800f + rnd.nextFloat() * 1600f
                for (j in 0 until RATE / 4) {
                    val tt = j.toFloat() / RATE
                    out[start + j] += 0.25f * sin(2 * PI * freq * tt).toFloat() * exp(-tt * 18f)
                }
            }
        }
        if (rush) {
            // Tic-tac cada 0,4 s (más rápido que un reloj normal: da sensación de apuro)
            val step = (0.4f * RATE).toInt()
            var k = 0
            var pos = 0
            while (pos < n - 600) {
                val freq = if (k % 2 == 0) 2600f else 2000f
                for (j in 0 until 600) {
                    val tt = j.toFloat() / RATE
                    out[pos + j] += 0.35f * sin(2 * PI * freq * tt).toFloat() * exp(-tt * 400f)
                }
                pos += step; k++
            }
        }
        return ShortArray(n) { (out[it] * 9000f).toInt().coerceIn(-32000, 32000).toShort() }
    }

    /** Empieza a sonar en bucle lo que esté activado. No hace nada si todo está apagado. */
    fun start(c: Context) {
        stop()
        val noise = noiseOn(c)
        val rush = rushOn(c)
        if (!noise && !rush) return
        val data = samples(noise, rush)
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
        t.setLoopPoints(0, data.size, -1)
        t.setVolume(0.35f)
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
