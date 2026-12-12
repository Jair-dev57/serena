package com.example.serena.server

import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.models.messages.MessageCreateParams
import com.anthropic.models.messages.OutputConfig
import com.anthropic.models.messages.StructuredOutputConfig
import com.fasterxml.jackson.annotation.JsonPropertyDescription
import kotlinx.serialization.Serializable
import org.slf4j.LoggerFactory

/** La app pide una misión de la vida real. nivel: 0 muy fácil (familia), 1 fácil (tienda), 2 media (llamada), 3 difícil (desconocido o grupo). */
@Serializable
data class PedidoDeMision(
    val nivel: Int = 0,
    val meta: String = "",
    val palabras: List<String> = emptyList(),
    /** Misiones de los últimos días, para no repetir. */
    val recientes: List<String> = emptyList()
)

/** La misión: texto corto y las palabras difíciles que usa (la app las subraya). */
@Serializable
data class MisionNueva(val texto: String, val palabras: List<String> = emptyList())

/** Después de la misión: lo que la persona le contó a Seri en voz alta (transcrito). */
@Serializable
data class PedidoDePregunta(val mision: String = "", val relato: String = "")

@Serializable
data class PreguntaDeSeri(val texto: String)

data class MisionDeClaude(
    @field:JsonPropertyDescription("La misión, una sola acción en una frase de máximo 10 palabras, en tú, que empieza con un verbo. Ejemplo: Pide un café y un pan en la tienda.")
    val texto: String = "",
    @field:JsonPropertyDescription("Las palabras de la misión que la persona tiene que decir en voz alta y que empiezan con sus sonidos difíciles (máximo 3, tal como aparecen en el texto).")
    val palabras: List<String> = emptyList()
)

data class PreguntaDeClaude(
    @field:JsonPropertyDescription("Una sola pregunta corta y curiosa (máximo 12 palabras) sobre lo que contó.")
    val texto: String = ""
)

interface EscritorDeMisiones {
    fun mision(p: PedidoDeMision): MisionNueva?
    fun pregunta(p: PedidoDePregunta): PreguntaDeSeri?
}

object SinMisiones : EscritorDeMisiones {
    override fun mision(p: PedidoDeMision): MisionNueva? = null
    override fun pregunta(p: PedidoDePregunta): PreguntaDeSeri? = null
}

