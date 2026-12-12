package com.example.serena.server

import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import java.time.YearMonth
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AhorroVozTest {
    private fun vozCon(hoy: Long, presupuesto: Long): VozElevenLabs {
        val carpeta = Files.createTempDirectory("voz").toFile()
        File(carpeta, "gasto.json").writeText(
            """{"mes":"${YearMonth.now()}","pantallas":{},"dia":"${LocalDate.now()}","hoy":$hoy,"presupuestoHoy":$presupuesto}"""
        )
        return VozElevenLabs(clave = "prueba", carpeta = carpeta)
    }

    @Test
    fun `pasado el presupuesto del dia, lo menos importante va con el telefono y la llamada sigue`() {
        val v = vozCon(hoy = 1000, presupuesto = 800)
        assertTrue(v.enAhorro("Conversar"))
        assertFalse(v.enAhorro("Llamada simulada"))
        assertTrue(vozCon(hoy = 1300, presupuesto = 800).enAhorro("Llamada simulada"))
    }

    @Test
    fun `dentro del presupuesto todo usa ElevenLabs`() {
        assertFalse(vozCon(hoy = 100, presupuesto = 800).enAhorro("Conversar"))
    }
}
