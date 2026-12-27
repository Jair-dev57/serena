package com.example.serena.server

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.time.Duration
import java.time.YearMonth

/** Una voz de tu cuenta de ElevenLabs, como la ve la app. */
@Serializable
data class VozDeCuenta(val id: String, val nombre: String, val descripcion: String = "", val tipo: String = "")

/** Cuánto gastó una pantalla este mes. */
@Serializable
data class GastoDePantalla(
    val pantalla: String,
    /** Créditos de ElevenLabs que gastó (frases nuevas). */
    val creditos: Long = 0,
    /** Frases nuevas que hubo que pedir a ElevenLabs. */
    val nuevas: Int = 0,
    /** Frases que salieron de la caché del servidor (no gastaron). */
    val repetidas: Int = 0,
    /** Créditos que se ahorraron gracias a la caché. */
    val ahorrados: Long = 0
)

/** Lo que la app muestra en Configuración > Voz de Seri. */
@Serializable
data class EstadoElevenLabs(
    /** true si el servidor tiene la clave (ELEVENLABS_API_KEY). */
    val activa: Boolean,
    /** Créditos gastados este mes (según ElevenLabs, o contados por el servidor si no se pudo preguntar). */
    val usados: Long = 0,
    /** Créditos del plan al mes (10.000 en el plan gratis). */
    val limite: Long = 0,
    /** Hasta aquí gasta Serena; después Seri muestra el texto escrito y te avisa. */
    val tope: Long = 0,
    /** Cuándo se reinicia la cuota (segundos desde 1970), 0 si no se sabe. */
    val reinicio: Long = 0,
    /** Frases guardadas en el servidor (ya no gastan). */
    val frasesGuardadas: Int = 0,
    val voces: List<VozDeCuenta> = emptyList(),
    /** id de la voz que usa Seri si no elegiste una. */
    val porDefecto: String = "",
    val mensaje: String = "",
    /** En qué pantallas se fue la cuota este mes (de más a menos). */
    val gasto: List<GastoDePantalla> = emptyList(),
    /** Modelo de ElevenLabs que se usa (Flash = medio crédito por letra). */
    val modelo: String = "",
    /** Créditos nuevos gastados hoy y lo que "toca" por día para que la cuota llegue al reinicio. */
    val gastadoHoy: Long = 0,
    val presupuestoHoy: Long = 0,
    /** Promedio de créditos por día en este ciclo. */
    val promedioDiario: Long = 0,
    /** Hasta cuándo alcanza la cuota a este ritmo (segundos desde 1970); 0 = alcanza hasta el reinicio. */
    val alcanzaHasta: Long = 0
)

/**
 * La voz de Seri con ElevenLabs (en internet). Pensada para gastar lo mínimo:
 * - Cada frase se pide UNA sola vez: se guarda en server/datos/voz-elevenlabs/ y también en el teléfono.
 * - Seri habla con ElevenLabs en todo (también en Conversar y la llamada).
 * - Hay un tope al mes: al llegar, la app te avisa y usa la voz del teléfono hasta que se reinicie la cuota.
 *
 * La clave se lee del entorno, igual que la de Claude:  export ELEVENLABS_API_KEY=...
 * Nunca va en la app ni en el repositorio.
 *
 * Opcionales:
 *  ELEVENLABS_MODELO  eleven_flash_v2_5 (por defecto: cuesta medio crédito por letra)
 *                     o eleven_multilingual_v2 (un poco más natural, cuesta el doble)
 *  ELEVENLABS_TOPE    créditos al mes que puede gastar Serena (por defecto 90 % del plan)
 */
