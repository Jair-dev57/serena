package com.example.serena.server

import java.time.LocalDate

/**
 * Sesion de respaldo, siempre la misma. Sirve para probar que la app y el servidor
 * se hablan. En el paso 6 Claude escribira el contenido segun tu nivel, y esta
 * sesion quedara como respaldo por si Claude falla.
 */
object SesionFija {
    fun para(fecha: LocalDate = LocalDate.now()): SesionDeHoy {
        val pasos = listOf(
            Paso(
                tipo = TipoEjercicio.RESPIRACION,
                titulo = "Respiracion",
                minutos = 2,
                nivel = 1
            ),
            Paso(
                tipo = TipoEjercicio.SILABAS_PROLONGADAS,
                titulo = "Habla prolongada",
                minutos = 8,
                nivel = 1,
                contenido = listOf(
                    "Me gusta caminar por la manana temprano.",
                    "Hoy quiero hablar con calma.",
                    "El cafe de la esquina abre a las siete."
                )
            ),
            Paso(
                tipo = TipoEjercicio.PENSAMIENTO_TCC,
                titulo = "Pensamiento y ensayo: llamar al medico",
                minutos = 4,
                nivel = 1,
                contenido = listOf("Llamar al medico para pedir una cita")
            ),
            Paso(
                tipo = TipoEjercicio.AUTOEVALUACION,
                titulo = "Autoevaluacion",
                minutos = 1,
                nivel = 1
            )
        )
        return SesionDeHoy(
            fecha = fecha.toString(),
            minutosTotales = pasos.sumOf { it.minutos },
            pasos = pasos
        )
    }
}
