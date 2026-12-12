package com.example.serena.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

/**
 * Misión de hoy: una cosa de la vida real para hacer hablando con alguien.
 *
 * - Cuatro niveles: 0 Muy fácil (familia y gente de confianza), 1 Fácil (tienda), 2 Media (llamada), 3 Difícil (desconocido o grupo).
 *   Subes con 3 misiones en las que te fue 6 o más y que le contaste a Seri. Bajas cuando quieras.
 * - Claude la escribe en el servidor con tu meta, tu nivel y tus palabras difíciles; sin servidor se usa una de la lista.
 * - Cada misión hecha le da una hoja nueva a la planta de Seri (florece con 15).
 * - Frasco de valentía: frases tuyas de lo que lograste.
 * Todo se guarda en el teléfono (SharedPreferences "serena_mision").
 */
object Missions {
    private const val PREFS = "serena_mision"
    const val CHANGES_PER_DAY = 3
    const val TO_LEVEL_UP = 3
    const val FLOWER_AT = 15

    val LEVELS = listOf("Muy fácil", "Fácil", "Media", "Difícil")
    val THEMES = listOf("Familia", "Tienda", "Llamada", "Desconocido")
    val MAX_LEVEL = 3
    val LEVEL_DESC = listOf(
        "Hablar con tu familia o alguien de confianza.",
        "Pedir algo, preguntar un precio.",
        "Llamar a pedir información o una cita.",
        "Preguntar a alguien en la calle, hablar en grupo."
    )

    /** Situaciones de Conversar que se abren al subir de nivel (título del rol, nivel que lo abre). */
    val UNLOCKS = listOf("Reclamar en una tienda" to 2, "Opinar en un grupo" to 3)

    data class Mission(val text: String, val words: List<String>)

    data class Entry(
        val date: String,
        val text: String,
        val level: Int,
        val before: Int,
        val after: Int,
        val stuck: String,
        val told: Boolean,
        val rest: Boolean = false
    )

    // Misiones de respaldo (sin servidor). Las palabras subrayadas empiezan con K, P o T.
    private val fallback = listOf(
        listOf(
            Mission("Llama a alguien de confianza y cuéntale qué almorzaste.", listOf("cuéntale", "qué")),
            Mission("Pregúntale a alguien de tu casa cómo le fue hoy.", listOf("cómo", "casa")),
            Mission("Cuéntale a tu familia una película que te gustó.", listOf("cuéntale", "película")),
            Mission("Pídele a alguien de tu casa que te pase algo en la mesa.", listOf("pídele", "pase")),
            Mission("Llama a un amigo y pregúntale qué planes tiene.", listOf("pregúntale", "planes", "tiene")),
            Mission("En la comida, cuenta algo que te pasó hoy.", listOf("cuenta", "pasó"))
        ),
        listOf(
            Mission("Pide un café y un pan en la tienda.", listOf("café", "pan", "tienda")),
            Mission("Pregunta cuánto cuesta algo en la caja.", listOf("cuánto", "cuesta", "caja")),
            Mission("Pide papas y pregunta el precio.", listOf("papas", "precio")),
            Mission("Pide un tinto en una cafetería.", listOf("tinto", "cafetería")),
            Mission("Pregunta en la tienda si tienen pilas.", listOf("tienen", "pilas")),
            Mission("Pide una bolsa y pregunta si recibe tarjeta.", listOf("tarjeta"))
        ),
        listOf(
            Mission("Llama a una pizzería y pregunta el precio de una grande.", listOf("pizzería", "precio")),
            Mission("Llama a una tienda y pregunta a qué hora cierran.", listOf("tienda", "qué")),
            Mission("Llama y pide una cita para cortarte el pelo.", listOf("cita", "cortarte", "pelo")),
            Mission("Llama a una farmacia y pregunta si tienen un producto.", listOf("tienen", "producto")),
            Mission("Llama a un restaurante y pregunta si hacen domicilios.", listOf("domicilios"))
        ),
        listOf(
            Mission("Pregúntale a un desconocido dónde queda la parada.", listOf("parada")),
            Mission("Pregunta a alguien en la calle dónde compra pan.", listOf("compra", "pan")),
            Mission("En un grupo, cuenta qué hiciste hoy.", listOf("cuenta", "qué")),
            Mission("Pregunta la hora a alguien en la calle y da las gracias.", listOf("hora")),
            Mission("En una conversación de grupo, da tu opinión sobre un tema.", listOf("tu", "tema"))
        )
    )

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun today() = LocalDate.now().toString()

    fun level(c: Context) = prefs(c).getInt("nivel", 0).coerceIn(0, MAX_LEVEL)
    fun progress(c: Context) = prefs(c).getInt("avance", 0)
    fun leaves(c: Context) = prefs(c).getInt("hojas", 0)

