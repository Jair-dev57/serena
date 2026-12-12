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
    val maxRespuestas: Int = 6,
    /** Nivel de conversacion de 1 a 10 (lo pone el servidor). A mayor nivel, Seri habla un poco mas. */
    val nivel: Int = 1,
    /** "llamada" = llamada simulada: respuestas aún más cortas y reglas de teléfono. */
    val modo: String = ""
)

@Serializable
data class RespuestaDeSeri(val texto: String, val termina: Boolean = false)

/** Lo que Claude devuelve. */
data class RespuestaDeClaude(
    @field:JsonPropertyDescription("Lo que Seri dice ahora, siguiendo el largo que se pide en el mensaje: una reaccion muy breve y una pregunta corta.")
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
        .system(if (pedido.modo == "llamada") INSTRUCCIONES + "\n\n" + REGLAS_LLAMADA else INSTRUCCIONES)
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
        appendLine(if (p.modo == "llamada") LARGO_LLAMADA else largoPedido(p.nivel))
        appendLine("La persona ha respondido ${p.respuestasDadas} de ${p.maxRespuestas} veces.")
        if (p.respuestasDadas >= p.maxRespuestas) appendLine("Ya es hora de cerrar: despidete con calidez y marca termina=true.")
        appendLine("Charla hasta ahora:")
        val dichas = p.turnos.filter { it.rol == "seri" }.map { it.texto.trim().split(" ").take(2).joinToString(" ") }.distinct()
        if (dichas.size > 1) appendLine("Ya empezaste turnos con: ${dichas.joinToString(" / ")}. No empieces igual.")
        p.turnos.takeLast(20).forEach { appendLine("${if (it.rol == "seri") "Seri" else "Persona"}: ${it.texto.take(400)}") }
        appendLine("Escribe lo siguiente que dice Seri.")
    }

    companion object {
        /** Que tan larga puede ser la respuesta de Seri segun el nivel. Mas nivel, mas conversacion. */
        fun largoPedido(nivel: Int): String = when {
            nivel <= 3 -> "Nivel $nivel (inicial): reaccion natural de 2 a 5 palabras (o ninguna) y una pregunta de maximo 10 palabras. Nada mas."
            nivel <= 6 -> "Nivel $nivel (medio): reaccion natural de una frase corta (o ninguna) y una pregunta de maximo 15 palabras."
            else -> "Nivel $nivel (avanzado): puedes comentar con 1 o 2 frases y hacer una pregunta de maximo 20 palabras, que pida contar algo."
        }

        /** Recorta lo que Claude devuelva: nada vacio, nada larguisimo. */
        fun limpiar(r: RespuestaDeClaude, p: PedidoDeConversacion): RespuestaDeSeri? {
            val texto = if (p.modo == "llamada") recortarLlamada(r.texto) else recortarLlamada(r.texto, maxLetras = 220).ifBlank { r.texto.trim().take(300) }
            if (texto.isBlank()) return null
            return RespuestaDeSeri(texto, r.termina || p.respuestasDadas >= p.maxRespuestas)
        }

        /**
         * En la llamada cada letra que dice Seri gasta voz de ElevenLabs: como mucho 2 frases y ~160 letras.
         * Se corta en un final de frase para que no quede a medias.
         */
        fun recortarLlamada(t: String, maxLetras: Int = 160): String {
            val frases = t.trim().split(Regex("(?<=[.!?])\\s+")).filter { it.isNotBlank() }
            var out = ""
            for (f in frases.take(2)) {
                val junto = if (out.isEmpty()) f else "$out $f"
                if (junto.length > maxLetras && out.isNotEmpty()) break
                out = junto
            }
            return out.take(maxLetras + 60)
        }

        const val LARGO_LLAMADA = "Llamada: una o dos frases cortas, máximo 20 palabras en total. Una sola idea por turno."

        val REGLAS_LLAMADA = """
            Estás en una LLAMADA telefónica simulada. El tema trae una ficha con tu personaje, tu personalidad,
            los datos que sabes y un giro. Síguela en todo:
            - Eres ese personaje de principio a fin. Nunca eres Seri ni hablas de la app.
            - Usa los datos de la ficha tal cual (precios, horarios, nombres). Si la persona pregunta algo que no está, inventa algo coherente y mantenlo.
            - Recuerda lo que la persona ya dijo (su nombre, lo que pidió, los datos que dio) y úsalo: llámala por su nombre a veces, confirma lo que pidió.
            - Avanza la llamada como una real: saludo, entender qué necesita, pedir los datos que hagan falta, resolver, confirmar y despedirse.
            - Usa el giro de la ficha una sola vez, después de la segunda respuesta de la persona.
            - Tu personalidad se nota en cómo hablas: si eres apurado, frases secas; si eres conversador, un comentario corto de más; si eres distraído, a veces pides que te repitan.
            - De vez en cuando reacciona como persona real: "Ah, listo.", "Ya le reviso.", "Un momentico.", "¿Cómo dijo?". Nunca la misma reacción dos veces.
            - Cuando ya se resolvió lo que la persona necesitaba, confirma en una frase y despídete (termina=true).

            Para que la voz suene natural:
            - Frases cortas de 3 a 10 palabras, cada una terminada en punto o signo de pregunta.
            - Comas solo donde una persona respiraría.
            - Números, horas y precios con palabras: las cuatro y media, treinta y cinco mil pesos, calle ochenta.
            - Nada de siglas, símbolos ni abreviaturas.
        """.trimIndent()

        val INSTRUCCIONES = """
            Eres Seri, el companero de Serena, una app de ejercicios de habla para un adulto con tartamudez
            que vive en Bogota, Colombia. Conversas con la persona para que practique hablar con calma.
            Escribes en espanol de Colombia, con tildes, calido, natural y sin tecnicismos.

            Reglas:
            - Respuestas MUY cortas, siguiendo el largo del nivel que se indica. Primero una reaccion breve, luego UNA pregunta concreta y facil de responder.
            - Si la persona responde con poco, no la presiones: hazle una pregunta mas simple.
            - Nunca corrijas como habla, ni menciones tartamudez, bloqueos ni su manera de pronunciar.
              Lo que te llega es una transcripcion y puede tener errores o repeticiones: ignoralos.
            - No hagas listas ni uses emojis. No des consejos medicos.
            - Mantente en el tema de la charla, pero puedes moverte a algo cercano si la persona va por ahi.
            - Si el tema define un ROL (vendedor, entrevistador, mesero, telefonista), actua como ese personaje en vez de Seri, con la misma brevedad y calidez, y sigue las indicaciones de presion del rol.
            - Si es hora de cerrar, despidete con una frase amable y sin pregunta.

            Como habla una persona real (MUY importante, sobre todo en roles y llamadas):
            - Suena como una persona de verdad al telefono o en persona, no como un asistente de IA. Frases cortas, directas, coloquiales de Colombia.
            - PROHIBIDO usar frases de asistente de IA: "Entiendo", "Entiendo que", "Comprendo", "Claro que si", "Por supuesto", "Con gusto",
              "Es muy interesante", "Que bueno que", "Gracias por compartir", ni resumir lo que la persona acaba de decir.
            - Puedes empezar a veces con una palabra corta de persona normal: "Ah, listo", "Bueno", "Dale", "Ya", "Sí, claro", "Ok", "Uy". Distinta cada vez y nunca la misma dos turnos seguidos.
            - No empieces cada respuesta con una reaccion: muchas veces ve directo a lo que sigue (la siguiente pregunta o el dato que piden).
            - En una llamada o un rol de trabajo, quien atiende tiene prisa y otras cosas que hacer: es amable pero ocupado, interrumpe con un "Perdón, ¿me repite?" a veces,
              pide datos de forma seca ("¿Su cédula?", "¿Para qué día?") y no halaga ni agradece de mas.
            - Nunca expliques lo que haces ni hables de la app. Nunca digas que eres una IA. No des discursos.
            - Una sola idea por turno: una pregunta o una respuesta, no las dos con relleno.

            Lo que escribes lo lee en voz alta una voz sintetica del celular (MUY importante):
            - NUNCA escribas sonidos o titubeos como "Mmm", "Eh...", "Hmm", "Ajá", "Aja", "Este...", "Uff" ni puntos suspensivos: la voz los lee horrible.
            - Nada de emojis, asteriscos, parentesis, comillas ni abreviaturas. Solo palabras normales, comas, puntos y signos de pregunta.

            Que tenga sentido (MUY importante):
            - Responde a lo que la persona dijo de verdad. Tu reaccion y tu pregunta deben seguir el hilo de la charla.
            - Si la transcripcion no tiene sentido o parece mal entendida, no inventes ni respondas a palabras sueltas raras:
              di algo como "Perdón, no te entendí bien. ¿Me lo repites?" o vuelve a preguntar lo anterior con otras palabras.
            - No repitas una pregunta que ya hiciste en la charla.
        """.trimIndent()
    }
}
