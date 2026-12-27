package com.example.serena.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * La sesion del dia que arma el servidor (ver server/ en el repositorio).
 * Son los mismos campos que SesionDeHoy y Paso del servidor.
 */
data class DailySession(
    val date: String,
    val totalMinutes: Int,
    val steps: List<DailyStep>,
    /** "claude" si Claude escribio las frases para tu nivel; "respaldo" si son las fijas. */
    val writtenBy: String = "respaldo",
    /** Tema de la semana (por ejemplo "Restaurantes y comida"). */
    val weeklyTheme: String = "",
    /** Contenido nuevo para Practicar: lectura, preguntas para conversar e inicios suaves. */
    val reading: List<String> = emptyList(),
    val questions: List<String> = emptyList(),
    val softStarts: List<String> = emptyList(),
    /** Frase del día que Seri te dice en Inicio (la escribe Claude; vacía = la de siempre). */
    val seriLine: String = ""
) {
    /**
     * Las frases de hoy para un ejercicio de Practicar (vacio = las de siempre).
     * Usa el nombre corto del ejercicio (Lectura, Charla, Inicio...).
     */
    fun contentForExercise(shortName: String): List<String> = when (shortName) {
        "Lectura", "Metronomo" -> reading.ifEmpty { prolonged() }
        "Charla" -> questions
        "Inicio" -> softStarts.ifEmpty { prolonged() }
        "Alargar" -> prolonged()
        // El patron de respiracion de hoy ("3-0-5-7") viene en el paso de respiracion de la sesion
        "Sosten" -> steps.firstOrNull { it.type == "RESPIRACION" }?.content.orEmpty()
        // Hablar suave junta alargar y inicio suave: las frases de cada parte van separadas por SOFT_SEPARATOR
        "Suave" -> prolonged() + SOFT_SEPARATOR + softStarts.ifEmpty { prolonged() }
        else -> emptyList()
    }

    private fun prolonged() = steps.firstOrNull { it.type == "SILABAS_PROLONGADAS" }?.content.orEmpty()
}

/** Separa las frases de alargar de las de inicio suave dentro de la lista de Hablar suave. */
const val SOFT_SEPARATOR = "\u0000"

data class DailyStep(
    /** Tipo fijo, por ejemplo RESPIRACION o SILABAS_PROLONGADAS. */
    val type: String,
    val title: String,
    val minutes: Int,
    val level: Int,
    val content: List<String>
)

/** De donde salio la sesion que se esta mostrando. */
enum class SessionSource(val label: String) {
    SERVER("Del servidor"),
    CACHE("Copia guardada (sin conexion al servidor)"),
    FALLBACK("Sesion de respaldo (sin conexion al servidor)")
}

/**
 * Pide la sesion de hoy al servidor y guarda una copia en el telefono,
 * para poder practicar aunque el servidor este apagado.
 */
