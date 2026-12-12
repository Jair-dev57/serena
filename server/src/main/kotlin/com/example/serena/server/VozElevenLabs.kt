package com.example.serena.server

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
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

/** Lo que la app muestra en Configuración > Voz de Seri. */
@Serializable
data class EstadoElevenLabs(
    /** true si el servidor tiene la clave (ELEVENLABS_API_KEY). */
    val activa: Boolean,
    /** Créditos gastados este mes (según ElevenLabs, o contados por el servidor si no se pudo preguntar). */
    val usados: Long = 0,
    /** Créditos del plan al mes (10.000 en el plan gratis). */
    val limite: Long = 0,
    /** Hasta aquí gasta Serena; después usa la voz del teléfono y te avisa. */
    val tope: Long = 0,
    /** Cuándo se reinicia la cuota (segundos desde 1970), 0 si no se sabe. */
    val reinicio: Long = 0,
    /** Frases guardadas en el servidor (ya no gastan). */
    val frasesGuardadas: Int = 0,
    val voces: List<VozDeCuenta> = emptyList(),
    /** id de la voz que usa Seri si no elegiste una. */
    val porDefecto: String = "",
    val mensaje: String = ""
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

    // Lo último que dijo ElevenLabs de la cuota (se pregunta como mucho cada 10 minutos)
    @Volatile private var cuotaUsados = -1L
    @Volatile private var cuotaLimite = -1L
    @Volatile private var cuotaReinicio = 0L
    @Volatile private var cuotaLeidaEn = 0L
    @Volatile private var avisoTope = false

    val activa: Boolean get() = clave != null

    @Volatile private var vocesCache: List<VozDeCuenta> = emptyList()
    @Volatile private var vocesLeidasEn = 0L

    /**
     * La voz que usa Seri si en la app no elegiste una: ELEVENLABS_VOZ (id) o la primera de tu cuenta
     * (primero las que diseñaste o agregaste de la biblioteca, al final las de ElevenLabs).
     */
    fun vozPorDefecto(): String? {
        System.getenv("ELEVENLABS_VOZ")?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        if (vocesCache.isEmpty() || System.currentTimeMillis() - vocesLeidasEn > 10 * 60_000L) voces()
        return vocesCache.firstOrNull()?.id
    }

    /** Medio crédito por letra con los modelos Flash/Turbo; uno con los demás. */
    private fun creditosPorLetra(): Double = if ("flash" in modelo || "turbo" in modelo) 0.5 else 1.0

    private fun archivoDe(vozId: String, velocidad: Double, texto: String): File {
        val hash = MessageDigest.getInstance("SHA-1")
            .digest("$vozId|$modelo|$velocidad|$texto".toByteArray())
            .joinToString("") { "%02x".format(it) }
        return File(carpeta, "$hash.wav")
    }

    /** La velocidad que acepta ElevenLabs (0,7 a 1,2), redondeada para que la caché acierte más. */
    private fun velocidadEl(v: Double): Double = (Math.round(v.coerceIn(0.7, 1.2) * 20) / 20.0)

    /**
     * El audio WAV de [texto] con la voz [vozId] de tu cuenta.
     * Devuelve null si no hay clave, se llegó al tope o ElevenLabs falló (entonces la app usa la voz del teléfono).
     */
    fun hablar(vozId: String, texto: String, velocidad: Double): ByteArray? {
        if (clave == null || vozId.isBlank()) return null
        val vel = velocidadEl(velocidad)
        val archivo = archivoDe(vozId, vel, texto)
        if (archivo.length() > 44) return runCatching { archivo.readBytes() }.getOrNull()

        val costo = Math.ceil(texto.length * creditosPorLetra()).toLong()
        if (!hayCuota(costo)) {
            if (!avisoTope) println("Voz de Seri: se llegó al tope de ElevenLabs de este mes. Seri usa la voz del teléfono hasta que se reinicie.")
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
        return EstadoElevenLabs(
            activa = true,
            usados = usados,
            limite = if (cuotaLimite > 0) cuotaLimite else 10_000L,
            tope = tope(),
            reinicio = cuotaReinicio,
            frasesGuardadas = guardadas,
            voces = voces,
            porDefecto = vozPorDefecto() ?: "",
            mensaje = mensaje.ifEmpty { if (usados >= tope()) "Se llegó al tope de este mes: Seri usa la voz del teléfono hasta que se reinicie la cuota." else "" }
        )
    }

    /** Las voces de tu cuenta (y un mensaje si no se pudieron leer). */
    private fun voces(): Pair<List<VozDeCuenta>, String> {
        var mensaje = ""
        val voces = runCatching {
            val r = HttpRequest.newBuilder(URI("$api/v1/voices"))
                .timeout(Duration.ofSeconds(8)).header("xi-api-key", clave).GET().build()
            val resp = cliente.send(r, HttpResponse.BodyHandlers.ofString())
            if (resp.statusCode() != 200) {
                mensaje = "ElevenLabs no dejó ver tus voces (${resp.statusCode()}). Revisa que la clave tenga el permiso Voices: read."
                emptyList()
            } else {
                json.parseToJsonElement(resp.body()).jsonObject["voices"]?.jsonArray.orEmpty().mapNotNull { v ->
                    val o = v.jsonObject
                    val id = o["voice_id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                    val tipo = o["category"]?.jsonPrimitive?.contentOrNull ?: ""
                    VozDeCuenta(
                        id = id,
                        nombre = o["name"]?.jsonPrimitive?.contentOrNull ?: id,
                        descripcion = describir(o),
                        tipo = tipo
                    )
                }
                    // primero las que diseñaste tú; las de ElevenLabs al final
                    .sortedBy { if (it.tipo == "premade") 1 else 0 }
            }
        }.getOrElse { mensaje = "No se pudo hablar con ElevenLabs (${it.message})."; emptyList() }
        if (voces.isNotEmpty()) { vocesCache = voces; vocesLeidasEn = System.currentTimeMillis() }
        return voces to mensaje
    }

    private fun describir(o: JsonObject): String {
        val labels = o["labels"] as? JsonObject
        val partes = listOfNotNull(
            labels?.get("gender")?.jsonPrimitive?.contentOrNull,
            labels?.get("accent")?.jsonPrimitive?.contentOrNull,
            labels?.get("age")?.jsonPrimitive?.contentOrNull,
        )
        val tipo = when (o["category"]?.jsonPrimitive?.contentOrNull) {
            "generated" -> "diseñada por ti"
            "premade" -> "de ElevenLabs"
            "cloned", "professional" -> "clonada"
            else -> null
        }
        return (listOfNotNull(tipo) + partes).joinToString(" · ")
    }

    companion object {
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