class MisionesClaude(
    private val modelo: String = System.getenv("SERENA_MODELO")?.takeIf { it.isNotBlank() } ?: "claude-haiku-5-5"
) : EscritorDeMisiones {
    private val log = LoggerFactory.getLogger("Mision")
    private val cliente: AnthropicClient? by lazy {
        runCatching { AnthropicOkHttpClient.fromEnv() }
            .onFailure { log.warn("Sin credenciales de Claude para misiones ({})", it.message) }
            .getOrNull()
    }

    override fun mision(p: PedidoDeMision): MisionNueva? {
        val cliente = cliente ?: return null
        return try {
            val params = MessageCreateParams.builder()
                .model(modelo).maxTokens(300L).system(INSTRUCCIONES_MISION)
                .outputConfig(StructuredOutputConfig.builder<MisionDeClaude>().format(MisionDeClaude::class.java).effort(OutputConfig.Effort.LOW).build())
                .addUserMessage(mensajeMision(p))
                .build()
            val r = cliente.messages().create(params).content().firstNotNullOfOrNull { it.text().orElse(null)?.text() } ?: return null
            limpiarMision(r)
        } catch (e: Exception) {
            log.warn("Claude no pudo escribir la misión ({})", e.message)
            null
        }
    }

    override fun pregunta(p: PedidoDePregunta): PreguntaDeSeri? {
        val cliente = cliente ?: return null
        return try {
            val params = MessageCreateParams.builder()
                .model(modelo).maxTokens(200L).system(INSTRUCCIONES_PREGUNTA)
                .outputConfig(StructuredOutputConfig.builder<PreguntaDeClaude>().format(PreguntaDeClaude::class.java).effort(OutputConfig.Effort.LOW).build())
                .addUserMessage("Misión: ${p.mision.take(200)}\nLo que contó: ${p.relato.take(800)}")
                .build()
            val r = cliente.messages().create(params).content().firstNotNullOfOrNull { it.text().orElse(null)?.text() } ?: return null
            r.texto.trim().take(160).takeIf { it.isNotBlank() }?.let { PreguntaDeSeri(it) }
        } catch (e: Exception) {
            log.warn("Claude no pudo preguntar ({})", e.message)
            null
        }
    }

    companion object {
        val NIVELES = listOf(
            "MUY FÁCIL: con la familia o alguien de mucha confianza (en persona o por teléfono). Contar algo del día, preguntarle cómo le fue, pedirle algo en casa. Nada con desconocidos.",
            "FÁCIL: en una tienda, panadería o cafetería, frente a frente. Pedir algo, preguntar un precio o por un producto.",
            "MEDIA: una llamada por teléfono corta a un negocio o servicio real. Preguntar un horario, un precio, si tienen algo, o pedir una cita.",
            "DIFÍCIL: hablar con un desconocido en la calle o hablar en un grupo. Preguntar una dirección, la hora, opinar o contar algo en grupo."
        )

        fun mensajeMision(p: PedidoDeMision) = buildString {
            appendLine("Nivel ${NIVELES[p.nivel.coerceIn(0, NIVELES.lastIndex)]}")
            if (p.meta.isNotBlank()) appendLine("Meta de la persona: ${p.meta.take(80)}.")
            if (p.palabras.isNotEmpty()) appendLine("Sus palabras difíciles: ${p.palabras.take(8).joinToString(", ") { it.take(30) }}. Usa una o dos de estas, u otras que empiecen con los mismos sonidos.")
            else appendLine("Sus sonidos difíciles: K, P y T al inicio de palabra.")
            if (p.recientes.isNotEmpty()) appendLine("No repitas estas misiones recientes: ${p.recientes.take(7).joinToString(" | ") { it.take(100) }}")
            appendLine("Escribe la misión de hoy.")
        }

        /** Nada vacío ni larguísimo; las palabras tienen que estar en el texto. */
        fun limpiarMision(r: MisionDeClaude): MisionNueva? {
            val texto = r.texto.trim().replace(Regex("\\s+"), " ").take(140)
            if (texto.isBlank()) return null
            val palabras = r.palabras.map { it.trim() }.filter { it.isNotBlank() && texto.contains(it, ignoreCase = true) }.distinct().take(3)
            return MisionNueva(texto, palabras)
        }

        val INSTRUCCIONES_MISION = """
            Escribes la misión de la vida real del día para Serena, una app de habla para un adulto con tartamudez en Bogotá, Colombia.
            La misión es algo concreto que la persona hace hoy fuera de la app, hablando con otra persona, en el nivel que se indica.
            Reglas: una sola acción en una frase muy corta (máximo 10 palabras), sin adornos como "con calma" o "mucho", en tú, con un verbo al inicio, español de Colombia con tildes. Realista, segura, gratis o barata,
            que se pueda hacer hoy en Bogotá en menos de 5 minutos. Debe obligar a decir en voz alta una o dos palabras difíciles de la persona.
            Sin consejos, sin explicar, sin emojis, sin comillas. Nunca menciones la tartamudez.
        """.trimIndent()

        val INSTRUCCIONES_PREGUNTA = """
            Eres Seri, el compañero amable de una app de habla. La persona acaba de hacer una misión de la vida real y te la contó en voz alta.
            Lo que contó es una transcripción y puede tener errores: ignóralos. Hazle UNA pregunta corta, curiosa y cálida sobre un detalle de lo que contó
            (qué le respondieron, cómo reaccionó la otra persona, qué sintió), para que vuelva a hablar. Español de Colombia, con tildes.
            Nunca corrijas cómo habla ni menciones la tartamudez. Sin emojis ni comillas. Si no contó nada claro, pregunta qué le dijo la otra persona.
        """.trimIndent()
    }
}
