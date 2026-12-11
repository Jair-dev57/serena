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

    /** Con qué sonido empieza la palabra (para ver tu patrón), o null si no aplica. */
    fun soundOf(word: String): String? {
        val c = normalize(word).firstOrNull()?.let { java.text.Normalizer.normalize(it.toString(), java.text.Normalizer.Form.NFD)[0] } ?: return null
        return when (c) {
            'p' -> "P"; 't' -> "T"; 'c', 'k', 'q' -> "K"; 'b', 'v' -> "B/V"; 'd' -> "D"; 'g' -> "G"
            'm', 'n', 's' -> "M/N/S"; 'a', 'e', 'i', 'o', 'u' -> "vocal"; else -> null
        }
    }

    /** Tu patrón: los sonidos que más aparecen entre tus palabras, de más a menos. */
    fun pattern(context: Context): List<Pair<String, Int>> =
        all(context).mapNotNull { soundOf(it.first) }.groupingBy { it }.eachCount().toList().sortedByDescending { it.second }

    /** Hasta [n] palabras tuyas; si tienes menos, se completa con [fallback]. */
    fun top(context: Context, n: Int, fallback: List<String>): List<String> {
        // Primero las que más te costaron; a igualdad, las de tus sonidos más frecuentes (por ejemplo P, T y K)
        val freq = pattern(context).toMap()
        val mine = all(context).sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenByDescending { freq[soundOf(it.first)] ?: 0 }.thenBy { Math.random() })
            .map { it.first }.take(n)
        return (mine + fallback.filter { it !in mine }).take(n)
    }
}
