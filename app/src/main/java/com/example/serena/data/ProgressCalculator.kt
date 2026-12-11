package com.example.serena.data

import java.util.Calendar

object ProgressCalculator {

    fun startOfDay(timestamp: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = timestamp
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun getStreakDays(sessions: List<PracticeSessionEntity>): Int {
        if (sessions.isEmpty()) return 0
        val practicedDays = sessions.map { startOfDay(it.completedAt) }.toSet()

        var streak = 0
        var currentDay = startOfDay(System.currentTimeMillis())
        val oneDayMillis = 24 * 60 * 60 * 1000L

        while (practicedDays.contains(currentDay)) {
            streak += 1
            currentDay -= oneDayMillis
        }
        return streak
    }

    fun getMinutesThisWeek(sessions: List<PracticeSessionEntity>): Int {
        val cal = Calendar.getInstance()
        cal.set(Calendar.DAY_OF_WEEK, cal.firstDayOfWeek)
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val weekStart = cal.timeInMillis

        return sessions.filter { it.completedAt >= weekStart }.sumOf { it.durationMinutes }
    }

    fun getMinutesPerDayLast7(sessions: List<PracticeSessionEntity>): List<Pair<String, Int>> {
        val dayLabels = listOf("D", "L", "M", "X", "J", "V", "S")
        val result = mutableListOf<Pair<String, Int>>()

        for (i in 6 downTo 0) {
            val cal = Calendar.getInstance()
            cal.add(Calendar.DAY_OF_YEAR, -i)
            val dayStart = startOfDay(cal.timeInMillis)
            val dayEnd = dayStart + 24 * 60 * 60 * 1000L
            val total = sessions.filter { it.completedAt in dayStart until dayEnd }.sumOf { it.durationMinutes }
            val label = dayLabels[cal.get(Calendar.DAY_OF_WEEK) - 1]
            result.add(label to total)
        }
        return result
    }

    /** Practicas con autoevaluacion, las [n] mas recientes, de la mas vieja a la mas nueva. */
    fun getRecentAssessments(sessions: List<PracticeSessionEntity>, n: Int = 12): List<PracticeSessionEntity> =
        sessions.filter { it.severity != null && it.anxiety != null }
            .sortedBy { it.completedAt }
            .takeLast(n)

    /** Promedio de gravedad (0 a 9) de las ultimas [n] autoevaluaciones, o null si no hay. */
    fun getAverageSeverity(sessions: List<PracticeSessionEntity>, n: Int = 7): Double? {
        val values = getRecentAssessments(sessions, n).mapNotNull { it.severity }
        return if (values.isEmpty()) null else values.average()
    }

    /**
     * Compara tus autoevaluaciones de las últimas 2 semanas con las 2 anteriores.
     * Solo cuenta prácticas donde tú calificaste; no mide tu voz.
     */
    data class Trend(
        val severityNow: Double?, val severityBefore: Double?,
        val anxietyNow: Double?, val anxietyBefore: Double?,
        val countNow: Int, val countBefore: Int
    ) {
        /** Hay base suficiente para comparar (al menos 3 autoevaluaciones en cada periodo). */
        val enough: Boolean get() = countNow >= 3 && countBefore >= 3
    }

    fun trend(sessions: List<PracticeSessionEntity>, now: Long = System.currentTimeMillis()): Trend {
        val twoWeeks = 14L * 24 * 60 * 60 * 1000
        val a = sessions.filter { it.severity != null && it.anxiety != null }
        val nowList = a.filter { it.completedAt > now - twoWeeks }
        val beforeList = a.filter { it.completedAt <= now - twoWeeks && it.completedAt > now - 2 * twoWeeks }
        fun avg(l: List<Int>) = if (l.isEmpty()) null else l.average()
        return Trend(
            avg(nowList.mapNotNull { it.severity }), avg(beforeList.mapNotNull { it.severity }),
            avg(nowList.mapNotNull { it.anxiety }), avg(beforeList.mapNotNull { it.anxiety }),
            nowList.size, beforeList.size
        )
    }

    /** Misiones de la vida real de los últimos 30 días: (hechas, las que te salieron "Bien"). */
    fun missionsLast30(entries: List<BlockEntryEntity>, now: Long = System.currentTimeMillis()): Pair<Int, Int> {
        val from = now - 30L * 24 * 60 * 60 * 1000
        val m = entries.filter { it.situation.startsWith("Misión:") && it.createdAt >= from }
        return m.size to m.count { it.intensity == BlockIntensity.LEVE }
    }

    /** Días distintos con práctica en el mes actual (no tienen que ser seguidos). Seri crece con esto. */
    fun daysPracticedThisMonth(sessions: List<PracticeSessionEntity>, now: Long = System.currentTimeMillis()): Int {
        val key = monthKey(now)
        return sessions.map { startOfDay(it.completedAt) }.toSet().count { monthKey(it) == key }
    }

    /** Meses anteriores al actual en los que se practicó al menos [minDays] días (trofeos de Súper Seri). */
    fun superMonths(sessions: List<PracticeSessionEntity>, minDays: Int = 20, now: Long = System.currentTimeMillis()): Int {
        val current = monthKey(now)
        return sessions.map { startOfDay(it.completedAt) }.toSet()
            .groupBy { monthKey(it) }
            .count { (key, days) -> key != current && days.size >= minDays }
    }

    /**
     * Cómo está Seri hoy.
     * @param days días de práctica que cuentan para crecer (este mes, y después del último descanso de 10+ días)
     * @param daysSinceLast días desde la última práctica (0 = hoy; null = nunca ha practicado)
     */
    data class SeriGrowth(val days: Int, val daysSinceLast: Int?)

    fun seriGrowth(sessions: List<PracticeSessionEntity>, now: Long = System.currentTimeMillis()): SeriGrowth {
        val dayMs = 24L * 60 * 60 * 1000
        val days = sessions.map { startOfDay(it.completedAt) }.toSet().sorted()
        if (days.isEmpty()) return SeriGrowth(0, null)
        val today = startOfDay(now)
        val since = Math.round((today - days.last()).toDouble() / dayMs).toInt()
        // 10 días o más sin practicar: Seri se durmió y vuelve a empezar como Brote
        if (since >= 10) return SeriGrowth(0, since)
        var start = 0
        for (i in 1 until days.size) {
            val gap = Math.round((days[i] - days[i - 1]).toDouble() / dayMs).toInt() - 1
            if (gap >= 10) start = i
        }
        val key = monthKey(now)
        val counted = days.drop(start).count { monthKey(it) == key }
        return SeriGrowth(counted, since)
    }

    private fun monthKey(millis: Long): Int {
        val cal = Calendar.getInstance()
        cal.timeInMillis = millis
        return cal.get(Calendar.YEAR) * 12 + cal.get(Calendar.MONTH)
    }
}
