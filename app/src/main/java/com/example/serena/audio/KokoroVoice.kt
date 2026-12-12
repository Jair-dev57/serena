package com.example.serena.audio

import android.content.Context
import android.os.SystemClock
import com.example.serena.data.DailySessionRepository
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest

/**
 * Voz natural de Seri con Kokoro: el servidor de tu PC hace el audio y el teléfono lo reproduce.
 * - Las frases ya escuchadas se guardan en el teléfono: la segunda vez salen al instante, aun sin servidor.
 * - Si el servidor no está o Kokoro no está instalado, devuelve null y Seri usa la voz del teléfono.
 * Elegir la voz: Configuración > Voz de Seri.
 *
 * Ahora la voz principal es ElevenLabs: "auto" (la voz por defecto de tu cuenta) o "el:" + id de una voz.
 * El servidor la hace en internet (con tope mensual). Si se acaba la cuota usa Kokoro (Dora, Alex o Santa)
 * de respaldo, y si tampoco está, Seri usa la voz del teléfono.
 */
object KokoroVoice {
    const val PHONE = "google"
    /** Las voces en español de Kokoro (código, nombre en pantalla, descripción). */
    val VOICES = listOf(
        Triple("ef_dora", "Dora", "Mujer"),
        Triple("em_alex", "Alex", "Hombre"),
        Triple("em_santa", "Santa", "Hombre, grave"),
    )

    private const val PREFS = "serena_voz"
    private const val KEY = "voz"
    private const val KEY_BACKUP = "voz_respaldo"
    private const val KEY_EL_NAME = "voz_el_nombre"
    const val EL_PREFIX = "el:"
    /** La voz por defecto de ElevenLabs (la que el servidor elija de tu cuenta). */
    const val AUTO = "auto"
    private const val RETRY_MS = 60_000L
    @Volatile private var failedAt = 0L