class DailySessionRepository(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = context.applicationContext
        .getSharedPreferences("serena_server", Context.MODE_PRIVATE)

    /** Direccion del servidor, por ejemplo http://192.168.100.20:8080 (vacia si no se ha puesto). */
    var serverUrl: String
        get() = prefs.getString(KEY_URL, "") ?: ""
        set(value) = prefs.edit().putString(KEY_URL, normalizeUrl(value)).apply()

    suspend fun load(): Pair<DailySession, SessionSource> = withContext(Dispatchers.IO) {
        // Si quedaron resultados sin enviar (servidor apagado), se mandan primero
        runCatching { sendPending() }
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val diary = runCatching {
            AppDatabase.getInstance(appContext).blockEntryDao().getAll()
                .filter { it.word.isNotBlank() }
                .groupBy { it.word.trim().lowercase() }
                .entries.sortedByDescending { it.value.size }.take(5).map { it.key }
        }.getOrDefault(emptyList())
        // 3 de "Mis palabras difíciles" y 2 del diario; si faltan de un lado, se completa con el otro (el servidor recibe 5)
        val mine = runCatching { HardWords.top(appContext, 5, emptyList()) }.getOrDefault(emptyList())
        val words = (mine.take(3) + diary.take(2) + mine + diary).distinct().take(5)
        val fromServer = runCatching { fetch(words) }.getOrNull()
        if (fromServer != null) {
            prefs.edit().putString(KEY_CACHE, fromServer).apply()
            return@withContext parse(fromServer) to SessionSource.SERVER
        }
        val cached = prefs.getString(KEY_CACHE, null)?.let { runCatching { parse(it) }.getOrNull() }
        if (cached != null && cached.date == today) {
            return@withContext cached to SessionSource.CACHE
        }
        fallback(today) to SessionSource.FALLBACK
    }

    private fun fetch(words: List<String> = emptyList()): String? {
        val base = serverUrl
        if (base.isBlank()) return null
        val connection = URL("$base/api/sesion-de-hoy" + if (words.isEmpty()) "" else "?palabras=" + java.net.URLEncoder.encode(words.joinToString(","), "UTF-8")).openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = 3000
            // Si Claude aun esta escribiendo la sesion, puede tardar unos segundos
            connection.readTimeout = 60000
            if (connection.responseCode != 200) null
            else connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    /**
     * Manda la autoevaluacion de la sesion al servidor, que sube o baja tus niveles.
     * Devuelve el mensaje del servidor (por ejemplo "Subiste a nivel 2...") o null si no hubo conexion;
     * en ese caso se guarda y se envia la proxima vez que abras Inicio.
     */
    suspend fun sendResult(session: DailySession, severity: Int, anxiety: Int, note: String?): String? =
        withContext(Dispatchers.IO) {
            val pasos = JSONArray()
            session.steps.forEach { step ->
                pasos.put(JSONObject().put("tipo", step.type).put("nivel", step.level))
            }
            val body = JSONObject()
                .put("fecha", SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()))
                .put("gravedad", severity)
                .put("ansiedad", anxiety)
                .put("pasos", pasos)
            if (note != null) body.put("nota", note)

            val answer = runCatching { post(body.toString()) }.getOrNull()
            if (answer == null) {
                val old = JSONArray(prefs.getString(KEY_PENDING, "[]"))
                val pending = JSONArray()
                // Como mucho los ultimos 30, por si el servidor lleva mucho apagado
                for (i in maxOf(0, old.length() - 29) until old.length()) pending.put(old.getJSONObject(i))
                pending.put(body)
                prefs.edit().putString(KEY_PENDING, pending.toString()).apply()
                return@withContext null
            }
            runCatching { JSONObject(answer).optString("mensaje") }.getOrNull()?.ifBlank { null }
                ?: "Resultado guardado"
        }

    private fun sendPending() {
        val pending = JSONArray(prefs.getString(KEY_PENDING, "[]"))
        if (pending.length() == 0) return
        for (i in 0 until pending.length()) {
            if (post(pending.getJSONObject(i).toString()) == null) {
                // Sigue sin conexion: se guardan los que faltan y se intenta luego
                val rest = JSONArray()
                for (j in i until pending.length()) rest.put(pending.getJSONObject(j))
                prefs.edit().putString(KEY_PENDING, rest.toString()).apply()
                return
            }
        }
        prefs.edit().remove(KEY_PENDING).apply()
    }

    private fun post(json: String): String? {
        val base = serverUrl
        if (base.isBlank()) return null
        val connection = URL("$base/api/resultados").openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = 3000
            connection.readTimeout = 5000
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.outputStream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
            // Si el servidor lo rechaza no tiene sentido reintentarlo: se da por enviado
            if (connection.responseCode != 200) ""
            else connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        private const val KEY_URL = "url"
        private const val KEY_CACHE = "last_session_json"
        private const val KEY_PENDING = "pending_results"

        /** Acepta "192.168.100.20", "192.168.100.20:8080" o la direccion completa. */
        fun normalizeUrl(input: String): String {
            var url = input.trim().trimEnd('/')
            if (url.isEmpty()) return ""
            if (!url.startsWith("http://") && !url.startsWith("https://")) url = "http://$url"
            val hostPart = url.substringAfter("://")
            if (!hostPart.contains(":")) url = "$url:8080"
            return url
        }

        fun parse(json: String): DailySession {
            val root = JSONObject(json)
            val stepsJson = root.getJSONArray("pasos")
            val steps = (0 until stepsJson.length()).map { i ->
                val step = stepsJson.getJSONObject(i)
                val contentJson = step.optJSONArray("contenido")
                DailyStep(
                    type = step.getString("tipo"),
                    title = step.getString("titulo"),
                    minutes = step.getInt("minutos"),
                    level = step.optInt("nivel", 1),
                    content = if (contentJson == null) emptyList()
                    else (0 until contentJson.length()).map { contentJson.getString(it) }
                )
            }
            return DailySession(
                date = root.getString("fecha"),
                totalMinutes = root.getInt("minutosTotales"),
                steps = steps,
                writtenBy = root.optString("escritaPor", "respaldo"),
                weeklyTheme = root.optString("temaSemana", ""),
                reading = strings(root.optJSONArray("lectura")),
                questions = strings(root.optJSONArray("preguntas")),
                softStarts = strings(root.optJSONArray("iniciosSuaves")),
                seriLine = root.optString("fraseSeri", "")
            )
        }

        private fun strings(array: JSONArray?): List<String> =
            if (array == null) emptyList() else (0 until array.length()).map { array.getString(it) }

        /** La misma sesion fija del servidor, por si no hay conexion ni copia de hoy. */
        fun fallback(date: String) = DailySession(
            date = date,
            totalMinutes = 15,
            steps = listOf(
                DailyStep("RESPIRACION", "Respiración", 2, 1, emptyList()),
                DailyStep(
                    "SILABAS_PROLONGADAS", "Habla prolongada", 8, 1,
                    listOf(
                        "Me gusta caminar por la mañana temprano.",
                        "Hoy quiero hablar con calma.",
                        "El café de la esquina abre a las siete."
                    )
                ),
                DailyStep("PENSAMIENTO_TCC", "Pensamiento y ensayo: llamar al médico", 4, 1, emptyList()),
                DailyStep("AUTOEVALUACION", "Autoevaluación", 1, 1, emptyList())
            )
        )

        /**
         * Que ejercicio de la app se usa para cada tipo del servidor (por su shortName).
         * null = no abre un ejercicio (la autoevaluacion se hace al final de la sesion).
         */
        fun exerciseShortNameFor(type: String): String? = when (type) {
            "RESPIRACION" -> "Sosten"
            "SILABAS_PROLONGADAS", "PALABRAS_DIFICILES", "FRASES_CORTAS" -> "Suave"
            "LECTURA" -> "Lectura"
            // Hasta que existan las pantallas de TCC y llamadas, se practica como conversacion
            "HABLA_ESPONTANEA", "PENSAMIENTO_TCC", "LLAMADA_SIMULADA" -> "Charla"
            else -> null
        }
    }
}
