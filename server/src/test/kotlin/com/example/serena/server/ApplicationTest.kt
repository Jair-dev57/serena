package com.example.serena.server

import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ApplicationTest {

    @Test
    fun `responde que esta encendido`() = testApplication {
        application { serena(Almacen.enMemoria(), SinClaude, prepararAlEncender = false) }
        val respuesta = client.get("/")
        assertEquals(HttpStatusCode.OK, respuesta.status)
        assertEquals("Serena: servidor encendido", respuesta.bodyAsText())
    }

    @Test
    fun `la sesion de hoy dura 15 minutos y termina con la autoevaluacion`() = testApplication {
        application { serena(Almacen.enMemoria(), SinClaude, prepararAlEncender = false) }
        val respuesta = client.get("/api/sesion-de-hoy")
        assertEquals(HttpStatusCode.OK, respuesta.status)

        val sesion = Json.decodeFromString<SesionDeHoy>(respuesta.bodyAsText())
        assertEquals(15, sesion.minutosTotales)
        assertEquals(TipoEjercicio.AUTOEVALUACION, sesion.pasos.last().tipo)
        assertTrue(sesion.pasos.all { it.nivel in 1..10 })
    }
}
