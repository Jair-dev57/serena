package com.example.serena

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.os.Build
import com.example.serena.data.AppDatabase
import java.util.Calendar

object AlarmHelper {

    /** Proxima fecha para hora:minuto (hoy si aun no pasa, si no manana). */
    fun nextTime(hour: Int, minute: Int, skipToday: Boolean = false): Long {
        val target = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (skipToday || !target.after(Calendar.getInstance())) {
            target.add(Calendar.DAY_OF_YEAR, 1)
        }
        return target.timeInMillis
    }

    /** Alarma exacta si Android lo permite; si no, una aproximada (unos minutos de margen) en vez de no avisar. */
    fun set(context: Context, triggerAt: Long, pendingIntent: PendingIntent) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
        try {
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            }
        } catch (e: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        }
    }

    fun cancel(context: Context, pendingIntent: PendingIntent) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(pendingIntent)
    }

    /** Vuelve a programar todo lo que el usuario tenga activo (al abrir la app o al reiniciar el telefono). */
    suspend fun rescheduleAll(context: Context) {
        val prefs = AppDatabase.getInstance(context).userPreferencesDao().get()
        if (prefs?.remindersEnabled != false) ReminderScheduler.scheduleNext(context)
        // El consejo del día ahora viene dentro del aviso de la mañana (Misión de hoy)
        TipScheduler.cancel(context)
        MissionReminder.scheduleNext(context)
    }
}
