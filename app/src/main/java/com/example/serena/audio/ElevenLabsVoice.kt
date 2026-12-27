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
 * Voz natural de Seri con ElevenLabs: el servidor de tu PC pide el audio y el teléfono lo reproduce.
 * - Las frases ya escuchadas se guardan en el teléfono: la segunda vez salen al instante, aun sin servidor.
 * - Si no se puede (sin servidor, sin clave o se acabó la cuota), devuelve null y Seri lo muestra escrito
 *   (ya no hay voz del teléfono).
 *   Si fue por la cuota, [quotaOut] queda en true para avisarte.
 * Elegir la voz: Configuración > Voz de Seri.
 */
object ElevenLabsVoice {
    /** Así se guardaba antes la "Voz del teléfono" (ya no existe: cuenta como la voz por defecto). */
    private const val OLD_PHONE = "google"
    const val EL_PREFIX = "el:"
    /** La voz por defecto (la primera de tu cuenta de ElevenLabs, o la que fije el servidor). */
    const val AUTO = "auto"

    /**
     * Con qué nombre se guardan en el teléfono las frases de la voz por defecto. Si cambia la primera voz
     * del servidor, cambia también esto: así no siguen sonando las frases viejas con la voz anterior.
     */
    private const val AUTO_CACHE = "auto-caleb"

    /** Voces que ElevenLabs retira el 31-dic-2026 y su reemplazo (igual que VOCES_RETIRADAS en el servidor). */
    private val RETIRED = mapOf(
        "iP95p4xoKVk53GoZ742B" to "AaOhDHYJ1XLZk74lXhdE", // Chris -> Caleb
        "JBFqnCBsd6RMkjVDRZzb" to "6WwXjDDEMyNmFG95zycZ", // George -> Eldrin
        "cgSgspJ2msm6clMCkdW9" to "g7LVvkPWALzPxOQbF6OE", // Jessica -> Jade
    )

    private const val PREFS = "serena_voz"
    private const val KEY = "voz"
    private const val KEY_EL_NAME = "voz_el_nombre"
    /** Tras un fallo de red se espera un poco antes de volver a pedir; si fue la cuota, más. */
    private const val RETRY_MS = 10_000L
    private const val RETRY_QUOTA_MS = 10 * 60_000L
    @Volatile private var failedAt = 0L
    @Volatile private var retryMs = RETRY_MS
    @Volatile private var netFails = 0
    /** Un candado por frase: si dos partes de la app piden la misma frase a la vez, se paga una sola vez. */
    private val locks = java.util.concurrent.ConcurrentHashMap<String, Any>()

    /** true si la última vez el servidor dijo que se acabó la cuota del mes. */
    @Volatile var quotaOut = false
        private set
    /** Por qué falló la última vez: "red" (sin servidor o sin wifi), "sin-clave", "cuota" o "error". */
    @Volatile var lastProblem = "red"
        private set
    /** Cuándo se reinicia la cuota (segundos desde 1970), 0 si no se sabe. */
    @Volatile var quotaResetSec = 0L
        private set
    /** true si la última frase no se pidió por el presupuesto del día (solo esa sale escrita). */
    val savedSkip: Boolean get() = skip.get() == true
    private val skip = ThreadLocal<Boolean>()

