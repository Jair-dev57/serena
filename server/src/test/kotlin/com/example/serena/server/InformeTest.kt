package com.example.serena.server

import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InformeTest {
    private val pedido = PedidoDeInforme(
        nivel = "Moderado", bloqueosPorMinuto = 6f, pausaMasLarga = 2.1f, palabrasPorMinuto = 110,
        momentos = listOf(MomentoMarcado("0:42", "posible bloqueo", 2.1f, listOf("Sube las cejas")))
    )

    @Test
    fun `el informe devuelve el texto que escribe el redactor`() = testApplication {
        application {
            serena(Almacen.enMemoria(), SinClaude, prepararAlEncender = false,
                redactor = { TextoDelInforme("Vas bien.", listOf("Alargar 3 minutos")) })
        }
        val r = client.post("/api/informe") {
            contentType(ContentType.Application.Json)
            setBody(Json.encodeToString(pedido))
        }
        assertEquals(HttpStatusCode.OK, r.status)
        assertTrue(r.bodyAsText().contains("Vas bien."))
    }

    @Test
    fun `sin Claude responde 503 y la app usa su texto propio`() = testApplication {
        application { serena(Almacen.enMemoria(), SinClaude, prepararAlEncender = false, redactor = SinRedactor) }
        val r = client.post("/api/informe") {
            contentType(ContentType.Application.Json)
            setBody(Json.encodeToString(pedido))
        }
        assertEquals(HttpStatusCode.ServiceUnavailable, r.status)
    }

    @Test
    fun `un pedido roto da 400`() = testApplication {
        application { serena(Almacen.enMemoria(), SinClaude, prepararAlEncender = false, redactor = SinRedactor) }
        val r = client.post("/api/informe") { contentType(ContentType.Application.Json); setBody("{\"x\":1}") }
        assertEquals(HttpStatusCode.BadRequest, r.status)
    }

    @Test
    fun `se recortan los consejos a tres y se descarta un resumen vacio`() {
        val t = RedactorClaude.limpiar(RespuestaDeInforme("Hola", listOf("a", " ", "b", "c", "d")))
        assertEquals(listOf("a", "b", "c"), t?.consejos)
        assertNull(RedactorClaude.limpiar(RespuestaDeInforme("  ", listOf("a"))))
    }
}
