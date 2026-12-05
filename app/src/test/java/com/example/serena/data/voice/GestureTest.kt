package com.example.serena.data.voice

import org.junit.Assert
import org.junit.Test
import kotlin.math.*

private fun assertTrue(c: Boolean, m: String? = null) = Assert.assertTrue(m, c)
private fun assertFalse(c: Boolean, m: String? = null) = Assert.assertFalse(m, c)

class GestureTest {
    private val block = VoiceEvent(VoiceEvent.Type.POSIBLE_BLOQUEO, 20f, 22f)
    private fun metrics() = VoiceMetrics(true, null, 60f, 50f, 90, 4f, 100, 2f, 2f, 0, 0, listOf(block), List(100) { 0f })

    private fun frames(tweak: (Float, FaceFrame) -> FaceFrame): List<FaceFrame> {
        val times = GesturePlan.times(metrics())
        return times.map { t ->
            // Cara tranquila: parpadea una vez cada ~3 s, se mueve poco
            val blink = if ((t * 10).toInt() % 30 == 0) 0.1f else 0.9f
            tweak(t, FaceFrame(t, blink, 0.05f, 0.10f, 0.5f * sin(t), 0.3f * cos(t)))
        }
    }

    @Test fun plan_covers_event_and_baseline() {
        val times = GesturePlan.times(metrics())
        assertTrue(times.any { it in 20f..22f }, "mira durante el bloqueo")
        assertTrue(times.count { it < 18f || it > 24f } >= 30, "mira momentos fluidos")
        assertTrue(times.size < 300, "no pide demasiados fotogramas: ${times.size}")
    }

    @Test fun calm_face_gives_no_tags() {
        val f = frames { _, x -> x }
        val s = GestureAnalyzer.analyze(f, f.size, listOf(block))
        assertTrue(s.usable)
        assertTrue(s.perEvent.single().tags.isEmpty(), "tags=${s.perEvent.single().tags}")
    }

    @Test fun raised_brows_and_blinking_and_head_are_found() {
        val f = frames { t, x -> if (t in 19.8f..22.4f) x.copy(browGap = 0.14f, eyesOpen = if ((t * 10).toInt() % 3 == 0) 0.1f else 0.9f, yaw = 12f * sin(t * 12)) else x }
        val s = GestureAnalyzer.analyze(f, f.size, listOf(block))
        val tags = s.perEvent.single().tags
        println("gestos: $tags")
        assertTrue("Sube las cejas" in tags)
        assertTrue("Parpadea varias veces" in tags)
        assertTrue("Mueve la cabeza" in tags)
    }

    @Test fun open_mouth_without_sound_in_a_block() {
        val f = frames { t, x -> if (t in 19.8f..22.4f) x.copy(mouthGap = 0.12f) else x }
        val tags = GestureAnalyzer.analyze(f, f.size, listOf(block)).perEvent.single().tags
        assertTrue("Abre la boca y no sale sonido" in tags, "tags=$tags")
    }

    @Test fun eyes_closed_hard() {
        val f = frames { t, x -> if (t in 20f..22f) x.copy(eyesOpen = 0.05f) else x }
        assertTrue("Cierra los ojos con fuerza" in GestureAnalyzer.analyze(f, f.size, listOf(block)).perEvent.single().tags)
    }

    @Test fun no_face_is_not_usable() {
        val f = frames { _, x -> x }.take(10)
        val s = GestureAnalyzer.analyze(f, 200, listOf(block))
        assertFalse(s.usable)
    }
}
