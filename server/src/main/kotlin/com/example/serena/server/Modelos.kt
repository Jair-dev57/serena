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
    val pasos: List<Paso>
)

@Serializable
data class Paso(
    /** Tipo fijo de ejercicio; la app decide que pantalla abrir segun este valor. */
    val tipo: TipoEjercicio,
    val titulo: String,
    val minutos: Int,
    /** Nivel de 1 a 10 dentro de ese tipo. */
    val nivel: Int,
    /** Contenido del dia: frases, palabras o el tema. Hoy es fijo; luego lo escribira Claude. */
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
