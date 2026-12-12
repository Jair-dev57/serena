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

    /** Un momento de una charla (Conversar): un clip de audio con tu respuesta. */
    fun saveClip(context: Context, clipPath: String, word: String, real: Boolean, source: String) {
        val arr = load(context)
        arr.put(JSONObject().apply {
            put("video", clipPath); put("type", "CLIP_$source"); put("word", word)
            put("start", 0.0); put("end", 0.0); put("real", real); put("gestures", JSONArray()); put("at", System.currentTimeMillis())
        })
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, arr.toString()).apply()
    }

    /** Una charla de Conversar sin audio: todas las palabras que dijiste y en cuáles marcaste que te trabaste. */
    fun saveWords(context: Context, all: List<String>, stuck: List<String>) {
        val arr = load(context)
        arr.put(JSONObject().apply {
            put("video", ""); put("type", "PALABRAS_CONVERSAR"); put("words", JSONArray(all)); put("stuck", JSONArray(stuck))
            put("start", 0.0); put("end", 0.0); put("real", stuck.isNotEmpty()); put("gestures", JSONArray()); put("at", System.currentTimeMillis())
        })
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, arr.toString()).apply()
    }

    /** Una palabra grabada sola, con lo que tú dijiste que pasó: FLUIDO, REPETICION o BLOQUEO. */
    fun saveSample(context: Context, path: String, word: String, kind: String) {
        val arr = load(context)
        arr.put(JSONObject().apply {
            put("video", path); put("type", "PALABRA_$kind"); put("word", word)
            put("start", 0.0); put("end", 0.0); put("real", kind != "FLUIDO"); put("gestures", JSONArray()); put("at", System.currentTimeMillis())
        })
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, arr.toString()).apply()
    }

    /** Grabaciones de audio con tu marca (palabras o clips), la meta es llegar a unas 200. */
    fun audioCount(context: Context): Int {
        // Lo que graban los ejercicios con voz (Hablar suave, Soltar bloqueo) + las palabras grabadas con tu marca
        val own = context.filesDir.listFiles()?.count { it.isFile && (it.name.startsWith("serena_recording_") || it.name.startsWith("serena_pullout_")) } ?: 0
        val arr = load(context); var n = 0
        for (i in 0 until arr.length()) {
            val t = arr.getJSONObject(i).optString("type")
            if (t.startsWith("PALABRA_")) n++
        }
        return own + n
    }

    fun count(context: Context): Int = load(context).length()
    fun countReal(context: Context): Int {
        val arr = load(context); var n = 0
        for (i in 0 until arr.length()) if (arr.getJSONObject(i).getBoolean("real")) n++
        return n
    }
}
