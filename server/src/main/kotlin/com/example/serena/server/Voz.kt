package com.example.serena.server

import kotlinx.serialization.Serializable
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

/**
 * Lo que pide la app: el texto que dice Seri, con qué voz y a qué velocidad.
 * [voz] es una voz de Kokoro (ef_dora, em_alex, em_santa) o una de ElevenLabs ("el:" + id de la voz).
 * [respaldo] es la voz de Kokoro que se usa si ElevenLabs no puede (sin clave, tope del mes o falla).
 * [vivo] = true en la conversación en vivo: ahí siempre Kokoro, para no gastar cuota de ElevenLabs.
 */
@Serializable
data class PedidoDeVoz(
    val texto: String,
    val voz: String = "ef_dora",
    val velocidad: Double = 0.9,
    val respaldo: String = "ef_dora",
    val vivo: Boolean = false
)

/** El audio y quién lo hizo ("elevenlabs" o "kokoro"). */
class AudioDeVoz(val wav: ByteArray, val motor: String)

/**
 * La voz de Seri con Kokoro. Kokoro corre en Python (carpeta voz/), solo dentro de tu PC.
 * Si ya corriste voz/instalar.sh, el servidor lo enciende solo al arrancar y lo apaga al cerrar.
 * Si no está, la app usa la voz de Google del teléfono (nada se rompe).
 */
object Voz {
    private val puerto = System.getenv("VOZ_PUERTO")?.toIntOrNull() ?: 8090
    private val cliente = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build()
    private var proceso: Process? = null

    /** Enciende Kokoro si está instalado. Devuelve un mensaje para la terminal. */
    fun encender(): String {
        val carpeta = File("voz")
        val python = File(carpeta, ".venv/bin/python")
        val modelo = File(carpeta, "modelos/kokoro-v1.0.int8.onnx")
        if (!python.exists() || !modelo.exists()) {
            return "Voz de Seri: Kokoro no está instalado (cd voz && bash instalar.sh). Se usa la voz del teléfono."
        }
        if (estaEncendida()) return "Voz de Seri: Kokoro ya estaba encendido."
        return runCatching {
            proceso = ProcessBuilder(python.absolutePath, "kokoro_servidor.py")
                .directory(carpeta)
                .inheritIO()
                .start()
            Runtime.getRuntime().addShutdownHook(Thread { proceso?.destroy() })
            "Voz de Seri: encendiendo Kokoro..."
        }.getOrElse { "Voz de Seri: no se pudo encender Kokoro (${it.message}). Se usa la voz del teléfono." }
    }

    fun estaEncendida(): Boolean = runCatching {
        val r = HttpRequest.newBuilder(URI("http://127.0.0.1:$puerto/")).timeout(Duration.ofSeconds(2)).GET().build()
        cliente.send(r, HttpResponse.BodyHandlers.discarding()).statusCode() == 200
    }.getOrDefault(false)

    /**
     * Elige el motor: ElevenLabs si la app pidió una voz "el:" y se puede (no en vivo, con clave y cuota);
     * si no, Kokoro con la voz de respaldo. null = ninguno pudo (la app usa la voz del teléfono).
     */
    fun responder(pedido: PedidoDeVoz, elevenLabs: VozElevenLabs): AudioDeVoz? {
        val texto = pedido.texto.take(1000)
        if (pedido.voz.startsWith("el:")) {
            if (!pedido.vivo) {
                elevenLabs.hablar(pedido.voz.removePrefix("el:"), texto, pedido.velocidad)
                    ?.let { return AudioDeVoz(it, "elevenlabs") }
            }
            val respaldo = pedido.respaldo.takeUnless { it.startsWith("el:") || it.isBlank() } ?: "ef_dora"
            return hablar(pedido.copy(texto = texto, voz = respaldo))?.let { AudioDeVoz(it, "kokoro") }
        }
        return hablar(pedido.copy(texto = texto))?.let { AudioDeVoz(it, "kokoro") }
    }

    /** Devuelve el audio WAV de Kokoro, o null si Kokoro no está encendido. */
    fun hablar(pedido: PedidoDeVoz): ByteArray? = runCatching {
        val cuerpo = buildString {
            append("{\"texto\":")
            append(kotlinx.serialization.json.JsonPrimitive(pedido.texto.take(1000)).toString())
            append(",\"voz\":")
            append(kotlinx.serialization.json.JsonPrimitive(pedido.voz).toString())
            append(",\"velocidad\":")
            append(pedido.velocidad.coerceIn(0.5, 1.5))
            append("}")
        }
        val r = HttpRequest.newBuilder(URI("http://127.0.0.1:$puerto/hablar"))
            .timeout(Duration.ofSeconds(30))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(cuerpo))
            .build()
        val resp = cliente.send(r, HttpResponse.BodyHandlers.ofByteArray())
        if (resp.statusCode() == 200) resp.body() else null
    }.getOrNull()
}
