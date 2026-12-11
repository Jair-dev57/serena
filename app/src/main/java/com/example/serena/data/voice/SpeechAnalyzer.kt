package com.example.serena.data.voice

import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

/** Algo notable en la voz, con el momento exacto (en segundos) del video. */
data class VoiceEvent(val type: Type, val startSec: Float, val endSec: Float) {
    enum class Type { PAUSA_LARGA, POSIBLE_BLOQUEO, REPETICION, ALARGAMIENTO }
    val lengthSec get() = endSec - startSec
}

/** Medidas del audio de un video. Son estimaciones del progreso, no un diagnóstico. */
data class VoiceMetrics(
    val usable: Boolean,
    val note: String?,
    val durationSec: Float,
    /** Tramo entre la primera y la última palabra (sin contar el silencio del inicio y del final). */
    val spanSec: Float,
    val speechPercent: Int,
    val syllablesPerSec: Float,
    val wordsPerMin: Int,
    val longestPauseSec: Float,
    val blocksPerMin: Float,
    val repetitions: Int,
    val prolongations: Int,
    val events: List<VoiceEvent>,
    /** Volumen de 0 a 1 en 100 tramos iguales del video, para dibujar la línea de tiempo. */
    val envelope: List<Float>
) {
    val blocks get() = events.count { it.type == VoiceEvent.Type.POSIBLE_BLOQUEO }
}

/**
 * Mide la voz solo con el sonido: cuánto hablas, las pausas largas (posibles bloqueos),
 * las ráfagas cortas repetidas (posibles repeticiones) y los sonidos muy parejos y largos (alargamientos).
 *
 * Limitación honesta: no entiende palabras. Una pausa larga puede ser un bloqueo o solo pensar;
 * por eso todo se presenta como "posible" y sirve sobre todo para comparar contigo mismo mes a mes.
 */
object SpeechAnalyzer {
    private const val HOP_MS = 10
    const val LONG_PAUSE_SEC = 0.6f
    const val BLOCK_SEC = 1.0f

    fun analyze(samples: ShortArray, sampleRate: Int, minSpanSec: Float = 5f): VoiceMetrics {
        val duration = samples.size / sampleRate.toFloat()
        val hop = sampleRate * HOP_MS / 1000
        val win = hop * 2
        if (hop <= 0 || samples.size < win * 50) return unusable(duration, "El audio es muy corto.")

        // 1. Volumen por tramos de 10 ms, en decibeles
        val n = (samples.size - win) / hop
        val db = FloatArray(n)
        for (i in 0 until n) {
            var sum = 0.0
            val start = i * hop
            for (j in start until start + win) { val v = samples[j] / 32768.0; sum += v * v }
            db[i] = (20 * log10(sqrt(sum / win) + 1e-6)).toFloat()
        }
        val sm = medianFilter(db, 5)

        // 2. Umbral entre el ruido de fondo y tu voz
        val sorted = sm.sortedArray()
        val floor = sorted[(n * 0.10f).toInt()]
        val peak = sorted[(n * 0.95f).toInt()]
        if (peak - floor < 12f) return unusable(duration, "Casi no se oyó tu voz o hay mucho ruido. Graba en un lugar silencioso.")
        val threshold = floor + maxOf(6f, 0.30f * (peak - floor))
        val voiced = BooleanArray(n) { sm[it] > threshold }

        // 3. Limpiar: tapar huecos de menos de 100 ms (consonantes) y quitar chasquidos de menos de 40 ms
        fillGaps(voiced, 10)
        removeBlips(voiced, 4)
        val segs = segments(voiced)
        if (segs.isEmpty()) return unusable(duration, "Casi no se oyó tu voz.")

        val spanStart = segs.first().first
        val spanEnd = segs.last().second
        val spanSec = (spanEnd - spanStart + 1) * HOP_MS / 1000f
        if (spanSec < minSpanSec) return unusable(duration, "Hablaste muy poco tiempo. Intenta hablar al menos 20 segundos.")
        fun sec(frame: Int) = frame * HOP_MS / 1000f

        val events = mutableListOf<VoiceEvent>()
        var longestPause = 0f
        var voicedFrames = 0
        segs.forEach { voicedFrames += it.second - it.first + 1 }

        // 4. Pausas entre segmentos
        for (k in 0 until segs.size - 1) {
            val gapStart = segs[k].second + 1
            val gapEnd = segs[k + 1].first - 1
            val len = (gapEnd - gapStart + 1) * HOP_MS / 1000f
            if (len > longestPause) longestPause = len
            when {
                len >= BLOCK_SEC -> events += VoiceEvent(VoiceEvent.Type.POSIBLE_BLOQUEO, sec(gapStart), sec(gapEnd + 1))
                len >= LONG_PAUSE_SEC -> events += VoiceEvent(VoiceEvent.Type.PAUSA_LARGA, sec(gapStart), sec(gapEnd + 1))
            }
        }

        // 5. Repeticiones: 3 o más ráfagas cortas seguidas, separadas por huecos cortos (pa-pa-papá)
        var k = 0
        var repetitions = 0
        while (k < segs.size) {
            var m = k
            while (m < segs.size && isBurst(segs[m]) && (m == k || gapOk(segs[m - 1], segs[m]))) m++
            if (m - k >= 3) {
                events += VoiceEvent(VoiceEvent.Type.REPETICION, sec(segs[k].first), sec(segs[m - 1].second + 1))
                repetitions++
                k = m
            } else k++
        }

        // 6. Alargamientos: sonido largo y muy parejo (mmmmamá)
        var prolongations = 0
        for (s in segs) {
            val frames = s.second - s.first + 1
            if (frames < 80) continue
            val inner = sm.copyOfRange(s.first + 10, s.second - 9)
            if (inner.isEmpty()) continue
            val mean = inner.average().toFloat()
            var v = 0f
            inner.forEach { v += (it - mean) * (it - mean) }
            val std = sqrt(v / inner.size)
            if (std < 2.5f) {
                events += VoiceEvent(VoiceEvent.Type.ALARGAMIENTO, sec(s.first), sec(s.second + 1))
                prolongations++
            }
        }

        // 7. Velocidad: sílabas = picos del volumen suavizado
        val syll = countSyllables(smooth(sm, 5), voiced, spanStart, spanEnd)
        val syllPerSec = syll / spanSec
        val wordsPerMin = (syllPerSec * 60f / 2.5f).toInt()

        val blocks = events.count { it.type == VoiceEvent.Type.POSIBLE_BLOQUEO }
        val blocksPerMin = blocks / (spanSec / 60f)

        // 8. Línea de tiempo (100 tramos del video completo)
        val env = FloatArray(100)
        for (i in 0 until n) {
            val bin = (i * 100L / n).toInt().coerceIn(0, 99)
            val level = ((sm[i] - floor) / (peak - floor)).coerceIn(0f, 1f)
            if (level > env[bin]) env[bin] = level
        }

        return VoiceMetrics(
            usable = true, note = null,
            durationSec = duration, spanSec = spanSec,
            speechPercent = (voicedFrames * 100 / (spanEnd - spanStart + 1)).coerceIn(0, 100),
            syllablesPerSec = syllPerSec, wordsPerMin = wordsPerMin,
            longestPauseSec = longestPause, blocksPerMin = blocksPerMin,
            repetitions = repetitions, prolongations = prolongations,
            events = events.sortedBy { it.startSec }, envelope = env.toList()
        )
    }

