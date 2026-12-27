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
    /** Cuándo practicaste cada palabra por última vez en un ejercicio. */
    private const val KEY_USED = "practicadas"
    private const val DAY_MS = 86_400_000.0
    private const val MAX_DAYS = 30.0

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

    private fun loadUsed(context: Context): JSONObject =
        runCatching { JSONObject(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_USED, "{}") ?: "{}") }
            .getOrDefault(JSONObject())

    /**
     * Hasta [n] palabras tuyas, las que toca practicar ahora; si tienes menos, se completa con [fallback].
     * Salen primero las que llevan más días sin practicarse, y las que más te cuestan vuelven más seguido.
     * [sounds]: solo palabras que empiezan con esos sonidos (ver [soundOf]); null = todas.
     */
    fun top(context: Context, n: Int, fallback: List<String>, sounds: Set<String>? = null): List<String> {
        val used = loadUsed(context)
        val freq = pattern(context).toMap()
        val now = System.currentTimeMillis()
        // Veces que te costó x días sin practicarla (como mucho 30; nunca practicada = 30)
        fun priority(word: String, count: Int): Double {
            val last = used.optLong(word, 0L)
            val days = if (last == 0L) MAX_DAYS else ((now - last) / DAY_MS).coerceIn(0.0, MAX_DAYS)
            return days * count
        }
        // A igualdad, las de tus sonidos más frecuentes (por ejemplo P, T y K) y luego al azar
        val mine = all(context).shuffled()
            .filter { sounds == null || soundOf(it.first) in sounds }
            .sortedWith(compareByDescending<Pair<String, Int>> { priority(it.first, it.second) }.thenByDescending { freq[soundOf(it.first)] ?: 0 })
            .map { it.first }.take(n)
        return (mine + fallback.filter { normalize(it) !in mine }).take(n)
    }

    /** Igual que [top], pero anota que las practicaste hoy: así la próxima vez salen otras. */
    fun next(context: Context, n: Int, fallback: List<String> = emptyList(), sounds: Set<String>? = null): List<String> {
        val chosen = top(context, n, fallback, sounds)
        val mine = load(context)
        val used = loadUsed(context)
        chosen.map { normalize(it) }.filter { mine.has(it) }.forEach { used.put(it, System.currentTimeMillis()) }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_USED, used.toString()).apply()
        return chosen
    }

    /** ¿La frase tiene alguna de tus palabras? */
    fun appearsIn(context: Context, phrase: String): Boolean {
        val said = " " + phrase.split(" ").map { normalize(it) }.filter { it.isNotBlank() }.joinToString(" ") + " "
        return all(context).any { said.contains(" ${it.first} ") }
    }
}
