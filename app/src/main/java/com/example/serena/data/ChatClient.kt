package com.example.serena.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Seri contesta en la charla: manda lo dicho hasta ahora al servidor y vuelve la respuesta de Claude. */
object ChatClient {
    data class Reply(val text: String, val ends: Boolean)

    /** [turns]: pares ("seri" o "tu", texto). Devuelve null si no hay servidor o Claude no responde. */
    fun reply(context: Context, topic: String, turns: List<Pair<String, String>>, answers: Int, maxAnswers: Int, mode: String = ""): Reply? {
        val base = DailySessionRepository(context).serverUrl
        if (base.isBlank()) return null
        val body = JSONObject().apply {
            put("tema", topic)
            put("respuestasDadas", answers)
            put("maxRespuestas", maxAnswers)
            if (mode.isNotBlank()) put("modo", mode)
            put("turnos", JSONArray().also { arr ->
                turns.forEach { (who, text) -> arr.put(JSONObject().put("rol", who).put("texto", text)) }
            })
        }
        val c = URL("$base/api/conversar").openConnection() as HttpURLConnection
        return try {
            c.requestMethod = "POST"
            c.doOutput = true
            c.connectTimeout = 3000
            c.readTimeout = 30000
            c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(body.toString().toByteArray()) }
            if (c.responseCode != 200) null
            else {
                val o = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
                Reply(o.getString("texto"), o.optBoolean("termina", false))
            }
        } catch (e: Exception) {
            null
        } finally {
            c.disconnect()
        }
    }

    /** Una llamada simulada inventada por Claude: a dónde llamas, qué necesitas, quién contesta y lo que sabe. */
    data class Call(val name: String, val goal: String, val who: String, val brief: String, val greeting: String)

    /** Pide al servidor una llamada nueva (distinta cada vez). null si no hay servidor o Claude no responde. Bloquea. */
    fun newCall(context: Context, hardWords: List<String>): Call? {
        val base = DailySessionRepository(context).serverUrl
        if (base.isBlank()) return null
        val c = runCatching { URL("$base/api/llamada").openConnection() as HttpURLConnection }.getOrNull() ?: return null
        return try {
            c.requestMethod = "POST"
            c.doOutput = true
            c.connectTimeout = 3000
            c.readTimeout = 8000 // el timbre no debe sonar para siempre: si tarda, se usa una llamada guardada
            c.setRequestProperty("Content-Type", "application/json")
            val body = JSONObject().put("palabras", JSONArray().also { a -> hardWords.forEach { a.put(it) } })
            c.outputStream.use { it.write(body.toString().toByteArray()) }
            if (c.responseCode != 200) null
            else {
                val o = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
                Call(o.getString("nombre"), o.optString("objetivo"), o.optString("quien"), o.getString("ficha"), o.getString("saludo"))
            }
        } catch (e: Exception) {
            null
        } finally {
            c.disconnect()
        }
    }
}
