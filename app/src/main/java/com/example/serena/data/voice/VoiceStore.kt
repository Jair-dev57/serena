package com.example.serena.data.voice

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/** Guarda en el teléfono lo que se midió de cada video, y lo mide en segundo plano. */
object VoiceStore {
    private const val PREFS = "serena_voz"
    const val KIND_LECTURA = "lectura"
    const val KIND_LIBRE = "libre"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    class Entry(val path: String, val kind: String, val at: Long, val metrics: VoiceMetrics)

    /** Mide el audio del video sin bloquear la pantalla. [kind]: lectura (mismo texto siempre) o libre. */
    fun analyzeAsync(context: Context, path: String, kind: String) {
        val app = context.applicationContext
        scope.launch {
            val pcm = AudioDecoder.decode(path)
            val metrics = if (pcm == null) {
                SpeechAnalyzer.analyze(ShortArray(0), 16000).copy(note = "No pude leer el sonido del video.")
            } else SpeechAnalyzer.analyze(pcm.samples, pcm.sampleRate)
            save(app, Entry(path, kind, System.currentTimeMillis(), metrics))
        }
    }

    fun get(context: Context, path: String): Entry? =
        prefs(context).getString(path, null)?.let { runCatching { fromJson(path, JSONObject(it)) }.getOrNull() }

    fun all(context: Context): List<Entry> =
        prefs(context).all.mapNotNull { (k, v) -> (v as? String)?.let { runCatching { fromJson(k, JSONObject(it)) }.getOrNull() } }
            .sortedBy { it.at }

    fun latest(context: Context, kind: String): Entry? = all(context).lastOrNull { it.kind == kind }

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun save(c: Context, e: Entry) {
        prefs(c).edit().putString(e.path, toJson(e).toString()).apply()
    }

    private fun toJson(e: Entry) = JSONObject().apply {
        val m = e.metrics
        put("kind", e.kind); put("at", e.at)
        put("usable", m.usable); put("note", m.note ?: "")
        put("duration", m.durationSec.toDouble()); put("span", m.spanSec.toDouble())
        put("speech", m.speechPercent); put("syll", m.syllablesPerSec.toDouble()); put("wpm", m.wordsPerMin)
        put("pause", m.longestPauseSec.toDouble()); put("bpm", m.blocksPerMin.toDouble())
        put("rep", m.repetitions); put("pro", m.prolongations)
        put("events", JSONArray().also { arr ->
            m.events.forEach { arr.put(JSONArray().put(it.type.name).put(it.startSec.toDouble()).put(it.endSec.toDouble())) }
        })
        put("env", m.envelope.joinToString(",") { "%.2f".format(java.util.Locale.US, it) })
    }

    private fun fromJson(path: String, o: JSONObject): Entry {
        val events = o.getJSONArray("events").let { a ->
            (0 until a.length()).map {
                val e = a.getJSONArray(it)
                VoiceEvent(VoiceEvent.Type.valueOf(e.getString(0)), e.getDouble(1).toFloat(), e.getDouble(2).toFloat())
            }
        }
        val m = VoiceMetrics(
            usable = o.getBoolean("usable"), note = o.getString("note").ifBlank { null },
            durationSec = o.getDouble("duration").toFloat(), spanSec = o.getDouble("span").toFloat(),
            speechPercent = o.getInt("speech"), syllablesPerSec = o.getDouble("syll").toFloat(), wordsPerMin = o.getInt("wpm"),
            longestPauseSec = o.getDouble("pause").toFloat(), blocksPerMin = o.getDouble("bpm").toFloat(),
            repetitions = o.getInt("rep"), prolongations = o.getInt("pro"), events = events,
            envelope = o.getString("env").split(",").mapNotNull { it.toFloatOrNull() }
        )
        return Entry(path, o.getString("kind"), o.getLong("at"), m)
    }
}
