package com.example.serena.data.voice

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Ejemplos etiquetados por el usuario ("sí fue un bloqueo" / "no"). Se guardan solo en el teléfono.
 * Sirven para ajustar la detección y, más adelante, entrenar un modelo personal.
 */
object LabelStore {
    private const val PREFS = "serena_etiquetas"
    private const val KEY = "items"

    data class Label(
        val video: String, val type: String, val startSec: Float, val endSec: Float,
        val real: Boolean, val gestures: List<String>, val at: Long
    )

    private fun load(context: Context): JSONArray =
        try { JSONArray(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "[]")) } catch (e: Exception) { JSONArray() }

    fun save(context: Context, video: String, ev: VoiceEvent, real: Boolean, gestures: List<String>) {
        val arr = load(context)
        // Si ya estaba etiquetado este momento, se reemplaza
        val keep = JSONArray()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (!(o.getString("video") == video && Math.abs(o.getDouble("start") - ev.startSec) < 0.05)) keep.put(o)
        }
        keep.put(JSONObject().apply {
            put("video", video); put("type", ev.type.name)
            put("start", ev.startSec.toDouble()); put("end", ev.endSec.toDouble())
            put("real", real); put("gestures", JSONArray(gestures)); put("at", System.currentTimeMillis())
        })
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, keep.toString()).apply()
    }

    fun get(context: Context, video: String, ev: VoiceEvent): Boolean? {
        val arr = load(context)
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.getString("video") == video && Math.abs(o.getDouble("start") - ev.startSec) < 0.05) return o.getBoolean("real")
        }
        return null
    }

    fun count(context: Context): Int = load(context).length()
    fun countReal(context: Context): Int {
        val arr = load(context); var n = 0
        for (i in 0 until arr.length()) if (arr.getJSONObject(i).getBoolean("real")) n++
        return n
    }
}
