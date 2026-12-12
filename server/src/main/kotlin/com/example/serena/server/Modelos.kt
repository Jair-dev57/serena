package com.example.serena.server

import kotlinx.serialization.Serializable

/**
 * Lo que la app recibe al pedir "la sesion de hoy".
 * Mas adelante estos modelos se compartiran con la app (carpeta shared/).
 */
@Serializable
data class SesionDeHoy(
    /** Fecha en formato AAAA-MM-DD. */
    val fecha: String,
    /** Minutos totales de la sesion (meta: 15). */
    val minutosTotales: Int,
    val pasos: List<Paso>,
    /** "claude" si Claude escribio el contenido; "respaldo" si es el contenido fijo. */
    val escritaPor: String = "respaldo",
    /** Tema de la semana: todas las frases giran alrededor de el. */
    val temaSemana: String = "",
    /** Para Practicar > Leer: frases de un texto corto sobre el tema. */
    val lectura: List<String> = emptyList(),
    /** Para Practicar > Conversar: preguntas abiertas sobre el tema. */
    val preguntas: List<String> = emptyList(),
    /** Para Practicar > Inicio suave: frases cortas que empiezan con vocal o sonido suave. */
    val iniciosSuaves: List<String> = emptyList(),
    /** Frase del dia que Seri dice en Inicio (la escribe Claude; vacia = la app usa la suya). */
    val fraseSeri: String = "",
    /** Palabras dificiles del diario con las que Claude escribio la sesion (vacio = ninguna). */
    val palabrasUsadas: List<String> = emptyList()
)

@Serializable
data class Paso(
    /** Tipo fijo de ejercicio; la app decide que pantalla abrir segun este valor. */
    val tipo: TipoEjercicio,
    val titulo: String,
    val minutos: Int,
    /** Nivel de 1 a 10 dentro de ese tipo. */
    val nivel: Int,
    /** Contenido del dia: frases, palabras o el tema. Lo escribe Claude (o es el de respaldo). */
    val contenido: List<String> = emptyList()
)

/** Los tipos de ejercicio del diseno tecnico. Claude nunca inventa tipos nuevos. */
@Serializable
enum class TipoEjercicio {
    RESPIRACION,
    SILABAS_PROLONGADAS,
    PALABRAS_DIFICILES,
    FRASES_CORTAS,
    LECTURA,
    HABLA_ESPONTANEA,
    PENSAMIENTO_TCC,
    LLAMADA_SIMULADA,
    AUTOEVALUACION
}

/** Lo que la app manda al terminar la sesion del dia con la autoevaluacion. */
@Serializable
data class ResultadoDeSesion(
    /** Fecha en formato AAAA-MM-DD. */
    val fecha: String,
    /** Tartamudez del dia, 0 a 9. */
    val gravedad: Int,
    /** Ansiedad al hablar, 0 a 10. */
    val ansiedad: Int,
    val nota: String? = null,
    /** Los ejercicios que hizo en la sesion, con el nivel al que los hizo. */
    val pasos: List<PasoHecho>
)

@Serializable
data class PasoHecho(val tipo: TipoEjercicio, val nivel: Int)

/** Respuesta a la app: que niveles cambiaron y un mensaje corto para mostrar. */
@Serializable
data class RespuestaResultado(
    val cambios: List<CambioDeNivel>,
    val mensaje: String
)

@Serializable
data class CambioDeNivel(val tipo: TipoEjercicio, val antes: Int, val ahora: Int)
