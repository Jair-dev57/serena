package com.example.serena.server

import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.models.messages.MessageCreateParams
import com.anthropic.models.messages.OutputConfig
import com.anthropic.models.messages.StructuredOutputConfig
import com.fasterxml.jackson.annotation.JsonPropertyDescription
import org.slf4j.LoggerFactory

/** Lo que Claude escribe para la sesion de un dia. */
data class ContenidoDelDia(
    @field:JsonPropertyDescription("Entre 4 y 5 frases en espanol para practicar habla prolongada, segun el nivel pedido.")
    val frasesHablaProlongada: List<String> = emptyList(),
    @field:JsonPropertyDescription("El titulo exacto de una situacion de la lista dada.")
    val situacion: String = "",
    @field:JsonPropertyDescription("3 frases que la persona dice en esa situacion, en orden, en primera persona.")
    val frasesSituacion: List<String> = emptyList(),
    @field:JsonPropertyDescription("4 frases seguidas que forman un texto corto para leer en voz alta, sobre el tema de la semana.")
    val lectura: List<String> = emptyList(),
    @field:JsonPropertyDescription("3 preguntas abiertas y personales sobre el tema de la semana, para responder hablando 1 minuto.")
    val preguntas: List<String> = emptyList(),
    @field:JsonPropertyDescription("5 frases cortas sobre el tema de la semana que empiecen con vocal o con m, l, s, n, para practicar inicio suave.")
    val iniciosSuaves: List<String> = emptyList(),
    @field:JsonPropertyDescription("Lo que Seri le dice hoy a la persona al abrir la app: una sola frase corta (maximo 12 palabras), calida y natural, en espanol de Colombia, sobre el tema de la semana o invitando a practicar. Sin emojis ni comillas.")
    val fraseSeri: String = "",
    @field:JsonPropertyDescription("Segundos para inhalar en la respiracion de hoy (2 a 6).")
    val respiraInhalar: Int = 0,
    @field:JsonPropertyDescription("Segundos sosteniendo el aire (0 a 4).")
    val respiraSostener: Int = 0,
    @field:JsonPropertyDescription("Segundos para exhalar (3 a 10). Nunca menos que inhalar.")
    val respiraExhalar: Int = 0,
    @field:JsonPropertyDescription("Cuantas respiraciones seguidas (4 a 8).")
    val respiraCiclos: Int = 0
) {
    /** "inhala-sosten-exhala-ciclos" si los numeros son razonables; si no, null (se usa el de las reglas). */
    fun patronDeRespiracion(): String? {
        val ok = respiraInhalar in 2..6 && respiraSostener in 0..4 && respiraExhalar in 3..10 &&
            respiraExhalar >= respiraInhalar && respiraCiclos in 4..8
        return if (ok) "$respiraInhalar-$respiraSostener-$respiraExhalar-$respiraCiclos" else null
    }
}

/** Lo que se le pide a quien escriba el contenido (Claude o nadie). */
data class PedidoDeContenido(
    val nivelHablaProlongada: Int,
    val nivelSituaciones: Int,
    val situacionesPosibles: List<String>,
    val situacionesRecientes: List<String>,
    val ultimoDiaDificil: Boolean,
    val temaSemana: String = "",
    /** Palabras que mas le cuestan (de su diario). */
    val palabrasDificiles: List<String> = emptyList()
)

/** Quien escribe el contenido del dia. Devuelve null si no pudo (se usa el de respaldo). */
fun interface EscritorDeContenido {
    fun escribir(pedido: PedidoDeContenido): ContenidoDelDia?
}

/**
 * Pide el contenido a Claude.
 *
 * Credenciales: en el computador donde corre el servidor, `ant auth login`
 * (o la variable ANTHROPIC_API_KEY). Si no hay, devuelve null y la sesion usa el respaldo.
 * Modelo: variable SERENA_MODELO (por defecto claude-haiku-5-5, el mas barato).
 */
