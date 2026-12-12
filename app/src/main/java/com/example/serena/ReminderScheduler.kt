package com.example.serena

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.example.serena.data.AppDatabase
import com.example.serena.data.PracticeSessionEntity
import java.util.Calendar

object ReminderScheduler {

    private const val REQUEST_CODE = 100
    private const val PREFS = "serena_recordatorio"

    /** Días en que quiere el aviso (Calendar.SUNDAY=1 ... SATURDAY=7). Por defecto, todos. */
    val ALL_DAYS = (1..7).toSet()

    fun days(context: Context): Set<Int> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getStringSet("dias", null)?.mapNotNull { it.toIntOrNull() }?.toSet() ?: ALL_DAYS

    fun setDays(context: Context, days: Set<Int>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putStringSet("dias", days.map { it.toString() }.toSet()).apply()
    }

    private fun hasPracticedToday(sessions: List<PracticeSessionEntity>): Boolean {
        val today = Calendar.getInstance()
        today.set(Calendar.HOUR_OF_DAY, 0)
        today.set(Calendar.MINUTE, 0)
        today.set(Calendar.SECOND, 0)
        today.set(Calendar.MILLISECOND, 0)
        val todayStart = today.timeInMillis
        val todayEnd = todayStart + 24 * 60 * 60 * 1000L

        return sessions.any { it.completedAt in todayStart until todayEnd }
    }

    private fun pendingIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST_CODE,
        Intent(context, ReminderReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    /** Si no se pasa hora, usa la que el usuario guardo en Perfil. Si ya practico hoy, avisa manana. */
    suspend fun scheduleNext(context: Context, hour: Int? = null, minute: Int? = null) {
        val db = AppDatabase.getInstance(context)
        val sessions = db.practiceSessionDao().getAll()
        val prefs = db.userPreferencesDao().get()
        val targetHour = hour ?: prefs?.reminderHour ?: 20
        val targetMinute = minute ?: prefs?.reminderMinute ?: 0

        val chosen = days(context)
        if (chosen.isEmpty()) { cancel(context); return }
        // Si ya practicó hoy no se avisa hoy; luego se salta a uno de los días elegidos
        val target = Calendar.getInstance().apply {
            timeInMillis = AlarmHelper.nextTime(targetHour, targetMinute, skipToday = hasPracticedToday(sessions))
        }
        repeat(7) { if (target.get(Calendar.DAY_OF_WEEK) !in chosen) target.add(Calendar.DAY_OF_YEAR, 1) }
        AlarmHelper.set(context, target.timeInMillis, pendingIntent(context))
    }

    /** Formato 12 h en espanol, ej. "8:00 p. m." */
    fun formatTime(hour: Int, minute: Int): String {
        val hour12 = if (hour % 12 == 0) 12 else hour % 12
        val period = if (hour < 12) "a. m." else "p. m."
        return String.format(java.util.Locale.US, "%d:%02d %s", hour12, minute, period)
    }

    fun cancel(context: Context) {
        AlarmHelper.cancel(context, pendingIntent(context))
    }
}
