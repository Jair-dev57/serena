package com.example.serena.data

import android.content.Context
import org.json.JSONObject

/**
 * Mis palabras difíciles: las palabras donde te trabaste, con cuántas veces.
 * Se guardan en el teléfono (sin base de datos). Las confirma el usuario al terminar una charla o llamada,
 * y los ejercicios las usan para practicar justo lo que más cuesta.
 */
object HardWords {
    private const val PREFS = "serena_palabras"
    private const val KEY = "palabras"

    private val stop = setOf(
        "que", "para", "con", "una", "uno", "por", "los", "las", "del", "pero", "como", "muy", "sin", "mas", "más",
        "mi", "tu", "su", "este", "esta", "eso", "esa", "ese", "hay", "fue", "son", "era", "soy", "estoy", "pues", "bueno"
    )

    fun normalize(raw: String): String = raw.lowercase().trim { !it.isLetter() }

    /** ¿Vale la pena preguntar por esta palabra? (tres letras o más y no es una palabra muy común) */
    fun isCandidate(word: String): Boolean = word.length >= 3 && word !in stop

    private fun load(context: Context): JSONObject =
        runCatching { JSONObject(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "{}") ?: "{}") }
            .getOrDefault(JSONObject())

    private fun save(context: Context, obj: JSONObject) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, obj.toString()).apply()
    }

    fun add(context: Context, words: Collection<String>) {
        val obj = load(context)
        words.map { normalize(it) }.filter { it.isNotBlank() }.forEach { w -> obj.put(w, obj.optInt(w, 0) + 1) }
        save(context, obj)
    }

    fun remove(context: Context, word: String) {
        val obj = load(context)
        obj.remove(normalize(word))
        save(context, obj)
    }

    /** Todas, de las que más te cuestan a las que menos. */
    fun all(context: Context): List<Pair<String, Int>> {
        val obj = load(context)
        return obj.keys().asSequence().map { it to obj.optInt(it, 1) }.sortedByDescending { it.second }.toList()
    }

    /** Hasta [n] palabras tuyas; si tienes menos, se completa con [fallback]. */
    fun top(context: Context, n: Int, fallback: List<String>): List<String> {
        val mine = all(context).map { it.first }.take(n)
        return (mine + fallback.filter { it !in mine }).take(n)
    }
}
