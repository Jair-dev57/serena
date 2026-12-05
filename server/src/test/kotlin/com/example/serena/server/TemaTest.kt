package com.example.serena.server

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class TemaTest {
    @Test
    fun `el tema cambia de una semana a la siguiente y no dentro de la semana`() {
        val lunes = LocalDate.of(2026, 12, 7)
        assertEquals(Armador.temaDeLaSemana(lunes), Armador.temaDeLaSemana(lunes.plusDays(6)))
        assertNotEquals(Armador.temaDeLaSemana(lunes), Armador.temaDeLaSemana(lunes.plusDays(7)))
    }

    @Test
    fun `lo de practicar se valida aparte y si viene raro queda vacio`() {
        val base = ContenidoDelDia(
            frasesHablaProlongada = listOf("Uno dos tres.", "Cuatro cinco.", "Seis siete."),
            situacion = "Pedir en un restaurante",
            frasesSituacion = listOf("Hola.", "Quiero un cafe."),
            lectura = listOf("Una.", "Dos.", "Tres."),
            preguntas = listOf("Solo una?"),
            iniciosSuaves = listOf("Mesa.", "Agua.", "Sopa.")
        )
        val ok = Armador.validar(base)!!
        assertEquals(3, ok.lectura.size)
        assertTrue(ok.preguntas.isEmpty())
        assertEquals(3, ok.iniciosSuaves.size)
    }

    @Test
    fun `la sesion de respaldo trae el tema de la semana`() = kotlinx.coroutines.runBlocking {
        val sesion = Armador(Almacen.enMemoria(), SinClaude).sesionDeHoy(LocalDate.of(2026, 12, 7))
        assertEquals(Armador.temaDeLaSemana(LocalDate.of(2026, 12, 7)), sesion.temaSemana)
    }
}
