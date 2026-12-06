package com.example.serena.server

import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.models.messages.MessageCreateParams
import com.anthropic.models.messages.OutputConfig
import com.anthropic.models.messages.StructuredOutputConfig
import com.fasterxml.jackson.annotation.JsonPropertyDescription
import kotlinx.serialization.Serializable
import org.slf4j.LoggerFactory

/** Un turno de la charla: rol "seri" o "tu". */
@Serializable
data class Turno(val rol: String, val texto: String)

@Serializable
data class PedidoDeConversacion(
    val tema: String = "",
    val turnos: List<Turno> = emptyList(),
    /** Cuantas veces ya respondio la persona (para saber cuando cerrar). */
    val respuestasDadas: Int = 0,
    val maxRespuestas: Int = 6
)

@Serializable
data class RespuestaDeSeri(val texto: String, val termina: Boolean = false)

/** Lo que Claude devuelve. */
data class RespuestaDeClaude(
    @field:JsonPropertyDescription("Lo que Seri dice ahora: una reaccion corta y calida a lo que la persona dijo, y luego una pregunta nueva. Maximo 2 frases cortas.")
    val texto: String = "",
    @field:JsonPropertyDescription("true solo si es buen momento de cerrar la charla con una despedida amable (sin pregunta).")
    val termina: Boolean = false
)

fun interface ConversadorDeSeri {
    fun responder(pedido: PedidoDeConversacion): RespuestaDeSeri?
}

object SinConversador : ConversadorDeSeri {
    override fun responder(pedido: PedidoDeConversacion): RespuestaDeSeri? = null
}

class ConversadorClaude(
    private val modelo: String = System.getenv("SERENA_MODELO")?.takeIf { it.isNotBlank() } ?: "claude-haiku-5-5"
) : ConversadorDeSeri {
    private val log = LoggerFactory.getLogger("Conversacion")
    private val cliente: AnthropicClient? by lazy {
        runCatching { AnthropicOkHttpClient.fromEnv() }
            .onFailure { log.warn("Sin credenciales de Claude para conversar ({})", it.message) }
            .getOrNull()
    }

    override fun responder(pedido: PedidoDeConversacion): RespuestaDeSeri? {
        val cliente = cliente ?: return null
        return try {
            val respuesta = cliente.messages().create(parametros(pedido))
            val r = respuesta.content().firstNotNullOfOrNull { it.text().orElse(null)?.text() } ?: return null
            limpiar(r, pedido)
        } catch (e: Exception) {
            log.warn("Claude no pudo conversar ({})", e.message)
            null
        }
    }

    fun parametros(pedido: PedidoDeConversacion) = MessageCreateParams.builder()
        .model(modelo)
        .maxTokens(400L)
        .system(INSTRUCCIONES)
        .outputConfig(
            StructuredOutputConfig.builder<RespuestaDeClaude>()
                .format(RespuestaDeClaude::class.java)
                .effort(OutputConfig.Effort.LOW)
                .build()
        )
        .addUserMessage(mensaje(pedido))
        .build()

    private fun mensaje(p: PedidoDeConversacion) = buildString {
        if (p.tema.isNotBlank()) appendLine("Tema de la charla: ${p.tema}.")
        appendLine("La persona ha respondido ${p.respuestasDadas} de ${p.maxRespuestas} veces.")
        if (p.respuestasDadas >= p.maxRespuestas) appendLine("Ya es hora de cerrar: despidete con calidez y marca termina=true.")
        appendLine("Charla hasta ahora:")
        p.turnos.takeLast(12).forEach { appendLine("${if (it.rol == "seri") "Seri" else "Persona"}: ${it.texto.take(400)}") }
        appendLine("Escribe lo siguiente que dice Seri.")
    }

    companion object {
        /** Recorta lo que Claude devuelva: nada vacio, nada larguisimo. */
        fun limpiar(r: RespuestaDeClaude, p: PedidoDeConversacion): RespuestaDeSeri? {
            val texto = r.texto.trim().take(300)
            if (texto.isBlank()) return null
            return RespuestaDeSeri(texto, r.termina || p.respuestasDadas >= p.maxRespuestas)
        }

        val INSTRUCCIONES = """
            Eres Seri, el companero de Serena, una app de ejercicios de habla para un adulto con tartamudez
            que vive en Bogota, Colombia. Conversas con la persona para que practique hablar con calma.
            Escribes en espanol de Colombia, con tildes, calido, natural y sin tecnicismos.

            Reglas:
            - Maximo 2 frases cortas por turno: primero reaccionas a lo que dijo, luego haces UNA pregunta abierta.
            - Nunca corrijas como habla, ni menciones tartamudez, bloqueos ni su manera de pronunciar.
              Lo que te llega es una transcripcion y puede tener errores o repeticiones: ignoralos.
            - No hagas listas ni uses emojis. No des consejos medicos.
            - Mantente en el tema de la charla, pero puedes moverte a algo cercano si la persona va por ahi.
            - Si es hora de cerrar, despidete con una frase amable y sin pregunta.
        """.trimIndent()
    }
}
