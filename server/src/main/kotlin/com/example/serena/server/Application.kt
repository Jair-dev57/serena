package com.example.serena.server

import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.calllogging.CallLogging
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import kotlinx.serialization.json.Json

/** Puerto del servidor. Se puede cambiar con la variable de entorno PORT. */
private val PUERTO = System.getenv("PORT")?.toIntOrNull() ?: 8080

fun main() {
    // 0.0.0.0 = escucha en toda la red de la casa, para que el telefono pueda conectarse por wifi
    embeddedServer(Netty, port = PUERTO, host = "0.0.0.0", module = Application::serena)
        .start(wait = true)
}

/** Todo lo que hace el servidor. Los tests usan esta misma funcion. */
fun Application.serena() {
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
            call.respond(SesionFija.para())
        }
    }
}
