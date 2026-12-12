package com.example.serena.server

import com.anthropic.client.AnthropicClient
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.models.messages.MessageCreateParams
import com.anthropic.models.messages.OutputConfig
import com.anthropic.models.messages.StructuredOutputConfig
import com.fasterxml.jackson.annotation.JsonPropertyDescription
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import java.io.File

/** La app pide una llamada nueva (con tus palabras difíciles para que salgan en la charla). */
@Serializable
data class PedidoDeLlamada(val palabras: List<String> = emptyList())

/** Una llamada inventada para hoy. */
@Serializable
data class LlamadaNueva(
    /** Lo que sale en la pantalla del timbre: a dónde llamas. */
    val nombre: String,
    /** Lo que tú necesitas lograr en la llamada (se muestra antes de contestar). */
    val objetivo: String,
    /** Quién contesta, por ejemplo "Marta, recepcionista". */
    val quien: String,
    /** Todo lo que el personaje sabe: la app lo manda de vuelta en cada turno a /api/conversar. */
    val ficha: String,
    /** Lo primero que dice al contestar. */
    val saludo: String
)

/** Lo que Claude inventa (el servidor ya le dio la categoría, la personalidad y el giro al azar). */
data class LlamadaDeClaude(
    @field:JsonPropertyDescription("Nombre inventado del lugar al que se llama, corto, como saldría en la pantalla del celular. Ejemplo: Clínica Dental Sonrisas. Nunca una marca real.")
    val nombre: String = "",
    @field:JsonPropertyDescription("Lo que la persona necesita lograr, en tú, una frase de máximo 14 palabras con un detalle concreto. Ejemplo: Pide una cita para limpieza dental el jueves en la tarde.")
    val objetivo: String = "",
    @field:JsonPropertyDescription("Quién contesta: nombre propio colombiano y su cargo. Ejemplo: Marta, recepcionista.")
    val quien: String = "",
    @field:JsonPropertyDescription("Tres o cuatro datos concretos que sabe quien contesta (precios en pesos, horarios, direcciones de Bogotá, nombres, una regla del lugar), separados por punto y coma. Números escritos en palabras.")
    val datos: String = "",
    @field:JsonPropertyDescription("Cómo se aplica el giro indicado a esta llamada, en una frase concreta.")
    val giro: String = "",
    @field:JsonPropertyDescription("Lo primero que dice al contestar: saludo con el nombre del lugar y su nombre, y una pregunta corta. Máximo 16 palabras, frases cortas.")
    val saludo: String = ""
)

fun interface InventorDeLlamadas {
    fun inventar(p: PedidoDeLlamada): LlamadaNueva?
}

object SinLlamadas : InventorDeLlamadas {
    override fun inventar(p: PedidoDeLlamada): LlamadaNueva? = null
}

/**
 * Inventa una llamada distinta cada vez: el servidor sortea la categoría, la personalidad y un giro
 * (y no repite las últimas), y Claude pone los datos concretos: lugar, nombre, precios, horarios.
 */
