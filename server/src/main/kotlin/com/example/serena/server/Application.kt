package com.example.serena.server

import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.calllogging.CallLogging
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.response.respondBytes
import io.ktor.http.ContentType
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.ktor.server.routing.routing
import kotlinx.serialization.json.Json

/** Puerto del servidor. Se puede cambiar con la variable de entorno PORT. */
private val PUERTO = System.getenv("PORT")?.toIntOrNull() ?: 8080

fun main() {
    // 0.0.0.0 = escucha en toda la red de la casa, para que el telefono pueda conectarse por wifi
    embeddedServer(Netty, port = PUERTO, host = "0.0.0.0", module = Application::serena)
        .start(wait = true)
}

/**
 * Todo lo que hace el servidor. Los tests pasan un almacen en memoria y SinClaude;
 * de verdad se usa el archivo datos/serena.json y Claude.
 */
fun Application.serena(
    almacen: Almacen = Almacen.enArchivo(),
    escritor: EscritorDeContenido = EscritorClaude(),
    prepararAlEncender: Boolean = true,
    redactor: RedactorDeInforme = RedactorClaude(),
    conversador: ConversadorDeSeri = ConversadorClaude(),
    misiones: EscritorDeMisiones = MisionesClaude(),
    llamadas: InventorDeLlamadas = LlamadasClaude()
) {
    val armador = Armador(almacen, escritor)
    val elevenLabs = VozElevenLabs()

    install(CallLogging)
    install(ContentNegotiation) {
        json(Json {
            prettyPrint = true
            encodeDefaults = true
        })
    }

    routing {
        // Para comprobar rapido que esta encendido
        get("/") {
            call.respondText("Serena: servidor encendido")
        }

        // La app pide aqui la sesion del dia
        get("/api/sesion-de-hoy") {
            val palabras = call.request.queryParameters["palabras"].orEmpty()
                .split(",").map { it.trim() }.filter { it.isNotEmpty() && it.length <= 40 }.distinct().take(5)
            call.respond(armador.sesionDeHoy(palabras = palabras))
        }

        // La app manda aqui la autoevaluacion al terminar la sesion; las reglas ajustan el nivel
        post("/api/resultados") {
            val resultado = runCatching { call.receive<ResultadoDeSesion>() }.getOrNull()
            if (resultado == null) {
                call.respond(HttpStatusCode.BadRequest, "Resultado con formato incorrecto")
                return@post
            }
            call.respond(Niveles.registrar(almacen, resultado))
        }

        // La app manda los numeros medidos en el video; Seri (Claude) escribe lo que noto
        post("/api/informe") {
            val pedido = runCatching { call.receive<PedidoDeInforme>() }.getOrNull()
            if (pedido == null) {
                call.respond(HttpStatusCode.BadRequest, "Informe con formato incorrecto")
                return@post
            }
            val texto = withContext(Dispatchers.IO) { redactor.redactar(pedido) }
            if (texto == null) call.respond(HttpStatusCode.ServiceUnavailable, "Claude no esta disponible")
            else call.respond(texto)
        }

        // Conversar: Seri contesta lo que dijiste y hace otra pregunta
        post("/api/conversar") {
            val pedido = runCatching { call.receive<PedidoDeConversacion>() }.getOrNull()
            if (pedido == null) {
                call.respond(HttpStatusCode.BadRequest, "Conversacion con formato incorrecto")
                return@post
            }
            val respuesta = withContext(Dispatchers.IO) { conversador.responder(pedido.copy(nivel = almacen.nivel(TipoEjercicio.HABLA_ESPONTANEA))) }
            if (respuesta == null) call.respond(HttpStatusCode.ServiceUnavailable, "Claude no esta disponible")
            else call.respond(respuesta)
        }

        // Llamada simulada: Claude inventa una llamada nueva (lugar, personaje, datos y un giro), distinta cada vez
        post("/api/llamada") {
            val pedido = runCatching { call.receive<PedidoDeLlamada>() }.getOrNull() ?: PedidoDeLlamada()
            val l = withContext(Dispatchers.IO) { llamadas.inventar(pedido) }
            if (l == null) call.respond(HttpStatusCode.ServiceUnavailable, "Claude no esta disponible")
            else call.respond(l)
        }

        // Misión de hoy: Claude la escribe con el nivel, la meta y las palabras difíciles
        post("/api/mision") {
            val pedido = runCatching { call.receive<PedidoDeMision>() }.getOrNull()
            if (pedido == null) {
                call.respond(HttpStatusCode.BadRequest, "Pedido de misión con formato incorrecto")
                return@post
            }
            val m = withContext(Dispatchers.IO) { misiones.mision(pedido) }
            if (m == null) call.respond(HttpStatusCode.ServiceUnavailable, "Claude no esta disponible")
            else call.respond(m)
        }

        // Cuéntale a Seri: con lo que contaste, Seri te hace una pregunta
        post("/api/mision/pregunta") {
            val pedido = runCatching { call.receive<PedidoDePregunta>() }.getOrNull()
            if (pedido == null) {
                call.respond(HttpStatusCode.BadRequest, "Pedido con formato incorrecto")
                return@post
            }
            val q = withContext(Dispatchers.IO) { misiones.pregunta(pedido) }
            if (q == null) call.respond(HttpStatusCode.ServiceUnavailable, "Claude no esta disponible")
            else call.respond(q)
        }

        // Voz de Seri: devuelve el audio (WAV) hecho con ElevenLabs.
        // Si no se puede responde 503 y la app muestra escrito lo que diría Seri (ya no hay voz del teléfono). X-Voz-Aviso: "cuota" = se acabó la cuota del mes; "ahorro" = hoy ya se gastó lo que toca por día en Conversar (solo esta frase sale escrita).
        post("/api/voz") {
            val pedido = runCatching { call.receive<PedidoDeVoz>() }.getOrNull()
            if (pedido == null || pedido.texto.isBlank()) {
                call.respond(HttpStatusCode.BadRequest, "Falta el texto")
                return@post
            }
            val audio = withContext(Dispatchers.IO) { Voz.responder(pedido, elevenLabs) }
            if (audio != null) call.respondBytes(audio, ContentType("audio", "wav"))
            else {
                val aviso = when {
                    !elevenLabs.activa -> "sin-clave"
                    elevenLabs.sinCuota() -> "cuota"
                    elevenLabs.enAhorro(pedido.pantalla) -> "ahorro"
                    else -> "error"
                }
                call.response.headers.append("X-Voz-Aviso", aviso)
                call.response.headers.append("X-Voz-Reinicio", elevenLabs.reinicio().toString())
                call.respond(HttpStatusCode.ServiceUnavailable, "ElevenLabs no pudo ($aviso)")
            }
        }

        // ElevenLabs: cuánto va de la cuota del mes y las voces de tu cuenta (Configuración > Voz de Seri)
        get("/api/voz/elevenlabs") {
            call.respond(withContext(Dispatchers.IO) { elevenLabs.estado() })
        }

        // Para ver tus niveles en el navegador
        get("/api/niveles") {
            call.respond(Niveles.conNivel.associateWith { almacen.nivel(it) })
        }
    }

    // Escribe la sesion de hoy apenas enciende, asi el telefono no espera a Claude
    if (prepararAlEncender) {
        launch(Dispatchers.IO) { armador.sesionDeHoy() }
        println(
            if (elevenLabs.activa) "Voz de Seri: ElevenLabs listo (clave encontrada)."
            else "Voz de Seri: falta ELEVENLABS_API_KEY. Seri no podrá hablar (la app muestra el texto)."
        )
    }
}