    /** auto, el:<id> o google. Si quedó guardada una voz de Kokoro (versión anterior), cuenta como auto. */
    fun choice(context: Context): String {
        val v = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, AUTO) ?: AUTO
        return if (v == PHONE || isEleven(v)) v else AUTO
    }

    /** Elige la voz de Kokoro de respaldo (Dora, Alex o Santa). */
    fun setBackup(context: Context, voice: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_BACKUP, voice).apply()
    }

    fun setChoice(context: Context, voice: String, elevenName: String? = null) {
        val e = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, voice)
        // la última voz de Kokoro elegida queda de respaldo para ElevenLabs y la conversación en vivo
        if (VOICES.any { it.first == voice }) e.putString(KEY_BACKUP, voice)
        if (elevenName != null) e.putString(KEY_EL_NAME, elevenName)
        e.apply()
        failedAt = 0L // probar el servidor otra vez enseguida
    }

    /** La voz de Kokoro que se usa cuando ElevenLabs no puede (y siempre en la conversación en vivo). */
    fun backup(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_BACKUP, "ef_dora") ?: "ef_dora"

    fun isEleven(voice: String) = voice.startsWith(EL_PREFIX)

    /** Nombre de la voz de ElevenLabs elegida (para mostrarlo sin preguntar al servidor). */
    fun elevenName(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_EL_NAME, "") ?: ""

    fun enabled(context: Context) = choice(context) != PHONE

    /** Un trozo de audio listo: el archivo, la fuerza de la voz cada 20 ms (para la boca) y su duración. */
    class Clip(val file: File, val envelope: FloatArray, val durationMs: Long)

    const val FRAME_MS = 20

    /**
     * Parte el texto en frases cortas para que Seri empiece a hablar rápido:
     * mientras dice la primera, el servidor ya prepara la siguiente.
     */
    fun chunks(text: String): List<String> {
        val sentences = text.split(Regex("(?<=[.!?;])\\s+")).map { it.trim() }.filter { it.isNotEmpty() }
        val out = ArrayList<String>()
        for (s in sentences) {
            // la primera frase va sola (arranca antes); las demás se juntan hasta ~180 letras
            if (out.size > 1 && out.last().length + s.length < 180) out[out.size - 1] = out.last() + " " + s
            else out.add(s)
        }
        return out.ifEmpty { listOf(text) }
    }

    /** Trae el audio de [text] (del teléfono si ya lo tiene, si no del servidor). Bloquea: llamar fuera del hilo principal. */
    fun fetch(context: Context, text: String, speed: Float): Clip? {
        val voice = choice(context)
        if (voice == PHONE) return null
        val backupVoice = backup(context)
        val sp = (Math.round(speed.coerceIn(0.5f, 1.5f) * 100) / 100f)
        val dir = File(context.cacheDir, "voz").apply { mkdirs() }
        val file = File(dir, sha1("$voice|$sp|$text") + ".wav")
        if (file.length() > 44) return runCatching { load(file) }.getOrNull()

        val base = DailySessionRepository(context).serverUrl
        if (base.isBlank() || SystemClock.elapsedRealtime() - failedAt < RETRY_MS && failedAt != 0L) return null
        val c = runCatching { URL("$base/api/voz").openConnection() as HttpURLConnection }.getOrNull() ?: return null
        return try {
            c.requestMethod = "POST"
            c.doOutput = true
            c.connectTimeout = 1500
            c.readTimeout = 20000
            c.setRequestProperty("Content-Type", "application/json")
            val body = JSONObject().put("texto", text).put("voz", voice).put("velocidad", sp.toDouble())
                .put("respaldo", backupVoice)
            c.outputStream.use { it.write(body.toString().toByteArray()) }
            if (c.responseCode != 200) { failedAt = SystemClock.elapsedRealtime(); return null }
            // Solo se guarda en el teléfono lo que salió con ElevenLabs. Si llegó Kokoro de respaldo
            // (tope del mes o sin internet), se usa esta vez y no se guarda: así luego se pide con la voz buena.
            val motor = c.getHeaderField("X-Voz-Motor") ?: "kokoro"
            val target = if (motor == "elevenlabs") file else File(dir, "r-" + file.name)
            val tmp = File(dir, target.name + ".tmp")
            c.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
            tmp.renameTo(target)
            prune(dir)
            load(target)
        } catch (e: Exception) {
            failedAt = SystemClock.elapsedRealtime()
            null
        } finally {
            c.disconnect()
        }
    }

    /** Lee el WAV (16 bits) y calcula qué tan fuerte suena cada 20 ms, de 0 a 1. */
    private fun load(file: File): Clip {
        val bytes = file.readBytes()
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        var rate = 24000
        var channels = 1
        var dataStart = 44
        var dataLen = bytes.size - 44
        var p = 12
        while (p + 8 <= bytes.size) {
            val id = String(bytes, p, 4, Charsets.US_ASCII)
            val len = bb.getInt(p + 4)
            if (id == "fmt ") { channels = bb.getShort(p + 10).toInt().coerceAtLeast(1); rate = bb.getInt(p + 12) }
            if (id == "data") { dataStart = p + 8; dataLen = minOf(len, bytes.size - dataStart); break }
            p += 8 + len + (len and 1)
        }
        val samples = dataLen / (2 * channels)
        val per = (rate * FRAME_MS / 1000).coerceAtLeast(1)
        val frames = (samples + per - 1) / per
        val env = FloatArray(frames)
        for (f in 0 until frames) {
            var sum = 0.0
            var n = 0
            var s = f * per
            val end = minOf(samples, s + per)
            while (s < end) {
                val v = bb.getShort(dataStart + s * 2 * channels) / 32768.0
                sum += v * v; n++; s++
            }
            env[f] = if (n > 0) Math.sqrt(sum / n).toFloat() else 0f
        }
        // se normaliza con lo fuerte "normal" de la frase (no con el pico) para que la boca abra bien
        val ref = env.sorted().let { if (it.isEmpty()) 1f else it[(it.size * 0.9).toInt().coerceAtMost(it.size - 1)] }.coerceAtLeast(1e-4f)
        for (i in env.indices) env[i] = Math.sqrt((env[i] / ref).coerceIn(0f, 1f).toDouble()).toFloat().let { if (it < 0.12f) 0f else it }
        return Clip(file, env, samples * 1000L / rate)
    }

    /** Una voz de tu cuenta de ElevenLabs. */
    class ElevenVoice(val id: String, val name: String, val description: String)

    /** Cuota del mes y voces de ElevenLabs, como las cuenta el servidor. */
    class ElevenStatus(
        val active: Boolean,
        val defaultVoiceId: String,
        val used: Long,
        val limit: Long,
        val cap: Long,
        val resetEpochSec: Long,
        val savedPhrases: Int,
        val voices: List<ElevenVoice>,
        val message: String
    )

    /** Pregunta al servidor por ElevenLabs. null si el servidor no responde. Bloquea: llamar fuera del hilo principal. */
    fun elevenStatus(context: Context): ElevenStatus? {
        val base = DailySessionRepository(context).serverUrl
        if (base.isBlank()) return null
        val c = runCatching { URL("$base/api/voz/elevenlabs").openConnection() as HttpURLConnection }.getOrNull() ?: return null
        return try {
            c.connectTimeout = 2000
            c.readTimeout = 15000
            if (c.responseCode != 200) return null
            val o = JSONObject(c.inputStream.bufferedReader().readText())
            val arr = o.optJSONArray("voces")
            val voices = (0 until (arr?.length() ?: 0)).map { i ->
                val v = arr!!.getJSONObject(i)
                ElevenVoice(v.optString("id"), v.optString("nombre"), v.optString("descripcion"))
            }.filter { it.id.isNotBlank() }
            ElevenStatus(
                active = o.optBoolean("activa"),
                defaultVoiceId = o.optString("porDefecto"),
                used = o.optLong("usados"),
                limit = o.optLong("limite"),
                cap = o.optLong("tope"),
                resetEpochSec = o.optLong("reinicio"),
                savedPhrases = o.optInt("frasesGuardadas"),
                voices = voices,
                message = o.optString("mensaje")
            )
        } catch (e: Exception) {
            null
        } finally {
            c.disconnect()
        }
    }

    /** No guarda más de 400 frases: borra las más viejas. */
    private fun prune(dir: File) {
        val files = dir.listFiles { f -> f.name.endsWith(".wav") } ?: return
        if (files.size <= 400) return
        files.sortedBy { it.lastModified() }.take(files.size - 300).forEach { it.delete() }
    }

    private fun sha1(s: String): String =
        MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
}