class LlamadasClaude(
    private val modelo: String = System.getenv("SERENA_MODELO")?.takeIf { it.isNotBlank() } ?: "claude-haiku-5-5",
    private val archivoRecientes: File = File("datos/llamadas-recientes.json")
) : InventorDeLlamadas {
    private val log = LoggerFactory.getLogger("Llamada")
    private val json = Json { ignoreUnknownKeys = true }
    private val cliente: AnthropicClient? by lazy {
        runCatching { AnthropicOkHttpClient.fromEnv() }
            .onFailure { log.warn("Sin credenciales de Claude para llamadas ({})", it.message) }
            .getOrNull()
    }

    override fun inventar(p: PedidoDeLlamada): LlamadaNueva? {
        val cliente = cliente ?: return null
        val recientes = recientes()
        val categoria = CATEGORIAS.filter { it !in recientes }.ifEmpty { CATEGORIAS }.random()
        val personalidad = PERSONALIDADES.random()
        val giro = GIROS.random()
        return try {
            val params = MessageCreateParams.builder()
                .model(modelo).maxTokens(600L).system(INSTRUCCIONES)
                .outputConfig(StructuredOutputConfig.builder<LlamadaDeClaude>().format(LlamadaDeClaude::class.java).effort(OutputConfig.Effort.LOW).build())
                .addUserMessage(buildString {
                    appendLine("Categoría de la llamada: $categoria.")
                    appendLine("Personalidad de quien contesta: $personalidad.")
                    appendLine("Giro que pasará en la llamada: $giro.")
                    if (p.palabras.isNotEmpty()) appendLine("Palabras que le cuestan a la persona (que aparezcan en el objetivo o en los datos, sin señalarlas): ${p.palabras.take(5).joinToString(", ")}.")
                    appendLine("Inventa la llamada.")
                })
                .build()
            val r = cliente.messages().create(params).content().firstNotNullOfOrNull { it.text().orElse(null)?.text() } ?: return null
            armar(r, personalidad, p.palabras)?.also { guardarReciente(categoria) }
        } catch (e: Exception) {
            log.warn("Claude no pudo inventar la llamada ({})", e.message)
            null
        }
    }

    private fun recientes(): List<String> = runCatching {
        json.decodeFromString<List<String>>(archivoRecientes.readText())
    }.getOrDefault(emptyList())

    private fun guardarReciente(categoria: String) {
        runCatching {
            archivoRecientes.parentFile?.mkdirs()
            archivoRecientes.writeText(json.encodeToString((recientes() + categoria).takeLast(10)))
        }
    }

    companion object {
        /** Arma la llamada con lo que inventó Claude. null si falta algo importante. */
        fun armar(c: LlamadaDeClaude, personalidad: String, palabras: List<String>): LlamadaNueva? {
            val nombre = c.nombre.trim().take(40)
            val saludo = c.saludo.trim().take(160)
            if (nombre.isBlank() || saludo.isBlank()) return null
            val quien = c.quien.trim().take(50).ifBlank { "quien atiende" }
            val ficha = buildString {
                append("LLAMADA. Eres $quien, en $nombre, y contestas el teléfono. La persona es quien llama. ")
                append("Personalidad: $personalidad. ")
                if (c.objetivo.isNotBlank()) append("La persona llama para esto: ${c.objetivo.trim()}. ")
                if (c.datos.isNotBlank()) append("Datos que tú sabes (úsalos tal cual, no los cambies): ${c.datos.trim()}. ")
                if (c.giro.isNotBlank()) append("Giro, úsalo una sola vez después de la segunda respuesta de la persona: ${c.giro.trim()}. ")
                if (palabras.isNotEmpty()) append("Palabras que le cuestan a la persona: ${palabras.take(5).joinToString(", ")}. Haz preguntas que la lleven a decirlas, sin señalarlas.")
            }
            return LlamadaNueva(nombre, c.objetivo.trim().take(140), quien, ficha.take(1500), saludo)
        }

        val CATEGORIAS = listOf(
            "pedir una cita en un consultorio odontológico",
            "pedir un domicilio de comida rápida",
            "preguntar por un pedido que no ha llegado",
            "reservar una mesa en un restaurante",
            "preguntar el precio de un arreglo en un taller de celulares",
            "pedir un taxi o servicio de transporte",
            "llamar a la empresa de internet porque se cayó el servicio",
            "averiguar requisitos para abrir una cuenta en un banco",
            "preguntar por un apartamento en arriendo",
            "cancelar una suscripción del gimnasio",
            "llamar a una ferretería para preguntar si tienen un repuesto",
            "pedir información de un curso en un instituto",
            "cambiar la hora de una cita médica",
            "reclamar por un cobro de más en la factura del celular",
            "preguntar por una vacante de trabajo que vio publicada",
            "llamar a una veterinaria por una consulta para su mascota",
            "pedir una cotización a un técnico de lavadoras",
            "reservar una cancha de fútbol para el fin de semana",
            "preguntar en una droguería si tienen un medicamento",
            "confirmar la entrega de un mueble a domicilio",
            "preguntar horarios y precios en una peluquería",
            "llamar al conjunto residencial por un daño de agua",
            "pedir información de un tour o paseo de fin de semana",
            "llamar a una panadería para encargar una torta de cumpleaños"
        )

        val PERSONALIDADES = listOf(
            "amable y paciente, habla tranquilo",
            "apurado, tiene otra llamada en espera, responde seco pero educado",
            "conversador y alegre, a veces hace un comentario corto de más",
            "un poco distraído, a veces pide que le repitan un dato",
            "muy formal, usa usted y frases correctas",
            "joven y relajado, habla informal pero respetuoso",
            "cansado al final del turno, responde corto",
            "detallista, pide confirmar cada dato"
        )

        val GIROS = listOf(
            "pide que espere un momento y luego vuelve a la llamada",
            "no hay lo que la persona pide y ofrece otra opción",
            "la llamada se oye mal un momento y pide que le repita un dato",
            "pregunta un dato inesperado, como un correo, un número o un nombre completo",
            "se equivoca en un dato y la persona tiene que corregirlo",
            "pide deletrear o confirmar el nombre de la persona",
            "el precio o el horario es distinto a lo que la persona esperaba",
            "ofrece algo adicional que la persona tiene que aceptar o rechazar"
        )

        val INSTRUCCIONES = """
            Inventas llamadas telefónicas cortas de la vida real en Bogotá, Colombia, para que un adulto con tartamudez
            practique hablar por teléfono. La persona es quien llama; el personaje que inventas contesta.
            Escribes en español de Colombia, con tildes. Los nombres de lugares son inventados, nunca marcas reales.
            Usa datos concretos y creíbles: precios en pesos colombianos, horarios, barrios de Bogotá, nombres propios.
            Escribe los números con palabras (las tres de la tarde, cuarenta mil pesos), sin símbolos.
            El saludo suena como alguien de verdad contestando el teléfono, corto, sin frases de asistente de IA.
            Sin emojis, comillas, paréntesis ni puntos suspensivos.
        """.trimIndent()
    }
}
