package com.example.serena.server

import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.testApplication
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NivelesTest {
    private fun r(nivel: Int, g: Int, a: Int) = Resultado("2026-12-05", TipoEjercicio.SILABAS_PROLONGADAS, nivel, g, a)

    @Test
    fun `tres sesiones buenas en el mismo nivel suben uno`() {
        assertEquals(2, Niveles.nuevoNivel(1, listOf(r(1, 1, 2), r(1, 2, 3), r(1, 0, 1))))
    }

    @Test
    fun `dos sesiones buenas no bastan`() {
        assertEquals(1, Niveles.nuevoNivel(1, listOf(r(1, 1, 2), r(1, 2, 3))))
    }

    @Test
    fun `una sesion media corta la racha`() {
        assertEquals(3, Niveles.nuevoNivel(3, listOf(r(3, 1, 1), r(3, 4, 2), r(3, 1, 1), r(3, 1, 1))))
    }

    @Test
    fun `un dia dificil baja uno, pero nunca de 1`() {
        assertEquals(4, Niveles.nuevoNivel(5, listOf(r(5, 6, 2))))
        assertEquals(4, Niveles.nuevoNivel(5, listOf(r(5, 1, 8))))
        assertEquals(1, Niveles.nuevoNivel(1, listOf(r(1, 9, 10))))
    }

    @Test
    fun `tras subir se empieza de cero en el nivel nuevo`() {
        assertEquals(2, Niveles.nuevoNivel(2, listOf(r(1, 0, 0), r(1, 0, 0), r(1, 0, 0), r(2, 0, 0))))
    }

    @Test
    fun `el endpoint de resultados sube el nivel a la tercera sesion buena`() = testApplication {
        val almacen = Almacen.enMemoria()
        application { serena(almacen, SinClaude, prepararAlEncender = false) }
        val cuerpo = """{"fecha":"2026-12-05","gravedad":1,"ansiedad":2,
            "pasos":[{"tipo":"RESPIRACION","nivel":1},{"tipo":"SILABAS_PROLONGADAS","nivel":1}]}"""
        repeat(2) {
            val resp = client.post("/api/resultados") { contentType(ContentType.Application.Json); setBody(cuerpo) }
            assertEquals(HttpStatusCode.OK, resp.status)
        }
        val tercera = client.post("/api/resultados") { contentType(ContentType.Application.Json); setBody(cuerpo) }
        val respuesta = Json.decodeFromString<RespuestaResultado>(tercera.bodyAsText())
        assertEquals(listOf(CambioDeNivel(TipoEjercicio.SILABAS_PROLONGADAS, 1, 2)), respuesta.cambios)
        assertTrue(respuesta.mensaje.contains("nivel 2"))
        // Respiracion no tiene nivel
        assertEquals(1, almacen.nivel(TipoEjercicio.RESPIRACION))

        val sesion = Json.decodeFromString<SesionDeHoy>(client.get("/api/sesion-de-hoy").bodyAsText())
        assertEquals(2, sesion.pasos.first { it.tipo == TipoEjercicio.SILABAS_PROLONGADAS }.nivel)
    }

    @Test
    fun `resultado mal formado responde 400`() = testApplication {
        application { serena(Almacen.enMemoria(), SinClaude, prepararAlEncender = false) }
        val resp = client.post("/api/resultados") { contentType(ContentType.Application.Json); setBody("{}") }
        assertEquals(HttpStatusCode.BadRequest, resp.status)
    }
}

class ArmadorTest {
    private val bueno = ContenidoDelDia(
        frasesHablaProlongada = listOf("Hola, buenos dias.", "Me gusta el sol.", "Hoy es un buen dia.", "Ella mira la luna."),
        situacion = "Comprar en la panadería",
        frasesSituacion = listOf("Buenos dias.", "Me regala dos panes, por favor.", "Gracias.")
    )

    @Test
    fun `usa lo que escribe Claude y lo llama una sola vez por dia`() = runBlocking {
        var llamadas = 0
        val armador = Armador(Almacen.enMemoria()) { llamadas++; bueno }
        val hoy = LocalDate.of(2026, 12, 5)
        val sesion = armador.sesionDeHoy(hoy)
        armador.sesionDeHoy(hoy)
        assertEquals(1, llamadas)
        assertEquals("claude", sesion.escritaPor)
        assertEquals(15, sesion.minutosTotales)
        assertEquals(bueno.frasesHablaProlongada, sesion.pasos.first { it.tipo == TipoEjercicio.SILABAS_PROLONGADAS }.contenido)
        assertEquals("Pensamiento y ensayo: comprar en la panadería", sesion.pasos.first { it.tipo == TipoEjercicio.PENSAMIENTO_TCC }.titulo)

        armador.sesionDeHoy(hoy.plusDays(1))
        assertEquals(2, llamadas)
    }

    @Test
    fun `si Claude inventa una situacion se usa el respaldo`() = runBlocking {
        val armador = Armador(Almacen.enMemoria()) { bueno.copy(situacion = "Ir a la luna") }
        val sesion = armador.sesionDeHoy(LocalDate.of(2026, 12, 5))
        assertEquals("respaldo", sesion.escritaPor)
        assertEquals(15, sesion.minutosTotales)
    }

    @Test
    fun `validar rechaza listas vacias`() {
        assertNull(Armador.validar(bueno.copy(frasesHablaProlongada = emptyList())))
        assertNull(Armador.validar(bueno.copy(frasesSituacion = listOf("Solo una"))))
    }
}

class EscritorClaudeTest {
    @Test
    fun `la peticion a Claude se arma con el esquema de ContenidoDelDia y esfuerzo bajo`() {
        val pedido = PedidoDeContenido(1, 1, Armador.SITUACIONES, emptyList(), false)
        val params = EscritorClaude("claude-opus-5-5").parametros(pedido).rawParams
        val json = params.toString()
        assertTrue(json.contains("frasesHablaProlongada"))
        assertTrue(json.contains("low", ignoreCase = true))
    }
}
