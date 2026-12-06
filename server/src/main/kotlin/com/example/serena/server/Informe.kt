package com.example.serena.server

import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.models.messages.MessageCreateParams
import com.anthropic.models.messages.OutputConfig
import com.anthropic.models.messages.StructuredOutputConfig
import com.fasterxml.jackson.annotation.JsonPropertyDescription
import kotlinx.serialization.Serializable
import org.slf4j.LoggerFactory

/** Un momento marcado del video, con sus gestos. */
@Serializable
data class MomentoMarcado(
    val minuto: String,
    val tipo: String,
    val segundos: Float,
    val gestos: List<String> = emptyList()
)

@Serializable
data class EvaluacionAnterior(
    val fecha: String,
    val bloqueosPorMinuto: Float,
    val pausaMasLarga: Float
)

/** Lo que la app midio en el video (solo numeros, nunca el video ni la cara). */
@Serializable
data class PedidoDeInforme(
    val nivel: String,
    val meta: String = "",
    val situacionesDificiles: List<String> = emptyList(),
    /** Palabras del diario con cuantas veces le bloquearon, por ejemplo "telefono (4)". */
    val palabrasDificiles: List<String> = emptyList(),
    val bloqueosPorMinuto: Float,
    val pausaMasLarga: Float,
    val palabrasPorMinuto: Int,
    val repeticiones: Int = 0,
    val alargamientos: Int = 0,
    val momentos: List<MomentoMarcado> = emptyList(),
    val anterior: EvaluacionAnterior? = null
)

/** Lo que Seri escribe sobre la evaluacion. */
@Serializable
data class TextoDelInforme(
    val resumen: String,
    val consejos: List<String> = emptyList()
)

/** Lo que Claude devuelve (se convierte en [TextoDelInforme]). */
data class RespuestaDeInforme(
    @field:JsonPropertyDescription("Resumen de 2 o 3 frases, calido y claro, de lo que Seri noto en la evaluacion.")
    val resumen: String = "",
    @field:JsonPropertyDescription("2 o 3 consejos concretos y cortos, cada uno con un ejercicio de la lista.")
    val consejos: List<String> = emptyList()
)

fun interface RedactorDeInforme {
    fun redactar(pedido: PedidoDeInforme): TextoDelInforme?
}

object SinRedactor : RedactorDeInforme {
    override fun redactar(pedido: PedidoDeInforme): TextoDelInforme? = null
}

class RedactorClaude(
    private val modelo: String = System.getenv("SERENA_MODELO")?.takeIf { it.isNotBlank() } ?: "claude-haiku-5-5"
) : RedactorDeInforme {
    private val log = LoggerFactory.getLogger("Informe")
    private val cliente: AnthropicClient? by lazy {
        runCatching { AnthropicOkHttpClient.fromEnv() }
            .onFailure { log.warn("Sin credenciales de Claude para el informe ({})", it.message) }
            .getOrNull()
    }

    override fun redactar(pedido: PedidoDeInforme): TextoDelInforme? {
        val cliente = cliente ?: return null
        return try {
            val respuesta = cliente.messages().create(parametros(pedido))
            val r = respuesta.content().firstNotNullOfOrNull { it.text().orElse(null)?.text() } ?: return null
            limpiar(r)
        } catch (e: Exception) {
            log.warn("Claude no pudo escribir el informe ({})", e.message)
            null
        }
    }

    fun parametros(pedido: PedidoDeInforme) = MessageCreateParams.builder()
        .model(modelo)
        .maxTokens(1500L)
        .system(INSTRUCCIONES)
        .outputConfig(
            StructuredOutputConfig.builder<RespuestaDeInforme>()
                .format(RespuestaDeInforme::class.java)
                .effort(OutputConfig.Effort.LOW)
                .build()
        )
        .addUserMessage(mensaje(pedido))
        .build()

    private fun mensaje(p: PedidoDeInforme) = buildString {
        appendLine("Nivel estimado: ${p.nivel}.")
        if (p.meta.isNotBlank()) appendLine("Su meta: ${p.meta}.")
        if (p.situacionesDificiles.isNotEmpty()) appendLine("Situaciones que mas le cuestan: ${p.situacionesDificiles.joinToString(", ")}.")
        if (p.palabrasDificiles.isNotEmpty()) appendLine("Palabras de su diario que mas le cuestan: ${p.palabrasDificiles.joinToString(", ")}.")
        appendLine("Medido en el video: ${"%.0f".format(p.bloqueosPorMinuto)} posibles bloqueos por minuto, pausa mas larga ${"%.1f".format(p.pausaMasLarga)} s, ${p.palabrasPorMinuto} palabras por minuto, ${p.repeticiones} tramos de sonidos repetidos, ${p.alargamientos} alargamientos.")
        if (p.anterior != null) {
            appendLine("Evaluacion anterior (${p.anterior.fecha}): ${"%.0f".format(p.anterior.bloqueosPorMinuto)} bloqueos por minuto, pausa mas larga ${"%.1f".format(p.anterior.pausaMasLarga)} s.")
        }
        if (p.momentos.isNotEmpty()) {
            appendLine("Momentos marcados:")
            p.momentos.forEach { appendLine("- ${it.minuto} ${it.tipo} (${"%.1f".format(it.segundos)} s); gestos vistos: ${it.gestos.ifEmpty { listOf("ninguno claro") }.joinToString(", ")}") }
        }
    }

    companion object {
        /** Recorta lo que Claude devuelva: maximo 3 consejos, nada vacio. */
        fun limpiar(r: RespuestaDeInforme): TextoDelInforme? {
            val resumen = r.resumen.trim()
            if (resumen.isBlank()) return null
            return TextoDelInforme(resumen, r.consejos.map { it.trim() }.filter { it.isNotBlank() }.take(3))
        }

        val INSTRUCCIONES = """
            Eres Seri, el companero de Serena, una app de ejercicios de habla para un adulto con tartamudez
            que vive en Bogota, Colombia. Escribes en espanol de Colombia, con tildes, calido y directo, sin tecnicismos.

            Te llegan medidas de un video: pausas largas, ritmo y gestos que se vieron en momentos marcados.
            Reglas importantes:
            - Usa SOLO los datos que te dan. No inventes momentos, gestos ni numeros.
            - Nunca des un diagnostico ni digas que tiene tartamudez leve, moderada o severa como diagnostico;
              el nivel es una estimacion para armar su plan.
            - Una pausa larga puede ser un bloqueo o solo pensar: di "posible bloqueo".
            - Si hay una evaluacion anterior, di con honestidad si mejoro, esta igual o subio, sin exagerar.
            - Si hay palabras del diario, puedes sugerir practicar una o dos en los consejos; no inventes cuantas veces se bloqueo.
            - Empieza por algo que va bien si los datos lo permiten.
            - Resumen: 2 o 3 frases. Consejos: 2 o 3, cada uno corto y con un ejercicio de esta lista:
              Respirar, Alargar, Inicio suave, Contacto suave, Leer, Conversar, Soltar bloqueo, Pensar distinto.
        """.trimIndent()
    }
}
