package com.example.serena.data.voice

import org.junit.Assert
import org.junit.Test
import kotlin.math.*
import kotlin.random.Random

private fun assertTrue(c: Boolean, m: String? = null) = Assert.assertTrue(m, c)
private fun assertFalse(c: Boolean, m: String? = null) = Assert.assertFalse(m, c)
private fun assertEquals(e: Int, a: Int, m: String? = null) = Assert.assertEquals(m, e, a)
private fun assertNotNull(a: Any?) = Assert.assertNotNull(a)

private const val SR = 16000

/** Habla sintética: sílabas de ~4.5 por segundo con ruido de fondo, para probar el analizador. */
private class Synth {
    val out = ArrayList<Short>()
    private val rnd = Random(7)
    private var phase = 0.0
    private fun add(v: Double) { out += (v * 32767).toInt().coerceIn(-32768, 32767).toShort() }
    fun silence(sec: Double) { repeat((sec * SR).toInt()) { add(rnd.nextDouble(-1.0, 1.0) * 0.003) } }
    /** Habla con sílabas: cada sílaba dura 0.2 s con 0.03 s de hueco. */
    fun speech(sec: Double, amp: Double = 0.3) {
        val n = (sec * SR).toInt()
        for (i in 0 until n) {
            val t = i.toDouble() / SR
            val inSyl = t % 0.23
            val env = if (inSyl < 0.2) sin(PI * inSyl / 0.2).pow(0.7) else 0.0
            phase += 2 * PI * (130 + 40 * sin(t * 3)) / SR
            val carrier = sin(phase) + 0.5 * sin(2 * phase) + 0.3 * sin(3 * phase)
            add(amp * env * carrier / 1.8 + rnd.nextDouble(-1.0, 1.0) * 0.003)
        }
    }
    /** Ráfagas cortas repetidas: pa-pa-pa. */
    fun burst(count: Int) {
        repeat(count) {
            val n = (0.12 * SR).toInt()
            for (i in 0 until n) { phase += 2 * PI * 140 / SR; add(0.3 * sin(PI * i / n) * (sin(phase) + 0.4 * sin(2 * phase)) / 1.4 + rnd.nextDouble(-1.0, 1.0) * 0.003) }
            silence(0.17)
        }
    }
    /** Un sonido largo y parejo: mmmm. */
    fun hum(sec: Double) {
        val n = (sec * SR).toInt()
        for (i in 0 until n) {
            phase += 2 * PI * 120 / SR
            val e = min(1.0, min(i, n - i) / (0.05 * SR))
            add(0.25 * e * (sin(phase) + 0.5 * sin(2 * phase)) / 1.5 + rnd.nextDouble(-1.0, 1.0) * 0.003)
        }
    }
    fun pcm() = out.toShortArray()
}

class AnalyzerTest {
    @Test fun fluent_speech_has_no_blocks() {
        val s = Synth(); s.silence(1.0); s.speech(10.0); s.silence(0.3); s.speech(8.0); s.silence(1.0)
        val m = SpeechAnalyzer.analyze(s.pcm(), SR)
        println("fluido: $m".take(400))
        assertTrue(m.usable)
        assertEquals(0, m.blocks, "no debería haber bloqueos")
        assertEquals(0, m.repetitions)
        assertTrue(m.syllablesPerSec in 3.5f..5.5f, "sílabas/s=${m.syllablesPerSec}")
    }

    @Test fun long_silence_inside_speech_is_a_block() {
        val s = Synth(); s.silence(1.0); s.speech(8.0); s.silence(1.8); s.speech(8.0); s.silence(1.0)
        val m = SpeechAnalyzer.analyze(s.pcm(), SR)
        println("bloqueo: ${m.events} longest=${m.longestPauseSec}")
        assertEquals(1, m.blocks)
        val e = m.events.first { it.type == VoiceEvent.Type.POSIBLE_BLOQUEO }
        assertTrue(e.startSec in 8.5f..9.8f, "inicio=${e.startSec}")
        assertTrue(m.longestPauseSec in 1.6f..2.0f, "pausa=${m.longestPauseSec}")
        assertTrue(m.blocksPerMin > 3f)
    }

    @Test fun silence_at_start_and_end_does_not_count() {
        val s = Synth(); s.silence(6.0); s.speech(15.0); s.silence(7.0)
        val m = SpeechAnalyzer.analyze(s.pcm(), SR)
        assertEquals(0, m.blocks)
        assertTrue(m.longestPauseSec < 0.5f)
    }

    @Test fun repeated_bursts_are_detected() {
        val s = Synth(); s.silence(1.0); s.speech(6.0); s.silence(0.3); s.burst(5); s.silence(0.2); s.speech(8.0); s.silence(1.0)
        val m = SpeechAnalyzer.analyze(s.pcm(), SR)
        println("repetición: ${m.events}")
        assertTrue(m.repetitions >= 1, "repeticiones=${m.repetitions}")
    }

    @Test fun long_flat_sound_is_a_prolongation() {
        val s = Synth(); s.silence(1.0); s.speech(6.0); s.silence(0.2); s.hum(1.6); s.silence(0.2); s.speech(8.0); s.silence(1.0)
        val m = SpeechAnalyzer.analyze(s.pcm(), SR)
        println("alargamiento: ${m.events}")
        assertTrue(m.prolongations >= 1)
    }

    @Test fun noise_only_is_not_usable() {
        val s = Synth(); s.silence(20.0)
        val m = SpeechAnalyzer.analyze(s.pcm(), SR)
        assertFalse(m.usable)
        assertNotNull(m.note)
    }

    @Test fun same_voice_two_volumes_gives_same_result() {
        val a = Synth(); a.silence(1.0); a.speech(8.0, 0.4); a.silence(1.5); a.speech(8.0, 0.4); a.silence(1.0)
        val b = Synth(); b.silence(1.0); b.speech(8.0, 0.12); b.silence(1.5); b.speech(8.0, 0.12); b.silence(1.0)
        val ma = SpeechAnalyzer.analyze(a.pcm(), SR); val mb = SpeechAnalyzer.analyze(b.pcm(), SR)
        assertEquals(ma.blocks, mb.blocks)
        assertTrue(abs(ma.syllablesPerSec - mb.syllablesPerSec) < 0.6f)
    }
}