class VozElevenLabs(
    private val clave: String? = System.getenv("ELEVENLABS_API_KEY")?.trim()?.takeIf { it.isNotEmpty() },
    private val modelo: String = System.getenv("ELEVENLABS_MODELO")?.trim()?.takeIf { it.isNotEmpty() } ?: "eleven_flash_v2_5",
    private val topeFijo: Long? = System.getenv("ELEVENLABS_TOPE")?.toLongOrNull(),
    private val carpeta: File = File("datos/voz-elevenlabs"),
) {
    private val api = "https://api.elevenlabs.io"
    private val cliente = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
    private val archivoUso = File(carpeta, "uso.json")

    @Serializable
    private data class UsoLocal(val mes: String = "", val creditos: Long = 0)

    @Serializable
    private data class GastoDelMes(
        val mes: String = "",
        val pantallas: Map<String, GastoDePantalla> = emptyMap(),
        /** Día de hoy (aaaa-mm-dd), lo gastado hoy y el presupuesto que se fijó al empezar el día. */
        val dia: String = "",
        val hoy: Long = 0,
        val presupuestoHoy: Long = 0
    )
    private val archivoGasto = File(carpeta, "gasto.json")

    // Lo último que dijo ElevenLabs de la cuota (se pregunta como mucho cada 10 minutos)
    @Volatile private var cuotaUsados = -1L
    @Volatile private var cuotaLimite = -1L
    @Volatile private var cuotaReinicio = 0L
    @Volatile private var cuotaLeidaEn = 0L
    @Volatile private var avisoTope = false

    val activa: Boolean get() = clave != null

    /** La voz que usa Seri si en la app no elegiste una: ELEVENLABS_VOZ (id) o la primera de [VOCES_SERI]. */
    fun vozPorDefecto(): String? =
        System.getenv("ELEVENLABS_VOZ")?.trim()?.takeIf { it.isNotEmpty() }?.let(::vozVigente) ?: VOCES_SERI.first().id

    /** Medio crédito por letra con los modelos Flash/Turbo; uno con los demás. */
    private fun creditosPorLetra(): Double = if ("flash" in modelo || "turbo" in modelo) 0.5 else 1.0

    private fun archivoDe(vozId: String, velocidad: Double, texto: String): File {
        val hash = MessageDigest.getInstance("SHA-1")
            .digest("$vozId|$modelo|$velocidad|$texto".toByteArray())
            .joinToString("") { "%02x".format(it) }
        return File(carpeta, "$hash.wav")
    }

    /**
     * La velocidad que acepta ElevenLabs (0,7 a 1,2), redondeada de a 0,1: así la misma frase
     * no se paga dos veces por una diferencia de velocidad que ni se nota.
     */
    private fun velocidadEl(v: Double): Double = (Math.round(v.coerceIn(0.7, 1.2) * 10) / 10.0)

    /**
     * El audio WAV de [texto] con la voz [vozId] de tu cuenta.
     * Devuelve null si no hay clave, se llegó al tope o ElevenLabs falló (entonces la app muestra el texto escrito).
     */
    fun hablar(vozId: String, textoOriginal: String, velocidad: Double, pantalla: String = "Otro"): ByteArray? {
        if (clave == null || vozId.isBlank()) return null
        // Mismo texto con espacios distintos = misma frase (así la caché acierta más)
        val texto = textoOriginal.replace(Regex("\\s+"), " ").trim()
        if (texto.isEmpty()) return null
        val vel = velocidadEl(velocidad)
        val archivo = archivoDe(vozId, vel, texto)
        val costo = Math.ceil(texto.length * creditosPorLetra()).toLong()
        if (archivo.length() > 44) {
            anotar(pantalla, 0, ahorrado = costo)
            return runCatching { archivo.readBytes() }.getOrNull()
        }
        // Presupuesto del día: si hoy ya se gastó lo que toca, lo menos importante va con la voz del teléfono
        if (enAhorro(pantalla)) return null

        if (!hayCuota(costo)) {
            if (!avisoTope) println("Voz de Seri: se llegó al tope de ElevenLabs de este mes. Seri muestra el texto escrito hasta que se reinicie.")
            avisoTope = true
            return null
        }
        val cuerpo = buildJsonObject {
            put("text", texto)
            put("model_id", modelo)
            // Flash/Turbo 2.5 aceptan fijar el idioma: así no se le escapa el acento en inglés
            if ("_v2_5" in modelo) put("language_code", "es")
            put("voice_settings", buildJsonObject {
                put("stability", 0.5)
                put("similarity_boost", 0.75)
                put("speed", vel)
            })
        }.toString()
        val id = URLEncoder.encode(vozId, Charsets.UTF_8)
        val pedido = HttpRequest.newBuilder(URI("$api/v1/text-to-speech/$id?output_format=pcm_24000"))
            .timeout(Duration.ofSeconds(30))
            .header("xi-api-key", clave)
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(cuerpo))
            .build()
        return runCatching {
            val resp = cliente.send(pedido, HttpResponse.BodyHandlers.ofByteArray())
            if (resp.statusCode() != 200) {
                val error = String(resp.body()).take(300)
                println("Voz de Seri: ElevenLabs respondió ${resp.statusCode()}: $error")
                if ("quota" in error) {
                    // ElevenLabs dice que ya no queda: no se le vuelve a pedir hasta revisar la cuota (10 min)
                    cuotaUsados = Long.MAX_VALUE / 4
                    cuotaLeidaEn = System.currentTimeMillis()
                }
                return@runCatching null
            }
            val wav = aWav(resp.body(), 24000)
            carpeta.mkdirs()
            val tmp = File(carpeta, archivo.name + ".tmp")
            tmp.writeBytes(wav)
            tmp.renameTo(archivo)
            sumarUso(costo)
            anotar(pantalla, costo, ahorrado = 0)
            println("Voz de Seri: +$costo créditos ($pantalla): ${texto.take(80)}")
            wav
        }.onFailure { println("Voz de Seri: no se pudo hablar con ElevenLabs (${it.message})") }.getOrNull()
    }

    /** true si ya se llegó al tope del mes. */
    fun sinCuota(): Boolean { leerCuota(); return maxOf(cuotaUsados, usoLocal()) >= tope() || avisoTope }

    /** Cuándo se reinicia la cuota (segundos desde 1970), 0 si no se sabe. */
    fun reinicio(): Long = cuotaReinicio

    /** ¿Queda cuota para gastar [costo] créditos sin pasar el tope? */
    private fun hayCuota(costo: Long): Boolean {
        leerCuota()
        val usados = maxOf(cuotaUsados, usoLocal())
        return usados + costo <= tope()
    }

    private fun tope(): Long {
        val limite = if (cuotaLimite > 0) cuotaLimite else 10_000L
        return topeFijo?.coerceAtMost(limite) ?: (limite * 9 / 10)
    }

    /** Pregunta a ElevenLabs cuánto va gastado este mes (necesita el permiso "User: read" en la clave). */
    private fun leerCuota(forzar: Boolean = false) {
        if (clave == null) return
        if (!forzar && System.currentTimeMillis() - cuotaLeidaEn < 10 * 60_000L) return
        cuotaLeidaEn = System.currentTimeMillis()
        runCatching {
            val r = HttpRequest.newBuilder(URI("$api/v1/user/subscription"))
                .timeout(Duration.ofSeconds(8)).header("xi-api-key", clave).GET().build()
            val resp = cliente.send(r, HttpResponse.BodyHandlers.ofString())
            if (resp.statusCode() == 200) {
                val o = json.parseToJsonElement(resp.body()).jsonObject
                cuotaUsados = o["character_count"]?.jsonPrimitive?.longOrNull ?: cuotaUsados
                cuotaLimite = o["character_limit"]?.jsonPrimitive?.longOrNull ?: cuotaLimite
                cuotaReinicio = o["next_character_count_reset_unix"]?.jsonPrimitive?.longOrNull ?: cuotaReinicio
                if (cuotaUsados < tope()) avisoTope = false
            }
        }
    }

    private fun usoLocal(): Long = runCatching {
        val u = json.decodeFromString(UsoLocal.serializer(), archivoUso.readText())
        if (u.mes == YearMonth.now().toString()) u.creditos else 0L
    }.getOrDefault(0L)

    @Synchronized
    private fun sumarUso(creditos: Long) {
        val mes = YearMonth.now().toString()
        val antes = usoLocal()
        runCatching {
            carpeta.mkdirs()
            archivoUso.writeText(json.encodeToString(UsoLocal.serializer(), UsoLocal(mes, antes + creditos)))
        }
        if (cuotaUsados >= 0) cuotaUsados += creditos
    }

    private fun gastoDelMes(): GastoDelMes = runCatching {
        val g = json.decodeFromString(GastoDelMes.serializer(), archivoGasto.readText())
        if (g.mes == YearMonth.now().toString()) g else GastoDelMes(YearMonth.now().toString())
    }.getOrDefault(GastoDelMes(YearMonth.now().toString()))

    /**
     * Lo que "toca" gastar por día para que la cuota dure hasta el reinicio: lo que queda dividido
     * por los días que faltan. Se fija al empezar el día (con un mínimo de 300 créditos).
     */
    private fun presupuestoParaHoy(): Long {
        leerCuota()
        val queda = (tope() - maxOf(cuotaUsados, usoLocal())).coerceAtLeast(0)
        return (queda / diasHastaReinicio()).coerceAtLeast(minOf(300L, queda))
    }

    private fun diasHastaReinicio(): Long {
        val ahora = System.currentTimeMillis() / 1000
        return if (cuotaReinicio > ahora) Math.ceil((cuotaReinicio - ahora) / 86400.0).toLong().coerceAtLeast(1)
        else (YearMonth.now().lengthOfMonth() - java.time.LocalDate.now().dayOfMonth + 1).toLong()
    }

    /** El día de hoy en el archivo de gasto (si cambió el día, empieza en cero con su presupuesto). */
    private fun conHoy(g: GastoDelMes): GastoDelMes {
        val dia = java.time.LocalDate.now().toString()
        return if (g.dia == dia) g else g.copy(dia = dia, hoy = 0, presupuestoHoy = presupuestoParaHoy())
    }

    /**
     * true si esta frase nueva no se debe pedir hoy: ya se gastó el presupuesto del día y la pantalla
     * es la charla libre (Conversar), que inventa frases nuevas todo el tiempo. Todas las demás
     * (ejercicios, Leer, Respirar, Misión, llamada...) siguen con la voz elegida hasta 1,5 veces el
     * presupuesto (y siempre hasta el tope del mes): Jair quiere que Seri suene siempre igual.
     */
    fun enAhorro(pantalla: String): Boolean {
        val g = conHoy(gastoDelMes())
        val limite = if (pantalla in AHORRO) g.presupuestoHoy else g.presupuestoHoy * 3 / 2
        return g.presupuestoHoy > 0 && g.hoy >= limite
    }

    /** Suma lo que gastó (o ahorró) una pantalla este mes, en datos/voz-elevenlabs/gasto.json. */
    @Synchronized
    private fun anotar(pantalla: String, creditos: Long, ahorrado: Long) {
        val g = conHoy(gastoDelMes()).let { it.copy(hoy = it.hoy + creditos) }
        val antes = g.pantallas[pantalla] ?: GastoDePantalla(pantalla)
        val ahora = if (creditos > 0) antes.copy(creditos = antes.creditos + creditos, nuevas = antes.nuevas + 1)
        else antes.copy(repetidas = antes.repetidas + 1, ahorrados = antes.ahorrados + ahorrado)
        runCatching {
            carpeta.mkdirs()
            archivoGasto.writeText(json.encodeToString(GastoDelMes.serializer(), g.copy(pantallas = g.pantallas + (pantalla to ahora))))
        }
    }

    /** En qué pantallas se fue la cuota este mes, de más a menos. */
    fun gasto(): List<GastoDePantalla> = gastoDelMes().pantallas.values.sortedByDescending { it.creditos }

    /** Para Configuración > Voz de Seri: cuota y voces de tu cuenta. */
    fun estado(): EstadoElevenLabs {
        if (clave == null) return EstadoElevenLabs(
            activa = false,
            mensaje = "El servidor no tiene la clave de ElevenLabs (export ELEVENLABS_API_KEY=... antes de ./gradlew run)."
        )
        leerCuota(forzar = true)
        val guardadas = carpeta.listFiles { f -> f.name.endsWith(".wav") }?.size ?: 0
        val (voces, mensaje) = voces()
        val usados = maxOf(cuotaUsados, usoLocal())
        val hoy = conHoy(gastoDelMes())
        // Ritmo: lo gastado en este ciclo dividido por los días que van (un ciclo = ~30 días antes del reinicio)
        val ahora = System.currentTimeMillis() / 1000
        val diasQueVan = if (cuotaReinicio > ahora) (30 - (cuotaReinicio - ahora) / 86400).coerceIn(1, 30)
        else java.time.LocalDate.now().dayOfMonth.toLong()
        val promedio = usados / diasQueVan
        val queda = (tope() - usados).coerceAtLeast(0)
        val alcanza = if (promedio > 0 && queda / promedio < diasHastaReinicio()) ahora + queda / promedio * 86400 else 0L
        return EstadoElevenLabs(
            activa = true,
            usados = usados,
            limite = if (cuotaLimite > 0) cuotaLimite else 10_000L,
            tope = tope(),
            reinicio = cuotaReinicio,
            frasesGuardadas = guardadas,
            voces = voces,
            porDefecto = vozPorDefecto() ?: "",
            mensaje = mensaje.ifEmpty { if (usados >= tope()) "Se llegó al tope de este mes: Seri muestra el texto escrito hasta que se reinicie la cuota." else "" },
            gasto = gasto(),
            modelo = modelo,
            gastadoHoy = hoy.hoy,
            presupuestoHoy = hoy.presupuestoHoy,
            promedioDiario = promedio,
            alcanzaHasta = alcanza
        )
    }

    /** Las voces de Seri (solo las de [VOCES_SERI]; las demás de la cuenta se ignoran). */
    private fun voces(): Pair<List<VozDeCuenta>, String> = VOCES_SERI to ""

    companion object {
        /** Única pantalla que en días de mucho uso pasa antes a la voz del teléfono (frases nuevas de la charla libre). */
        val AHORRO = setOf("Conversar")

        /**
         * Las voces de Seri (de ElevenLabs, en este orden; la primera es la de siempre).
         * Para agregar una (por ejemplo, una creada por Jair): añade una línea con su id
         * (lo ves en elevenlabs.io > Voices > ... > Copy voice ID), su nombre y cómo suena.
         * La app la muestra sola en Configuración > Voz de Seri, sin tocar nada más.
         */
        val VOCES_SERI = listOf(
            VozDeCuenta("AaOhDHYJ1XLZk74lXhdE", "Caleb", "Confiable y cercano", "library"),
            VozDeCuenta("6WwXjDDEMyNmFG95zycZ", "Eldrin", "Barítono claro", "library"),
            VozDeCuenta("g7LVvkPWALzPxOQbF6OE", "Jade", "Alegre y natural", "library"),
        )

        /**
         * Voces que ElevenLabs retira el 31 de diciembre de 2026 y la que las reemplaza (id viejo a id nuevo).
         * Si el teléfono todavía tiene elegida una vieja, Seri habla con su reemplazo.
         */
        val VOCES_RETIRADAS = mapOf(
            "iP95p4xoKVk53GoZ742B" to "AaOhDHYJ1XLZk74lXhdE", // Chris -> Caleb
            "JBFqnCBsd6RMkjVDRZzb" to "6WwXjDDEMyNmFG95zycZ", // George -> Eldrin
            "cgSgspJ2msm6clMCkdW9" to "g7LVvkPWALzPxOQbF6OE", // Jessica -> Jade
        )

        /** El id que hay que usar hoy: el mismo, o el del reemplazo si esa voz ya se retiró. */
        fun vozVigente(id: String): String = VOCES_RETIRADAS[id] ?: id

        /** Pone la cabecera WAV a audio PCM de 16 bits mono (lo que la app ya sabe leer). */
        fun aWav(pcm: ByteArray, frecuencia: Int): ByteArray {
            val out = ByteArrayOutputStream(pcm.size + 44)
            val h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            h.put("RIFF".toByteArray()); h.putInt(36 + pcm.size); h.put("WAVE".toByteArray())
            h.put("fmt ".toByteArray()); h.putInt(16); h.putShort(1); h.putShort(1)
            h.putInt(frecuencia); h.putInt(frecuencia * 2); h.putShort(2); h.putShort(16)
            h.put("data".toByteArray()); h.putInt(pcm.size)
            out.write(h.array()); out.write(pcm)
            return out.toByteArray()
        }
    }
}
