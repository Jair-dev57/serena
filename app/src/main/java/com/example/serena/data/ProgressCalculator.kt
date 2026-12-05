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

    private fun monthKey(millis: Long): Int {
        val cal = Calendar.getInstance()
        cal.timeInMillis = millis
        return cal.get(Calendar.YEAR) * 12 + cal.get(Calendar.MONTH)
    }
}
