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

    class ReportText(val resumen: String, val consejos: List<String>)

    class Entry(
        val path: String, val kind: String, val at: Long, val metrics: VoiceMetrics,
        val gestures: GestureSummary? = null, val text: ReportText? = null
    )

    /** Mide el audio del video sin bloquear la pantalla. [kind]: lectura (mismo texto siempre) o libre. */
    fun analyzeAsync(context: Context, path: String, kind: String) {
        val app = context.applicationContext
        scope.launch {
            val pcm = AudioDecoder.decode(path)
            val metrics = if (pcm == null) {
                SpeechAnalyzer.analyze(ShortArray(0), 16000).copy(note = "No pude leer el sonido del video.")
            } else SpeechAnalyzer.analyze(pcm.samples, pcm.sampleRate)
            val first = Entry(path, kind, System.currentTimeMillis(), metrics)
            save(app, first)
            if (!metrics.usable) return@launch

            // 2. Gestos de la cara en los momentos marcados (todo en el teléfono)
            val times = GesturePlan.times(metrics)
            val frames = FaceFrames.extract(path, times)
            val gestures = GestureAnalyzer.analyze(frames, times.size, metrics.events)
            val second = Entry(path, kind, first.at, metrics, gestures)
            save(app, second)

            // 3. Seri (Claude, por tu servidor) escribe lo que notó. Solo viajan números, nunca el video.
            val text = runCatching { InformeClient.fetch(app, second, previous(app, second)) }.getOrNull()
            if (text != null) save(app, Entry(path, kind, first.at, metrics, gestures, text))
        }
    }

    /** La evaluación anterior del mismo tipo, para comparar. */
    fun previous(context: Context, e: Entry): Entry? =
        all(context).filter { it.kind == e.kind && it.at < e.at && it.metrics.usable }.lastOrNull()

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
        e.gestures?.let { g ->
            put("gest", JSONObject().apply {
                put("usable", g.usable); put("note", g.note ?: ""); put("face", g.facePercent)
                put("events", JSONArray().also { arr ->
                    g.perEvent.forEach { ev -> arr.put(JSONArray().put(ev.type.name).put(ev.startSec.toDouble()).put(JSONArray().also { gs -> ev.gestures.forEach { g -> gs.put(JSONArray().put(g.text).put(g.zone).put(g.level)) } })) }
                })
            })
        }
        e.text?.let { t -> put("text", JSONObject().put("resumen", t.resumen).put("consejos", JSONArray(t.consejos))) }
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
        val gestures = o.optJSONObject("gest")?.let { g ->
            val arr = g.getJSONArray("events")
            GestureSummary(
                usable = g.getBoolean("usable"), note = g.getString("note").ifBlank { null }, facePercent = g.getInt("face"),
                perEvent = (0 until arr.length()).map {
                    val ev = arr.getJSONArray(it)
                    val tags = ev.getJSONArray(2)
                    EventGestures(VoiceEvent.Type.valueOf(ev.getString(0)), ev.getDouble(1).toFloat(), (0 until tags.length()).map { i ->
                        // Formato nuevo: [texto, zona, nivel]; el viejo era solo texto
                        val t = tags.optJSONArray(i)
                        if (t != null) GestureTag(t.getString(0), t.getString(1), t.getInt(2)) else GestureTag(tags.getString(i), "cara", 1)
                    })
                }
            )
        }
        val text = o.optJSONObject("text")?.let { t ->
            val c = t.getJSONArray("consejos")
            ReportText(t.getString("resumen"), (0 until c.length()).map { c.getString(it) })
        }
        return Entry(path, o.getString("kind"), o.getLong("at"), m, gestures, text)
    }
}