class EscritorClaude(
    private val modelo: String = System.getenv("SERENA_MODELO")?.takeIf { it.isNotBlank() } ?: "claude-haiku-5-5"
) : EscritorDeContenido {
    private val log = LoggerFactory.getLogger("Claude")
    private val cliente: AnthropicClient? by lazy {
        runCatching { AnthropicOkHttpClient.fromEnv() }
            .onFailure { log.warn("Sin credenciales de Claude: se usara el contenido de respaldo ({})", it.message) }
            .getOrNull()
    }

    override fun escribir(pedido: PedidoDeContenido): ContenidoDelDia? {
        val cliente = cliente ?: return null
        return try {
            val params = parametros(pedido)
            val respuesta = cliente.messages().create(params)
            val contenido = respuesta.content().firstNotNullOfOrNull { it.text().orElse(null)?.text() }
            log.info("Claude escribio la sesion ({}): {}", modelo, contenido)
            contenido
        } catch (e: Exception) {
            log.warn("Claude no respondio: se usara el contenido de respaldo ({})", e.message)
            null
        }
    }

    /** La peticion a Claude (se separa para poder probarla sin conexion). */
    fun parametros(pedido: PedidoDeContenido) = MessageCreateParams.builder()
        .model(modelo)
        .maxTokens(4000L)
        .system(INSTRUCCIONES)
        .outputConfig(ContenidoDelDia::class.java)
        // Esfuerzo bajo: frases cortas no necesitan pensar mucho, y cuesta menos
        .outputConfig(
            StructuredOutputConfig.builder<ContenidoDelDia>()
                .format(ContenidoDelDia::class.java)
                .effort(OutputConfig.Effort.LOW)
                .build()
        )
        .addUserMessage(mensaje(pedido))
        .build()

    private fun mensaje(p: PedidoDeContenido) = buildString {
        if (p.temaSemana.isNotBlank()) {
            appendLine("Tema de esta semana: ${p.temaSemana}. Todo el contenido gira alrededor de este tema.")
        }
        if (p.palabrasDificiles.isNotEmpty()) {
            appendLine("Palabras que mas le cuestan decir: ${p.palabrasDificiles.joinToString(", ")}. Incluye varias de ellas, tal cual, dentro de las frases de habla prolongada, de la lectura y de los inicios suaves, de forma natural, aunque empiecen con otro sonido que el del nivel.")
        }
        appendLine("Nivel de habla prolongada: ${p.nivelHablaProlongada} de 10.")
        appendLine("Nivel de situaciones: ${p.nivelSituaciones} de 10.")
        appendLine("Situaciones posibles, de menor a mayor miedo:")
        p.situacionesPosibles.forEach { appendLine("- $it") }
        if (p.situacionesRecientes.isNotEmpty()) {
            appendLine("Ya ensayo hace poco (elige otra si puedes): ${p.situacionesRecientes.joinToString(", ")}.")
        }
        appendLine("Para la respiracion de hoy elige tu: inhalar, sostener, exhalar y ciclos (ejemplo 4, 2, 6, 5).")
        if (p.ultimoDiaDificil) {
            appendLine("Su ultima sesion fue dificil (mucha tartamudez o ansiedad): hoy elige una situacion facil y frases tranquilas.")
        }
    }

    companion object {
        val INSTRUCCIONES = """
            Escribes el contenido diario de Serena, una app de ejercicios de habla para un adulto
            con tartamudez que vive en Bogota, Colombia. Escribe en espanol de Colombia, con frases
            de la vida diaria (trabajo, familia, compras, transporte, comida). Usa tildes normales.

            Respiracion: elige segundos de inhalar (2 a 6), sostener (0 a 4), exhalar (3 a 10, siempre
            igual o mayor que inhalar) y ciclos (4 a 8). Varia de un dia a otro. Si su ultima sesion fue
            dificil, una exhalacion bien larga y calmada. Nada de aguantar el aire mucho tiempo.

            Habla prolongada (nivel 1 a 10). La persona lee cada frase despacio, alargando las
            silabas con un metronomo:
            - Nivel 1-2: 3 a 5 palabras, que empiecen con vocal o con m, l, s, n.
            - Nivel 3-4: 6 a 8 palabras, sonidos suaves.
            - Nivel 5-6: 8 a 12 palabras, algunas palabras empiezan con p, t, k, b, d, g.
            - Nivel 7-8: 12 a 16 palabras, varias empiezan con p, t, k, b, d, g.
            - Nivel 9-10: dos oraciones seguidas, palabras largas y sonidos dificiles al inicio.

            Situaciones (nivel 1 a 10): elige una situacion de la lista. En niveles bajos elige de
            las primeras; en niveles altos, de las ultimas. Escribe 3 frases que la persona dice en
            esa situacion, en orden, cortas en niveles bajos y mas largas en niveles altos.

            Tema de la semana: todas las frases, la lectura, las preguntas y los inicios suaves
            hablan de ese tema, con ideas distintas cada dia para que no se repita. Si alguna
            situacion de la lista encaja con el tema, prefierela (respetando el nivel).

            Frase de Seri: Seri es el companero amable de la app. Su frase del dia se lee en pantalla
            y una voz la puede decir en voz alta: que suene como un amigo, no como un anuncio ni un
            asistente. Ejemplos del tono: "Hoy practicamos pedir en un restaurante, ¿vamos?",
            "Unos minutos de calma y arrancamos." Nada de frases de autoayuda exageradas.

            No incluyas consejos medicos ni nombres de personas reales.
        """.trimIndent()
    }
}

/** Para las pruebas o si no se quiere usar Claude: nunca escribe nada. */
object SinClaude : EscritorDeContenido {
    override fun escribir(pedido: PedidoDeContenido): ContenidoDelDia? = null
}
