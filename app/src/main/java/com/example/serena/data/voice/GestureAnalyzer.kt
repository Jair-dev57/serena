package com.example.serena.data.voice

import kotlin.math.abs

/** Lo que se midió de la cara en un instante del video (todo relativo al tamaño de la cara). */
data class FaceFrame(
    val t: Float,
    /** 0 = ojos cerrados, 1 = muy abiertos. */
    val eyesOpen: Float,
    /** Separación entre los labios dividida entre el alto de la cara. */
    val mouthGap: Float,
    /** Separación entre ceja y ojo dividida entre el alto de la cara. */
    val browGap: Float,
    val yaw: Float,
    val pitch: Float
)

/** Un gesto visto: en qué zona de la cara y qué tanto (1 = medio, 2 = alto). Sin gesto = normal. */
data class GestureTag(val text: String, val zone: String, val level: Int)

data class EventGestures(val type: VoiceEvent.Type, val startSec: Float, val gestures: List<GestureTag>) {
    val tags: List<String> get() = gestures.map { it.text }
}

data class GestureSummary(
    val usable: Boolean,
    val note: String?,
    /** Qué porcentaje de los instantes pedidos encontró tu cara. */
    val facePercent: Int,
    val perEvent: List<EventGestures>
)

/** Elige en qué instantes del video mirar la cara: alrededor de cada momento marcado y en tramos fluidos como comparación. */
object GesturePlan {
    private const val MAX_EVENTS = 10

    fun times(m: VoiceMetrics): List<Float> {
        val marked = m.events.filter { it.type != VoiceEvent.Type.PAUSA_LARGA }.take(MAX_EVENTS)
        val out = sortedSetOf<Float>()
        marked.forEach { e ->
            var t = maxOf(0f, e.startSec - 0.4f)
            val end = minOf(m.durationSec, minOf(e.endSec, e.startSec + 4f) + 0.4f)
            while (t <= end) { out += round1(t); t += 0.1f }
        }
        // Tramos de 3 s sin ningún momento marcado cerca: así se sabe cómo es tu cara cuando hablas bien
        val span = m.spanSec
        if (span > 8f) {
            val start0 = m.durationSec - span - 0.5f
            var candidate = maxOf(0.5f, start0)
            var chunks = 0
            while (chunks < 3 && candidate + 3f < m.durationSec) {
                val clear = m.events.none { it.endSec > candidate - 1f && it.startSec < candidate + 4f }
                if (clear) {
                    var t = candidate
                    while (t < candidate + 3f) { out += round1(t); t += 0.1f }
                    chunks++
                    candidate += 5f
                } else candidate += 1f
            }
        }
        return out.toList()
    }

    private fun round1(x: Float) = Math.round(x * 10f) / 10f
}

/**
 * Compara tu cara en los momentos marcados con tu cara cuando hablas bien.
 * Solo dice lo que se ve ("sube las cejas", "parpadea varias veces"); no mide tensión directamente.
 */
object GestureAnalyzer {
    private const val CLOSED = 0.4f

    fun analyze(frames: List<FaceFrame>, requested: Int, events: List<VoiceEvent>): GestureSummary {
        val marked = events.filter { it.type != VoiceEvent.Type.PAUSA_LARGA }
        val facePercent = if (requested == 0) 0 else frames.size * 100 / requested
        if (facePercent < 50) {
            return GestureSummary(false, "No pude ver tu cara en suficientes momentos. Graba con la cara de frente y buena luz.", facePercent, emptyList())
        }
        val windows = marked.map { window(it) }
        fun inAnyWindow(t: Float) = windows.any { t >= it.first - 0.5f && t <= it.second + 0.5f }
        val base = frames.filter { !inAnyWindow(it.t) }.sortedBy { it.t }
        if (base.size < 12) {
            return GestureSummary(false, "No tengo suficientes momentos fluidos para comparar.", facePercent, emptyList())
        }
        val baseMouth = median(base.map { it.mouthGap })
        val baseBrow = median(base.map { it.browGap })
        val baseBlink = blinkRate(base)
        val baseHead = headSpeed(base)

        val perEvent = marked.mapIndexed { i, ev ->
            val (from, to) = windows[i]
            val win = frames.filter { it.t in from..to }.sortedBy { it.t }
            val tags = mutableListOf<GestureTag>()
            if (win.size >= 5) {
                val brow = if (baseBrow > 0f) median(win.map { it.browGap }) / baseBrow else 1f
                if (brow > 1.15f) tags += GestureTag("Sube las cejas", "cejas", if (brow > 1.35f) 2 else 1)
                val closedFrac = win.count { it.eyesOpen < CLOSED }.toFloat() / win.size
                if (closedFrac >= 0.4f) tags += GestureTag("Cierra los ojos con fuerza", "ojos", if (closedFrac >= 0.7f) 2 else 1)
                val closures = closures(win)
                val dur = (win.last().t - win.first().t).coerceAtLeast(0.5f)
                if (closures >= 3 && closures / dur > baseBlink * 2f + 0.2f) tags += GestureTag("Parpadea varias veces", "ojos", if (closures >= 5) 2 else 1)
                val mouth = if (baseMouth > 0f) median(win.map { it.mouthGap }) / baseMouth else 1f
                if (ev.type == VoiceEvent.Type.POSIBLE_BLOQUEO && baseMouth > 0f) {
                    if (mouth > 1.4f) tags += GestureTag("Abre la boca y no sale sonido", "labios", if (mouth > 2.0f) 2 else 1)
                    else if (mouth < 0.45f && baseMouth > 0.02f) tags += GestureTag("Aprieta los labios", "labios", if (mouth < 0.25f) 2 else 1)
                }
                val head = headSpeed(win)
                val headLimit = maxOf(8f, baseHead * 2.5f)
                if (head > headLimit) tags += GestureTag("Mueve la cabeza", "cara", if (head > maxOf(16f, baseHead * 4f)) 2 else 1)
            }
            EventGestures(ev.type, ev.startSec, tags)
        }
        return GestureSummary(true, null, facePercent, perEvent)
    }

    private fun window(e: VoiceEvent) = (e.startSec - 0.4f) to (minOf(e.endSec, e.startSec + 4f) + 0.4f)

    private fun median(x: List<Float>): Float = if (x.isEmpty()) 0f else x.sorted()[x.size / 2]

    private fun closures(f: List<FaceFrame>): Int {
        var n = 0
        for (i in 1 until f.size) if (f[i].eyesOpen < CLOSED && f[i - 1].eyesOpen >= CLOSED && f[i].t - f[i - 1].t <= 0.25f) n++
        return n
    }

    /** Cierres de ojos por segundo, solo en tramos seguidos (sin saltos). */
    private fun blinkRate(f: List<FaceFrame>): Float {
        var time = 0f
        for (i in 1 until f.size) if (f[i].t - f[i - 1].t <= 0.25f) time += f[i].t - f[i - 1].t
        return if (time <= 0f) 0f else closures(f) / time
    }

    /** Grados por segundo que se mueve la cabeza. */
    private fun headSpeed(f: List<FaceFrame>): Float {
        var time = 0f; var deg = 0f
        for (i in 1 until f.size) {
            val dt = f[i].t - f[i - 1].t
            if (dt in 0.01f..0.25f) { time += dt; deg += abs(f[i].yaw - f[i - 1].yaw) + abs(f[i].pitch - f[i - 1].pitch) }
        }
        return if (time <= 0f) 0f else deg / time
    }
}