    private fun unusable(duration: Float, note: String) = VoiceMetrics(
        usable = false, note = note, durationSec = duration, spanSec = 0f, speechPercent = 0,
        syllablesPerSec = 0f, wordsPerMin = 0, longestPauseSec = 0f, blocksPerMin = 0f,
        repetitions = 0, prolongations = 0, events = emptyList(), envelope = List(100) { 0f }
    )

    private fun isBurst(s: Pair<Int, Int>) = (s.second - s.first + 1) in 3..22
    private fun gapOk(a: Pair<Int, Int>, b: Pair<Int, Int>) = (b.first - a.second - 1) in 10..30

    private fun medianFilter(x: FloatArray, size: Int): FloatArray {
        val half = size / 2
        return FloatArray(x.size) { i ->
            val from = maxOf(0, i - half); val to = minOf(x.size - 1, i + half)
            x.copyOfRange(from, to + 1).sortedArray()[(to - from + 1) / 2]
        }
    }

    private fun smooth(x: FloatArray, size: Int): FloatArray {
        val half = size / 2
        return FloatArray(x.size) { i ->
            val from = maxOf(0, i - half); val to = minOf(x.size - 1, i + half)
            var s = 0f; for (j in from..to) s += x[j]; s / (to - from + 1)
        }
    }

    /** Tapa huecos de silencio de menos de [maxGap] tramos entre dos tramos con voz. */
    private fun fillGaps(v: BooleanArray, maxGap: Int) {
        var i = 0
        while (i < v.size) {
            if (!v[i]) {
                var j = i
                while (j < v.size && !v[j]) j++
                if (i > 0 && j < v.size && j - i < maxGap) for (k in i until j) v[k] = true
                i = j
            } else i++
        }
    }

    private fun removeBlips(v: BooleanArray, minLen: Int) {
        var i = 0
        while (i < v.size) {
            if (v[i]) {
                var j = i
                while (j < v.size && v[j]) j++
                if (j - i < minLen) for (k in i until j) v[k] = false
                i = j
            } else i++
        }
    }

    private fun segments(v: BooleanArray): List<Pair<Int, Int>> {
        val out = mutableListOf<Pair<Int, Int>>()
        var i = 0
        while (i < v.size) {
            if (v[i]) {
                var j = i
                while (j < v.size && v[j]) j++
                out += i to (j - 1)
                i = j
            } else i++
        }
        return out
    }

    private fun countSyllables(env: FloatArray, voiced: BooleanArray, from: Int, to: Int): Int {
        var count = 0
        var lastPeak = -100
        for (i in maxOf(from, 4)..minOf(to, env.size - 5)) {
            if (!voiced[i]) continue
            val isPeak = (1..4).all { env[i] >= env[i - it] && env[i] > env[i + it] - 0.0001f }
            if (!isPeak) continue
            // El pico debe sobresalir al menos 3 dB del valle anterior
            var valley = env[i]
            for (b in 1..12) { if (i - b >= 0) valley = minOf(valley, env[i - b]) }
            if (env[i] - valley >= 3f && i - lastPeak >= 12) { count++; lastPeak = i }
        }
        return count
    }
}