    fun changesLeft(c: Context): Int =
        if (prefs(c).getString("cambiosFecha", "") == today()) prefs(c).getInt("cambios", CHANGES_PER_DAY) else CHANGES_PER_DAY

    /** "hecha", "descanso" o "" (pendiente) para hoy. */
    fun status(c: Context): String = if (prefs(c).getString("estadoFecha", "") == today()) prefs(c).getString("estado", "") ?: "" else ""

    /** La misión de hoy si ya está elegida. */
    fun current(c: Context): Mission? {
        val p = prefs(c)
        // Versión 2: se agregó el nivel Familia; la misión guardada con los niveles viejos se vuelve a elegir
        if (p.getInt("version", 1) < 2) p.edit().putInt("version", 2).remove("misionFecha").putInt("nivel", 0).putInt("avance", 0).apply()
        if (p.getString("misionFecha", "") != today()) return null
        val text = p.getString("mision", "") ?: ""
        if (text.isBlank()) return null
        val words = runCatching { JSONArray(p.getString("misionPalabras", "[]")).let { a -> List(a.length()) { a.getString(it) } } }.getOrDefault(emptyList())
        return Mission(text, words)
    }

    private fun setCurrent(c: Context, m: Mission, lvl: Int) {
        prefs(c).edit().putString("misionFecha", today()).putString("mision", m.text).putInt("nivelHoy", lvl)
            .putString("misionPalabras", JSONArray(m.words).toString()).apply()
    }

    private fun localPick(c: Context, level: Int, skip: Set<String>): Mission {
        val list = fallback[level]
        val pool = list.filter { it.text !in skip }.ifEmpty { list }
        return pool[(LocalDate.now().dayOfYear + skip.size) % pool.size]
    }

    /** La misión de hoy: la guardada, o una nueva (Claude si hay servidor; si no, de la lista). */
    suspend fun todayMission(c: Context): Mission {
        current(c)?.let { return it }
        val m = fetch(c, level(c), recent(c)) ?: localPick(c, level(c), recent(c).toSet())
        setCurrent(c, m, level(c))
        return m
    }

    /** Cambiar misión (3 por día). Devuelve la nueva o null si ya no quedan cambios. */
    suspend fun change(c: Context, easier: Boolean = false): Mission? {
        val left = changesLeft(c)
        if (!easier && left <= 0) return null
        val old = current(c)?.text
        var lvl = level(c)
        if (easier && lvl > 0) lvl -= 1
        val skip = recent(c) + listOfNotNull(old)
        val m = fetch(c, lvl, skip) ?: localPick(c, lvl, skip.toSet())
        if (!easier) prefs(c).edit().putString("cambiosFecha", today()).putInt("cambios", left - 1).apply()
        setCurrent(c, m, lvl)
        if (easier) unrest(c)
        return m
    }

    /** El nivel de la misión de hoy (puede ser uno menos si pediste una más fácil). */
    fun todayLevel(c: Context): Int =
        if (prefs(c).getString("misionFecha", "") == today()) prefs(c).getInt("nivelHoy", level(c)).coerceIn(0, MAX_LEVEL) else level(c)

    fun rest(c: Context) {
        prefs(c).edit().putString("estadoFecha", today()).putString("estado", "descanso").apply()
        addEntry(c, Entry(today(), "Descanso", level(c), 0, 0, "", false, rest = true))
    }

    fun unrest(c: Context) {
        prefs(c).edit().putString("estado", "").apply()
        val h = history(c).filterNot { it.rest && it.date == today() }
        saveHistory(c, h)
    }

    data class Result(val leveledUp: Boolean, val newLevel: Int, val leaves: Int, val progress: Int)

    /** Guarda la misión hecha: antes, después, si te trabaste y si se la contaste a Seri. */
    fun complete(c: Context, before: Int, after: Int, stuck: String, told: Boolean): Result {
        val m = current(c)
        val p = prefs(c)
        var lvl = level(c)
        val doneLevel = todayLevel(c)
        var adv = progress(c)
        var up = false
        // Solo cuenta para subir si fue en tu nivel, te fue 6 o más y se lo contaste a Seri
        if (after >= 6 && told && doneLevel == lvl && lvl < MAX_LEVEL) {
            adv += 1
            if (adv >= TO_LEVEL_UP) { lvl += 1; adv = 0; up = true }
        }
        val leaves = leaves(c) + 1
        p.edit().putInt("nivel", lvl).putInt("avance", adv).putInt("hojas", leaves)
            .putString("estadoFecha", today()).putString("estado", "hecha")
            .putLong("regarPendiente", System.currentTimeMillis()).apply()
        val stripped = (m?.text ?: "Misión").trimEnd('.')
        addEntry(c, Entry(today(), stripped, doneLevel, before, after, stuck, told))
        return Result(up, lvl, leaves, adv)
    }

