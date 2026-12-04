package com.example.serena.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
    val steps: List<DailyStep>
)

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
    private val prefs = context.applicationContext
        .getSharedPreferences("serena_server", Context.MODE_PRIVATE)

    /** Direccion del servidor, por ejemplo http://192.168.100.20:8080 (vacia si no se ha puesto). */
    var serverUrl: String
        get() = prefs.getString(KEY_URL, "") ?: ""
        set(value) = prefs.edit().putString(KEY_URL, normalizeUrl(value)).apply()

    suspend fun load(): Pair<DailySession, SessionSource> = withContext(Dispatchers.IO) {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val fromServer = runCatching { fetch() }.getOrNull()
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

    private fun fetch(): String? {
        val base = serverUrl
        if (base.isBlank()) return null
        val connection = URL("$base/api/sesion-de-hoy").openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = 3000
            connection.readTimeout = 5000
            if (connection.responseCode != 200) null
            else connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        private const val KEY_URL = "url"
        private const val KEY_CACHE = "last_session_json"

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
                steps = steps
            )
        }

        /** La misma sesion fija del servidor, por si no hay conexion ni copia de hoy. */
        fun fallback(date: String) = DailySession(
            date = date,
            totalMinutes = 15,
            steps = listOf(
                DailyStep("RESPIRACION", "Respiracion", 2, 1, emptyList()),
                DailyStep(
                    "SILABAS_PROLONGADAS", "Habla prolongada", 8, 1,
                    listOf(
                        "Me gusta caminar por la manana temprano.",
                        "Hoy quiero hablar con calma.",
                        "El cafe de la esquina abre a las siete."
                    )
                ),
                DailyStep("PENSAMIENTO_TCC", "Pensamiento y ensayo: llamar al medico", 4, 1, emptyList()),
                DailyStep("AUTOEVALUACION", "Autoevaluacion", 1, 1, emptyList())
            )
        )

        /**
         * Que ejercicio de la app se usa para cada tipo del servidor (por su shortName).
         * null = no abre un ejercicio (la autoevaluacion se hace al final de la sesion).
         */
        fun exerciseShortNameFor(type: String): String? = when (type) {
            "RESPIRACION" -> "Sosten"
            "SILABAS_PROLONGADAS", "PALABRAS_DIFICILES", "FRASES_CORTAS", "LECTURA" -> "Metronomo"
            // Hasta que existan las pantallas de TCC y llamadas, se practica como conversacion
            "HABLA_ESPONTANEA", "PENSAMIENTO_TCC", "LLAMADA_SIMULADA" -> "Charla"
            else -> null
        }
    }
}
