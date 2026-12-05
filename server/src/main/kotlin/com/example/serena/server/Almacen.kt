package com.example.serena.server

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/** Un resultado guardado: un tipo de ejercicio, a que nivel y como te fue. */
@Serializable
data class Resultado(
    val fecha: String,
    val tipo: TipoEjercicio,
    val nivel: Int,
    val gravedad: Int,
    val ansiedad: Int
)

/** Todo lo que el servidor recuerda. Se guarda en un archivo JSON. */
@Serializable
data class Datos(
    /** Nivel actual de cada tipo de ejercicio (1 a 10). Si falta, es 1. */
    val niveles: Map<TipoEjercicio, Int> = emptyMap(),
    val resultados: List<Resultado> = emptyList(),
    /** La sesion de hoy ya escrita por Claude, para no pagar dos veces el mismo dia. */
    val sesionGuardada: SesionDeHoy? = null,
    /** Las ultimas situaciones ensayadas, para no repetir. */
    val situacionesRecientes: List<String> = emptyList()
)

/**
 * Guarda los datos en un archivo (por defecto server/datos/serena.json).
 * Es un solo usuario, asi que un archivo basta; no hace falta base de datos.
 */
class Almacen(private val archivo: File?) {
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true; encodeDefaults = true }
    private var datos: Datos = leer()

    @Synchronized
    fun datos(): Datos = datos

    @Synchronized
    fun cambiar(cambio: (Datos) -> Datos): Datos {
        datos = cambio(datos)
        archivo?.let {
            it.parentFile?.mkdirs()
            it.writeText(json.encodeToString(Datos.serializer(), datos))
        }
        return datos
    }

    fun nivel(tipo: TipoEjercicio): Int = datos().niveles[tipo] ?: 1

    private fun leer(): Datos {
        val f = archivo ?: return Datos()
        if (!f.exists()) return Datos()
        return runCatching { json.decodeFromString(Datos.serializer(), f.readText()) }.getOrElse { Datos() }
    }

    companion object {
        /** Solo en memoria: para las pruebas automaticas. */
        fun enMemoria() = Almacen(null)

        fun enArchivo() = Almacen(File(System.getenv("SERENA_DATOS") ?: "datos/serena.json"))
    }
}
