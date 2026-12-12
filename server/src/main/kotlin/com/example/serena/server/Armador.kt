package com.example.serena.server

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate

/**
 * Arma la sesion del dia: la forma (pasos y minutos) es fija y la deciden las reglas;
 * Claude solo escribe las frases. Si Claude falla o escribe algo raro, se usa el respaldo.
 */
class Armador(
    private val almacen: Almacen,
    private val escritor: EscritorDeContenido
) {
    private val mutex = Mutex()

    suspend fun sesionDeHoy(hoy: LocalDate = LocalDate.now(), palabras: List<String> = emptyList()): SesionDeHoy = mutex.withLock {
        // Si Claude ya la escribio hoy, se reutiliza: una sola llamada (un solo cobro) por dia
        val guardada = almacen.datos().sesionGuardada
        // (si es de antes del tema de la semana o de la frase de Seri, se vuelve a escribir una vez para que traiga todo)
        if (guardada != null && guardada.fecha == hoy.toString() && guardada.escritaPor == "claude" &&
            guardada.temaSemana.isNotBlank() && guardada.fraseSeri.isNotBlank() &&
            // Si hoy llegaron palabras dificiles y la sesion guardada no las uso, se escribe una vez mas
            (palabras.isEmpty() || guardada.palabrasUsadas.isNotEmpty())
        ) {
            return guardada.conNiveles()
        }

        val nivelHabla = almacen.nivel(TipoEjercicio.SILABAS_PROLONGADAS)
        val nivelSituaciones = almacen.nivel(TipoEjercicio.PENSAMIENTO_TCC)
        val ultimo = almacen.datos().resultados.lastOrNull()
        val pedido = PedidoDeContenido(
            nivelHablaProlongada = nivelHabla,
            nivelSituaciones = nivelSituaciones,
            situacionesPosibles = SITUACIONES,
            situacionesRecientes = almacen.datos().situacionesRecientes,
            ultimoDiaDificil = ultimo != null && Niveles.fueDificil(ultimo.gravedad, ultimo.ansiedad),
            temaSemana = temaDeLaSemana(hoy),
            palabrasDificiles = palabras
        )
        // La llamada a Claude tarda unos segundos: se hace aparte para no trabar el servidor
        val contenido = withContext(Dispatchers.IO) { escritor.escribir(pedido) }?.let { validar(it) }
        val dificil = ultimo != null && Niveles.fueDificil(ultimo.gravedad, ultimo.ansiedad)
        val sesion = armar(hoy, nivelHabla, nivelSituaciones, contenido, contenido?.patronDeRespiracion() ?: patronDeRespiracion(hoy, dificil)).let {
            if (contenido != null) it.copy(palabrasUsadas = palabras) else it
        }

        if (contenido != null) {
            almacen.cambiar { datos ->
                datos.copy(
                    sesionGuardada = sesion,
                    situacionesRecientes = (datos.situacionesRecientes + contenido.situacion).takeLast(3)
                )
            }
        }
        sesion
    }

    /** Si el nivel cambio despues de escribirla, se muestra el nivel actual. */
    private fun SesionDeHoy.conNiveles() = copy(
        pasos = pasos.map { paso ->
            if (paso.tipo in Niveles.conNivel) paso.copy(nivel = almacen.nivel(paso.tipo)) else paso
        }
    )

    private fun armar(hoy: LocalDate, nivelHabla: Int, nivelSituaciones: Int, contenido: ContenidoDelDia?, respiracion: String): SesionDeHoy {
        val respaldo = SesionFija.para(hoy).copy(temaSemana = temaDeLaSemana(hoy))
        if (contenido == null) {
            // Contenido fijo, pero con tus niveles de verdad
            return respaldo.copy(
                pasos = respaldo.pasos.map { paso ->
                    when (paso.tipo) {
                        TipoEjercicio.SILABAS_PROLONGADAS -> paso.copy(nivel = nivelHabla)
                        TipoEjercicio.PENSAMIENTO_TCC -> paso.copy(nivel = nivelSituaciones)
                        TipoEjercicio.RESPIRACION -> paso.copy(contenido = listOf(respiracion))
                        else -> paso
                    }
                }
            )
        }
        val pasos = respaldo.pasos.map { paso ->
            when (paso.tipo) {
                TipoEjercicio.RESPIRACION -> paso.copy(contenido = listOf(respiracion))
                TipoEjercicio.SILABAS_PROLONGADAS ->
                    paso.copy(nivel = nivelHabla, contenido = contenido.frasesHablaProlongada)
                TipoEjercicio.PENSAMIENTO_TCC -> paso.copy(
                    titulo = "Pensamiento y ensayo: ${contenido.situacion.replaceFirstChar { it.lowercase() }}",
                    nivel = nivelSituaciones,
                    contenido = contenido.frasesSituacion
                )
                else -> paso
            }
        }
        return respaldo.copy(
            pasos = pasos,
            escritaPor = "claude",
            lectura = contenido.lectura,
            preguntas = contenido.preguntas,
            iniciosSuaves = contenido.iniciosSuaves,
            fraseSeri = contenido.fraseSeri
        )
    }

    companion object {
        /**
         * El patron de respiracion del dia, "inhala-sosten-exhala-ciclos" en segundos.
         * Rota entre tres para variar; despues de un dia dificil usa una exhalacion mas larga.
         */
        fun patronDeRespiracion(dia: LocalDate, ultimoDiaDificil: Boolean): String =
            if (ultimoDiaDificil) "4-0-7-6"
            else listOf("3-0-5-7", "4-0-6-6", "4-2-6-5")[dia.dayOfYear % 3]

        /** Un tema por semana; se repiten en orden. Asi el contenido cambia y no aburre. */
        val TEMAS = listOf(
            "Restaurantes y comida",
            "Trabajo y entrevistas",
            "Llamadas por teléfono",
            "Familia y amigos",
            "Compras y tramites",
            "Viajes y transporte",
            "Hablar en grupo",
            "Tus gustos y planes"
        )

        fun temaDeLaSemana(dia: LocalDate): String {
            val semana = dia.get(java.time.temporal.IsoFields.WEEK_OF_WEEK_BASED_YEAR)
            return TEMAS[semana % TEMAS.size]
        }

        /** Las situaciones de la app, de menor a mayor miedo (luego las ordenaras tu). */
        val SITUACIONES = listOf(
            "Preguntar una dirección",
            "Comprar en la panadería",
            "Pedir en un restaurante",
            "Presentarte a alguien",
            "Llamar al médico",
            "Llamar a atención al cliente",
            "Dar tu opinión en una reunión",
            "Entrevista de trabajo"
        )

        /** Revisa lo que escribio Claude. Si algo no cuadra, null (se usa el respaldo). */
        fun validar(c: ContenidoDelDia): ContenidoDelDia? {
            val frases = c.frasesHablaProlongada.map { it.trim() }.filter { it.isNotEmpty() }
            val dialogo = c.frasesSituacion.map { it.trim() }.filter { it.isNotEmpty() }
            val situacion = SITUACIONES.firstOrNull { it.equals(c.situacion.trim(), ignoreCase = true) }
            val ok = frases.size in 3..6 && frases.all { it.length <= 220 } &&
                dialogo.size in 2..4 && dialogo.all { it.length <= 220 } &&
                situacion != null
            if (!ok) return null
            // Lo de Practicar es extra: si viene raro, se deja vacio y la app usa sus frases de siempre
            fun extra(lista: List<String>, cuantas: IntRange) =
                lista.map { it.trim() }.filter { it.isNotEmpty() && it.length <= 220 }.takeIf { it.size in cuantas }.orEmpty()
            return ContenidoDelDia(
                frasesHablaProlongada = frases,
                situacion = situacion!!,
                frasesSituacion = dialogo,
                respiraInhalar = c.respiraInhalar, respiraSostener = c.respiraSostener,
                respiraExhalar = c.respiraExhalar, respiraCiclos = c.respiraCiclos,
                lectura = extra(c.lectura, 2..6),
                preguntas = extra(c.preguntas, 2..5),
                iniciosSuaves = extra(c.iniciosSuaves, 3..8),
                // Frase de Seri: corta, de una sola linea y sin emojis; si viene rara, la app usa la suya
                fraseSeri = c.fraseSeri.trim().removeSurrounding("\"").replace(Regex("\\s+"), " ")
                    .takeIf { it.length in 4..120 && it.none { ch -> Character.isSurrogate(ch) } }
                    // nunca vacia en una sesion de Claude (asi la sesion guardada de hoy se reutiliza y no se paga dos veces)
                    ?: "Unos minutos de calma y arrancamos."
            )
        }
    }
}
