package com.example.serena.server

import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.testApplication
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ConversacionTest {
    private val pedido = PedidoDeConversacion(
        tema = "Restaurantes y comida",
        turnos = listOf(Turno("seri", "¿Qué te gusta comer?"), Turno("tu", "Me gusta el ajiaco")),
        respuestasDadas = 1
    )

    @Test
    fun `devuelve lo que dice el conversador`() = testApplication {
        application {
            serena(Almacen.enMemoria(), SinClaude, prepararAlEncender = false,
                conversador = { RespuestaDeSeri("Qué rico. ¿Quién lo prepara en tu casa?") })
        }
        val r = client.post("/api/conversar") { contentType(ContentType.Application.Json); setBody(Json.encodeToString(pedido)) }
        assertEquals(HttpStatusCode.OK, r.status)
        assertTrue(r.bodyAsText().contains("Quién lo prepara"))
    }

    @Test
    fun `sin Claude responde 503`() = testApplication {
        application { serena(Almacen.enMemoria(), SinClaude, prepararAlEncender = false, conversador = SinConversador) }
        val r = client.post("/api/conversar") { contentType(ContentType.Application.Json); setBody(Json.encodeToString(pedido)) }
        assertEquals(HttpStatusCode.ServiceUnavailable, r.status)
    }

    @Test
    fun `limpiar recorta, descarta vacios y cierra al llegar al maximo`() {
        assertNull(ConversadorClaude.limpiar(RespuestaDeClaude("  "), pedido))
        val largo = ConversadorClaude.limpiar(RespuestaDeClaude("a".repeat(500)), pedido)
        assertNotNull(largo)
        assertEquals(280, largo.texto.length)
        assertEquals(false, largo.termina)
        val fin = ConversadorClaude.limpiar(RespuestaDeClaude("Chao"), pedido.copy(respuestasDadas = 6))
        assertEquals(true, fin?.termina)
    }
}

class LargoDeConversacionTest {
    @Test
    fun `a mas nivel Seri puede hablar mas`() {
        assertTrue(ConversadorClaude.largoPedido(1).contains("10 palabras"))
        assertTrue(ConversadorClaude.largoPedido(5).contains("15 palabras"))
        assertTrue(ConversadorClaude.largoPedido(9).contains("20 palabras"))
    }
}

class LlamadaTest {
    @Test
    fun `en la llamada Seri dice como mucho dos frases cortas`() {
        val t = ConversadorClaude.recortarLlamada("Listo. Ya le reviso. Un momentico por favor. ¿Algo más?")
        assertEquals("Listo. Ya le reviso.", t)
        val largo = ConversadorClaude.recortarLlamada("a".repeat(150) + ". " + "b".repeat(50) + ".")
        assertEquals("a".repeat(150) + ".", largo)
        val p = PedidoDeConversacion(modo = "llamada", respuestasDadas = 1)
        assertEquals("Hola. ¿Qué necesita?", ConversadorClaude.limpiar(RespuestaDeClaude("Hola. ¿Qué necesita? Dígame."), p)?.texto)
    }

    @Test
    fun `la ficha de la llamada lleva personaje, datos y giro`() {
        val l = LlamadasClaude.armar(
            LlamadaDeClaude("Clínica Sonrisas", "Pide cita el jueves.", "Marta, recepcionista", "Limpieza cuesta ochenta mil pesos", "No hay jueves, ofrece viernes", "Clínica Sonrisas, habla Marta. ¿En qué le ayudo?"),
            "apurado", listOf("perro")
        )
        assertNotNull(l)
        assertTrue(l.ficha.contains("Marta") && l.ficha.contains("ochenta mil") && l.ficha.contains("viernes") && l.ficha.contains("perro"))
        assertNull(LlamadasClaude.armar(LlamadaDeClaude(nombre = ""), "x", emptyList()))
    }

    @Test
    fun `sin Claude la llamada responde 503`() = testApplication {
        application { serena(Almacen.enMemoria(), SinClaude, prepararAlEncender = false, llamadas = SinLlamadas) }
        val r = client.post("/api/llamada") { contentType(ContentType.Application.Json); setBody("{}") }
        assertEquals(HttpStatusCode.ServiceUnavailable, r.status)
    }
}
