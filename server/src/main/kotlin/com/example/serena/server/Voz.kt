package com.example.serena.server

import kotlinx.serialization.Serializable

/**
 * Lo que pide la app: el texto que dice Seri, con qué voz y a qué velocidad.
 * [voz] es "auto" (la voz por defecto de tu cuenta de ElevenLabs) o "el:" + id de una voz de tu cuenta.
 */
@Serializable
data class PedidoDeVoz(
    val texto: String,
    val voz: String = "auto",
    val velocidad: Double = 0.9,
    /** Qué pantalla de la app habla (para contar en qué se va la cuota). */
    val pantalla: String = "Otro"
)

/**
 * La voz de Seri: solo ElevenLabs.
 * Si no hay clave, se acabó la cuota o ElevenLabs falla, devuelve null y la app muestra el texto escrito
 * (y te avisa si fue por la cuota).
 */
object Voz {
    fun responder(pedido: PedidoDeVoz, elevenLabs: VozElevenLabs): ByteArray? {
        if (!elevenLabs.activa) return null
        val id = if (pedido.voz.startsWith("el:")) VozElevenLabs.vozVigente(pedido.voz.removePrefix("el:")) else elevenLabs.vozPorDefecto()
        return id?.let { elevenLabs.hablar(it, pedido.texto.take(1000), pedido.velocidad, pedido.pantalla.take(40).ifBlank { "Otro" }) }
    }
}
