package com.example.serena.server

/**
 * Las reglas que suben o bajan el nivel. Son reglas fijas en codigo, no las decide Claude
 * (diseno tecnico, "Motor de sesiones").
 *
 * - Te fue mal (tartamudez 5 o mas, o ansiedad 7 o mas): baja un nivel.
 * - Tres sesiones seguidas en este nivel con tartamudez 2 o menos y ansiedad 3 o menos: sube un nivel.
 * - Lo demas (por ejemplo tartamudez 3 o 4): mismo nivel, con contenido nuevo.
 */
object Niveles {
    const val MINIMO = 1
    const val MAXIMO = 10
    const val SESIONES_PARA_SUBIR = 3

    /** Tipos que tienen nivel. Respiracion y autoevaluacion no suben ni bajan. */
    val conNivel = setOf(
        TipoEjercicio.SILABAS_PROLONGADAS,
        TipoEjercicio.PALABRAS_DIFICILES,
        TipoEjercicio.FRASES_CORTAS,
        TipoEjercicio.LECTURA,
        TipoEjercicio.HABLA_ESPONTANEA,
        TipoEjercicio.PENSAMIENTO_TCC,
        TipoEjercicio.LLAMADA_SIMULADA
    )

    fun fueDificil(gravedad: Int, ansiedad: Int) = gravedad >= 5 || ansiedad >= 7
    fun fueBien(gravedad: Int, ansiedad: Int) = gravedad <= 2 && ansiedad <= 3

    /**
     * Nivel nuevo segun los resultados guardados de un tipo.
     * [resultados] van del mas viejo al mas nuevo e incluyen el de hoy.
     */
    fun nuevoNivel(actual: Int, resultados: List<Resultado>): Int {
        val ultimo = resultados.lastOrNull() ?: return actual
        if (fueDificil(ultimo.gravedad, ultimo.ansiedad)) {
            return (actual - 1).coerceAtLeast(MINIMO)
        }
        // Solo cuentan las sesiones hechas en el nivel actual (tras subir, se empieza de cero)
        val enEsteNivel = resultados.takeLastWhile { it.nivel == actual }
        val ultimas = enEsteNivel.takeLast(SESIONES_PARA_SUBIR)
        if (ultimas.size == SESIONES_PARA_SUBIR && ultimas.all { fueBien(it.gravedad, it.ansiedad) }) {
            return (actual + 1).coerceAtMost(MAXIMO)
        }
        return actual
    }

    /** Guarda el resultado de la sesion y aplica las reglas. Devuelve lo que cambio. */
    fun registrar(almacen: Almacen, resultado: ResultadoDeSesion): RespuestaResultado {
        val gravedad = resultado.gravedad.coerceIn(0, 9)
        val ansiedad = resultado.ansiedad.coerceIn(0, 10)
        val cambios = mutableListOf<CambioDeNivel>()

        almacen.cambiar { datos ->
            var niveles = datos.niveles
            var resultados = datos.resultados
            resultado.pasos
                .filter { it.tipo in conNivel }
                .distinctBy { it.tipo }
                .forEach { paso ->
                    val actual = niveles[paso.tipo] ?: MINIMO
                    resultados = resultados + Resultado(
                        fecha = resultado.fecha,
                        tipo = paso.tipo,
                        // Se guarda con el nivel actual del servidor (la app pudo tener una sesion vieja)
                        nivel = actual,
                        gravedad = gravedad,
                        ansiedad = ansiedad
                    )
                    val nuevo = nuevoNivel(actual, resultados.filter { it.tipo == paso.tipo })
                    if (nuevo != actual) {
                        cambios += CambioDeNivel(paso.tipo, actual, nuevo)
                        niveles = niveles + (paso.tipo to nuevo)
                    }
                }
            datos.copy(niveles = niveles, resultados = resultados.takeLast(500))
        }

        return RespuestaResultado(cambios = cambios, mensaje = mensaje(cambios, gravedad, ansiedad))
    }

    private fun mensaje(cambios: List<CambioDeNivel>, gravedad: Int, ansiedad: Int): String {
        val subio = cambios.firstOrNull { it.ahora > it.antes }
        val bajo = cambios.firstOrNull { it.ahora < it.antes }
        return when {
            subio != null -> "Subiste a nivel ${subio.ahora} en ${nombre(subio.tipo)}. Bien hecho!"
            bajo != null -> "Manana bajamos a nivel ${bajo.ahora} en ${nombre(bajo.tipo)}, con calma."
            fueDificil(gravedad, ansiedad) -> "Hoy fue dificil. Manana seguimos con calma."
            else -> "Guardado. Manana tendras frases nuevas."
        }
    }

    fun nombre(tipo: TipoEjercicio) = when (tipo) {
        TipoEjercicio.RESPIRACION -> "respiracion"
        TipoEjercicio.SILABAS_PROLONGADAS -> "habla prolongada"
        TipoEjercicio.PALABRAS_DIFICILES -> "palabras dificiles"
        TipoEjercicio.FRASES_CORTAS -> "frases cortas"
        TipoEjercicio.LECTURA -> "lectura"
        TipoEjercicio.HABLA_ESPONTANEA -> "habla espontanea"
        TipoEjercicio.PENSAMIENTO_TCC -> "situaciones"
        TipoEjercicio.LLAMADA_SIMULADA -> "llamadas"
        TipoEjercicio.AUTOEVALUACION -> "autoevaluacion"
    }
}