    /** auto o el:<id>. Si quedó guardada la voz del teléfono u otra voz vieja, cuenta como auto. */
    fun choice(context: Context): String {
        val v = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, AUTO) ?: AUTO
        if (v == OLD_PHONE || !isEleven(v)) return AUTO
        // Si tenías elegida una voz retirada, queda elegida su reemplazo
        return RETIRED[v.removePrefix(EL_PREFIX)]?.let { EL_PREFIX + it } ?: v
    }

    fun setChoice(context: Context, voice: String, elevenName: String? = null) {
        val e = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, voice)
        if (elevenName != null) e.putString(KEY_EL_NAME, elevenName)
        e.apply()
        failedAt = 0L // probar el servidor otra vez enseguida
    }

    private const val KEY_INSTR = "instrucciones"

    /**
     * true si Seri dice en voz alta las presentaciones, explicaciones e instrucciones.
     * Apagado por defecto: gastan mucha cuota y ya salen escritas. Configuración > Voz de Seri.
     */
    fun speakInstructions(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_INSTR, false)

    fun setSpeakInstructions(context: Context, on: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_INSTR, on).apply()
    }

    fun isEleven(voice: String) = voice.startsWith(EL_PREFIX)

    /** Nombre de la voz de ElevenLabs elegida (para mostrarlo sin preguntar al servidor). */
    fun elevenName(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_EL_NAME, "") ?: ""

    /** Siempre true: Seri ya no tiene otra voz que la de ElevenLabs. */
    @Suppress("UNUSED_PARAMETER")
    fun enabled(context: Context) = true

    /** Un trozo de audio listo: el archivo, la fuerza de la voz cada 20 ms (para la boca) y su duración. */
    class Clip(val file: File, val envelope: FloatArray, val durationMs: Long)

    const val FRAME_MS = 20

    /**
     * Parte el texto en frases: cada frase se pide y se guarda por separado.
     * Así Seri empieza a hablar rápido y, sobre todo, las frases que se repiten ("Listo.", "¿Algo más?",
     * las instrucciones de un ejercicio) salen de la caché y no vuelven a gastar ElevenLabs.
     */
    fun chunks(text: String): List<String> {
        val sentences = text.split(Regex("(?<=[.!?;])\\s+")).map { it.trim() }.filter { it.isNotEmpty() }
        val out = ArrayList<String>()
        for (s in sentences) {
            // solo se pegan trocitos sueltos de 1 o 2 letras (no vale la pena un audio aparte)
            if (out.isNotEmpty() && s.length <= 2) out[out.size - 1] = out.last() + " " + s
            else out.add(s)
        }
        return out.ifEmpty { listOf(text) }
    }

    /**
     * Trae el audio de [text] (del teléfono si ya lo tiene, si no del servidor). Bloquea: llamar fuera del hilo principal.
     * [voiceOverride] = otra voz solo para esta vez (el botón de escuchar en Configuración).
     */
    fun fetch(context: Context, text: String, speed: Float, voiceOverride: String? = null, screen: String = "Otro"): Clip? {
        val voice = voiceOverride ?: choice(context)
        skip.set(false)
        val file = fileFor(context, voice, text, speed)
        if (file.length() > 44) return runCatching { load(file) }.getOrNull()
        val lock = locks.getOrPut(file.name) { Any() }
        try {
            synchronized(lock) {
                // otra parte de la app pudo traerla mientras se esperaba el candado
                if (file.length() > 44) return runCatching { load(file) }.getOrNull()
                return download(context, voice, text, speed, screen, file)
            }
        } finally {
            locks.remove(file.name)
        }
    }

    /** Dónde se guarda en el teléfono una frase con una voz y velocidad. */
    private fun fileFor(context: Context, voice: String, text: String, speed: Float): File {
        val sp = (Math.round(speed.coerceIn(0.5f, 1.5f) * 100) / 100f)
        val dir = File(context.cacheDir, "voz").apply { mkdirs() }
        val key = if (voice == AUTO) AUTO_CACHE else voice
        return File(dir, sha1("$key|$sp|$text") + ".wav")
    }

    /** true si la frase ya está guardada en el teléfono (sale al instante y no gasta nada). */
    fun isCached(context: Context, text: String, speed: Float): Boolean {
        val voice = choice(context)
        return fileFor(context, voice, text, speed).length() > 44
    }

    private fun download(context: Context, voice: String, text: String, speed: Float, screen: String, file: File): Clip? {
        val dir = file.parentFile ?: return null
        val sp = (Math.round(speed.coerceIn(0.5f, 1.5f) * 100) / 100f)
        val base = DailySessionRepository(context).serverUrl
        if (base.isBlank() || failedAt != 0L && SystemClock.elapsedRealtime() - failedAt < retryMs) return null
        val c = runCatching { URL("$base/api/voz").openConnection() as HttpURLConnection }.getOrNull() ?: return null
        return try {
            c.requestMethod = "POST"
            c.doOutput = true
            c.connectTimeout = 3000
            c.readTimeout = 20000
            c.setRequestProperty("Content-Type", "application/json")
            val body = JSONObject().put("texto", text).put("voz", voice).put("velocidad", sp.toDouble()).put("pantalla", screen)
            c.outputStream.use { it.write(body.toString().toByteArray()) }
            if (c.responseCode != 200) {
                val aviso = c.getHeaderField("X-Voz-Aviso")
                // "ahorro": hoy ya se gastó lo que toca por día; solo esta frase sale escrita (las guardadas siguen sonando)
                if (aviso == "ahorro") { skip.set(true); return null }
                failedAt = SystemClock.elapsedRealtime()
                quotaOut = aviso == "cuota"
                lastProblem = aviso ?: "error"
                retryMs = if (quotaOut) RETRY_QUOTA_MS else RETRY_MS
                quotaResetSec = c.getHeaderField("X-Voz-Reinicio")?.toLongOrNull() ?: 0L
                return null
            }
            quotaOut = false
            netFails = 0
            failedAt = 0L
            val tmp = File(dir, file.name + ".tmp")
            c.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
            tmp.renameTo(file)
            prune(dir)
            load(file)
        } catch (e: Exception) {
            // Un corte suelto del wifi no deja a Seri muda: solo tras 2 fallos seguidos se espera 10 s
            lastProblem = "red"
            if (++netFails >= 2) { failedAt = SystemClock.elapsedRealtime(); retryMs = RETRY_MS }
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
        val message: String,
        /** En qué pantallas se fue la cuota este mes (de más a menos). */
        val spending: List<ScreenSpend> = emptyList(),
        val model: String = "",
        val spentToday: Long = 0,
        val budgetToday: Long = 0,
        val dailyAverage: Long = 0,
        /** Hasta cuándo alcanza la cuota a este ritmo (segundos desde 1970); 0 = alcanza hasta el reinicio. */
        val lastsUntilSec: Long = 0
    )

    /** Lo que gastó una pantalla este mes: créditos, frases nuevas y frases repetidas (gratis). */
    class ScreenSpend(val screen: String, val credits: Long, val newPhrases: Int, val repeated: Int, val saved: Long)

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
                message = o.optString("mensaje"),
                spending = o.optJSONArray("gasto")?.let { g ->
                    (0 until g.length()).map { i ->
                        val x = g.getJSONObject(i)
                        ScreenSpend(x.optString("pantalla"), x.optLong("creditos"), x.optInt("nuevas"), x.optInt("repetidas"), x.optLong("ahorrados"))
                    }
                } ?: emptyList(),
                model = o.optString("modelo"),
                spentToday = o.optLong("gastadoHoy"),
                budgetToday = o.optLong("presupuestoHoy"),
                dailyAverage = o.optLong("promedioDiario"),
                lastsUntilSec = o.optLong("alcanzaHasta")
            )
        } catch (e: Exception) {
            null
        } finally {
            c.disconnect()
        }
    }

    /** Guarda hasta 1.200 frases en el teléfono (unos 100 MB como mucho): borra las más viejas. */
    private fun prune(dir: File) {
        val files = dir.listFiles { f -> f.name.endsWith(".wav") } ?: return
        if (files.size <= 1200) return
        files.sortedBy { it.lastModified() }.take(files.size - 1000).forEach { it.delete() }
    }

    private fun sha1(s: String): String =
        MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
}
