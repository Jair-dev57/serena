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
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MisionTest {
    private val falso = object : EscritorDeMisiones {
        override fun mision(p: PedidoDeMision) = MisionNueva("Pide un café y un pan en la tienda.", listOf("café", "pan"))
        override fun pregunta(p: PedidoDePregunta) = PreguntaDeSeri("¿Qué te respondió la cajera?")
    }

    @Test
    fun `devuelve la mision y la pregunta`() = testApplication {
        application { serena(Almacen.enMemoria(), SinClaude, prepararAlEncender = false, misiones = falso) }
        val m = client.post("/api/mision") { contentType(ContentType.Application.Json); setBody(Json.encodeToString(PedidoDeMision(0, "Hablar sin miedo", listOf("café")))) }
        assertEquals(HttpStatusCode.OK, m.status)
        assertTrue(m.bodyAsText().contains("café"))
        val q = client.post("/api/mision/pregunta") { contentType(ContentType.Application.Json); setBody(Json.encodeToString(PedidoDePregunta("Pide un café", "Fui y pedí un café"))) }
        assertTrue(q.bodyAsText().contains("cajera"))
    }

    @Test
    fun `sin Claude responde 503`() = testApplication {
        application { serena(Almacen.enMemoria(), SinClaude, prepararAlEncender = false, misiones = SinMisiones) }
        val m = client.post("/api/mision") { contentType(ContentType.Application.Json); setBody("{}") }
        assertEquals(HttpStatusCode.ServiceUnavailable, m.status)
    }

    @Test
    fun `el nivel 0 es con la familia`() {
        assertTrue(MisionesClaude.mensajeMision(PedidoDeMision(0)).contains("familia"))
    }

    @Test
    fun `limpiar quita palabras que no estan en el texto`() {
        assertNull(MisionesClaude.limpiarMision(MisionDeClaude(" ")))
        val m = MisionesClaude.limpiarMision(MisionDeClaude("Pide un  café en la tienda.", listOf("café", "perro", "Tienda")))!!
        assertEquals("Pide un café en la tienda.", m.texto)
        assertEquals(listOf("café", "Tienda"), m.palabras)
    }

    @Test
    fun `el mensaje lleva nivel, meta y palabras`() {
        val t = MisionesClaude.mensajeMision(PedidoDeMision(2, "Llamadas", listOf("pizza"), listOf("Llama a una tienda")))
        assertTrue(t.contains("MEDIA") && t.contains("Llamadas") && t.contains("pizza") && t.contains("Llama a una tienda"))
    }
}
