package com.example.serena.data.voice

import android.content.Context
import com.example.serena.data.DailySessionRepository
import com.example.serena.ui.screens.Welcome
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Manda los números medidos (no el video) al servidor para que Seri escriba lo que notó. */
object InformeClient {
    fun fetch(context: Context, e: VoiceStore.Entry, previous: VoiceStore.Entry?): VoiceStore.ReportText? {
        val base = DailySessionRepository(context).serverUrl
        if (base.isBlank()) return null
        val answers = Welcome.answers(context)
        val m = e.metrics
        val body = JSONObject().apply {
            put("nivel", Welcome.level(answers, m))
            put("meta", answers.goal ?: "")
            put("situacionesDificiles", JSONArray(answers.hardWhen.toList()))
            put("palabrasDificiles", JSONArray(runCatching {
                kotlinx.coroutines.runBlocking {
                    com.example.serena.data.AppDatabase.getInstance(context).blockEntryDao().getAll()
                        .filter { it.word.isNotBlank() }
                        .groupBy { it.word.trim().lowercase() }
                        .entries.sortedByDescending { it.value.size }.take(5)
                        .map { "${it.key} (${it.value.size})" }
                }
            }.getOrDefault(emptyList())))
            put("bloqueosPorMinuto", m.blocksPerMin.toDouble())
            put("pausaMasLarga", m.longestPauseSec.toDouble())
            put("palabrasPorMinuto", m.wordsPerMin)
            put("repeticiones", m.repetitions)
            put("alargamientos", m.prolongations)
            val tagsAt = e.gestures?.perEvent.orEmpty().associateBy { it.startSec }
            put("momentos", JSONArray().also { arr ->
                m.events.filter { it.type != VoiceEvent.Type.PAUSA_LARGA }.take(10).forEach { ev ->
                    arr.put(JSONObject().apply {
                        put("minuto", clock(ev.startSec))
                        put("tipo", when (ev.type) {
                            VoiceEvent.Type.POSIBLE_BLOQUEO -> "posible bloqueo"
                            VoiceEvent.Type.REPETICION -> "sonidos repetidos"
                            else -> "sonido alargado"
                        })
                        put("segundos", ev.lengthSec.toDouble())
                        put("gestos", JSONArray(tagsAt[ev.startSec]?.tags.orEmpty()))
                    })
                }
            })
            if (previous != null) {
                put("anterior", JSONObject().apply {
                    put("fecha", SimpleDateFormat("d 'de' MMMM", Locale.forLanguageTag("es")).format(Date(previous.at)))
                    put("bloqueosPorMinuto", previous.metrics.blocksPerMin.toDouble())
                    put("pausaMasLarga", previous.metrics.longestPauseSec.toDouble())
                })
            }
        }
        val c = URL("$base/api/informe").openConnection() as HttpURLConnection
        return try {
            c.requestMethod = "POST"
            c.doOutput = true
            c.connectTimeout = 3000
            c.readTimeout = 60000
            c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(body.toString().toByteArray()) }
            if (c.responseCode != 200) null
            else {
                val o = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
                val arr = o.optJSONArray("consejos") ?: JSONArray()
                VoiceStore.ReportText(o.getString("resumen"), (0 until arr.length()).map { arr.getString(it) })
            }
        } finally {
            c.disconnect()
        }
    }

    private fun clock(sec: Float): String { val s = sec.toInt(); return "%d:%02d".format(s / 60, s % 60) }
}