    /** Elegir el nivel que quieras (hasta Difícil de una). Si la misión de hoy no está hecha, se elige otra de ese nivel. */
    fun setLevel(c: Context, l: Int) {
        val e = prefs(c).edit().putInt("nivel", l.coerceIn(0, MAX_LEVEL)).putInt("avance", 0)
        if (status(c) != "hecha") e.remove("misionFecha")
        e.apply()
    }

    /** Bajar de nivel sin culpa. */
    fun levelDown(c: Context) {
        val l = level(c)
        if (l > 0) prefs(c).edit().putInt("nivel", l - 1).putInt("avance", 0).apply()
    }

    /** true una sola vez después de completar una misión: la planta hace la animación de regar. */
    fun takeWateringPending(c: Context): Boolean {
        val p = prefs(c)
        val t = p.getLong("regarPendiente", 0L)
        if (t == 0L) return false
        p.edit().remove("regarPendiente").apply()
        return true
    }

    // ---- Historial (Mi diario) ----

    fun history(c: Context): List<Entry> = runCatching {
        val a = JSONArray(prefs(c).getString("historial", "[]"))
        List(a.length()) { i ->
            val o = a.getJSONObject(i)
            Entry(o.getString("fecha"), o.getString("mision"), o.optInt("nivel"), o.optInt("antes"), o.optInt("despues"),
                o.optString("trabe"), o.optBoolean("conto"), o.optBoolean("descanso"))
        }
    }.getOrDefault(emptyList())

    private fun saveHistory(c: Context, list: List<Entry>) {
        val a = JSONArray()
        list.take(120).forEach { e ->
            a.put(JSONObject().put("fecha", e.date).put("mision", e.text).put("nivel", e.level).put("antes", e.before)
                .put("despues", e.after).put("trabe", e.stuck).put("conto", e.told).put("descanso", e.rest))
        }
        prefs(c).edit().putString("historial", a.toString()).apply()
    }

    private fun addEntry(c: Context, e: Entry) = saveHistory(c, listOf(e) + history(c))

    private fun recent(c: Context) = history(c).filterNot { it.rest }.take(7).map { it.text }

    // ---- Frasco de valentía ----

    fun jar(c: Context): List<String> = runCatching {
        val a = JSONArray(prefs(c).getString("frasco", "[]")); List(a.length()) { a.getString(it) }
    }.getOrDefault(emptyList())

    fun addToJar(c: Context, phrase: String) {
        val t = phrase.trim().take(160)
        if (t.isBlank()) return
        prefs(c).edit().putString("frasco", JSONArray(listOf(t) + jar(c).take(199)).toString()).apply()
    }

    // ---- Servidor (Claude) ----

    private fun post(c: Context, path: String, body: JSONObject): JSONObject? {
        val base = DailySessionRepository(c).serverUrl
        if (base.isBlank()) return null
        val conn = URL("$base$path").openConnection() as HttpURLConnection
        return try {
            conn.requestMethod = "POST"; conn.doOutput = true
            conn.connectTimeout = 3000; conn.readTimeout = 25000
            conn.setRequestProperty("Content-Type", "application/json")
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            if (conn.responseCode != 200) null else JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        } catch (e: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun fetch(c: Context, level: Int, recent: List<String>): Mission? = withContext(Dispatchers.IO) {
        val goal = c.getSharedPreferences("serena_bienvenida", Context.MODE_PRIVATE).getString("meta", "") ?: ""
        val words = HardWords.top(c, 6, emptyList())
        val body = JSONObject().put("nivel", level).put("meta", goal).put("palabras", JSONArray(words)).put("recientes", JSONArray(recent))
        val o = post(c, "/api/mision", body) ?: return@withContext null
        val text = o.optString("texto").trim()
        if (text.isBlank()) return@withContext null
        val a = o.optJSONArray("palabras") ?: JSONArray()
        Mission(text, List(a.length()) { a.getString(it) })
    }

    /** Seri te hace una pregunta sobre lo que contaste. Sin servidor, una pregunta según el nivel. */
    suspend fun question(c: Context, mission: String, told: String): String = withContext(Dispatchers.IO) {
        post(c, "/api/mision/pregunta", JSONObject().put("mision", mission).put("relato", told))
            ?.optString("texto")?.takeIf { it.isNotBlank() }
            ?: listOf("¿Qué te dijo?", "¿Qué te respondió la persona?", "¿Qué te dijeron al contestar?", "¿Cómo reaccionó la persona?")[todayLevel(c)]
    }
}
