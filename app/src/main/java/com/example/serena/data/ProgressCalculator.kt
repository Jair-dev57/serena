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

    /** Día de práctica en que empieza cada etapa de Seri (Huevo, Grieta, Bebé, Creciendo, Fuerte, Súper, Legendario). */
    val SERI_STAGE_DAYS = intArrayOf(0, 2, 3, 5, 15, 30, 50)
    private const val SERI_GROWING = 3   // índice de Creciendo: desde aquí faltar ya debilita a Seri

    private fun stageIndex(days: Int): Int = SERI_STAGE_DAYS.indices.last { days >= SERI_STAGE_DAYS[it] }

    /**
     * Cómo está Seri hoy.
     * @param days días de práctica que cuentan para su etapa (todos desde el inicio, menos lo que perdió al desarmarse)
     * @param daysSinceLast días desde la última práctica (0 = hoy; null = nunca ha practicado)
     * @param missed días seguidos SIN practicar (ya terminados) desde que Seri empezó a crecer; 7 = muerto
     * @param dead Seri murió (7 días sin practicar); al practicar, Vigía lo revive en la etapa que tenía
     */
    data class SeriGrowth(val days: Int, val daysSinceLast: Int?, val missed: Int = 0, val dead: Boolean = false)

    /**
     * Recorre día por día desde la primera práctica:
     * - día con práctica: +1 día (y si estaba muerto, revive; si estaba débil, se recupera)
     * - día sin práctica (ya terminado, no cuenta hoy): mientras nace no pasa nada; desde Creciendo
     *   se debilita, los días 3 y 5 seguidos pierde una etapa (nunca baja de bebé) y el día 7 muere.
     */
    fun seriGrowth(sessions: List<PracticeSessionEntity>, now: Long = System.currentTimeMillis()): SeriGrowth {
        val dayMs = 24L * 60 * 60 * 1000
        val practiced = sessions.map { startOfDay(it.completedAt) }.toSet()
        if (practiced.isEmpty()) return SeriGrowth(0, null)
        val today = startOfDay(now)
        var days = 0
        var missed = 0
        var dead = false
        var grown = false
        val cal = Calendar.getInstance()
        cal.timeInMillis = practiced.min()
        var guard = 0
        while (guard++ < 5000) {
            val day = startOfDay(cal.timeInMillis)
            if (day > today) break
            if (day in practiced) {
                days++; missed = 0; dead = false
            } else if (day < today && grown && !dead) {
                missed++
                if (missed == 3 || missed == 5) {
                    val i = stageIndex(days)
                    if (i > 2) days = SERI_STAGE_DAYS[i - 1]
                }
                if (missed >= 7) dead = true
            }
            if (stageIndex(days) >= SERI_GROWING) grown = true
            cal.add(Calendar.DAY_OF_MONTH, 1)
        }
        val since = Math.round((today - practiced.max()).toDouble() / dayMs).toInt()
        return SeriGrowth(days, since, missed, dead)
    }

    private fun monthKey(millis: Long): Int {
        val cal = Calendar.getInstance()
        cal.timeInMillis = millis
        return cal.get(Calendar.YEAR) * 12 + cal.get(Calendar.MONTH)
    }
}
