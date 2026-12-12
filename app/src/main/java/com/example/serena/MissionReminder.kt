package com.example.serena

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.serena.data.Missions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Aviso de la mañana con la Misión de hoy (por defecto a las 8:00 a. m.).
 * Trae también el consejo del día (antes era un aviso aparte a la misma hora).
 * Se configura en Configuración > Recordatorios > En la mañana: activar, hora y días.
 */
object MissionReminder {
    private const val PREFS = "serena_mision_aviso"
    private const val REQUEST_CODE = 300
    val HOURS = listOf(6, 7, 8, 9, 10)

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun enabled(c: Context) = prefs(c).getBoolean("activo", true)
    fun hour(c: Context) = prefs(c).getInt("hora", 8)
    fun minute(c: Context) = prefs(c).getInt("minuto", 0)

    /** Días del aviso (Calendar.SUNDAY=1 ... SATURDAY=7). Por defecto, todos. */
    fun days(c: Context): Set<Int> = prefs(c).getStringSet("dias", null)?.mapNotNull { it.toIntOrNull() }?.toSet() ?: (1..7).toSet()

    fun setDays(c: Context, d: Set<Int>) {
        prefs(c).edit().putStringSet("dias", d.map { it.toString() }.toSet()).apply()
        if (enabled(c)) scheduleNext(c)
    }

    fun setEnabled(c: Context, on: Boolean) {
        prefs(c).edit().putBoolean("activo", on).apply()
        if (on) scheduleNext(c) else AlarmHelper.cancel(c, pendingIntent(c))
    }

    fun setTime(c: Context, h: Int, m: Int) {
        prefs(c).edit().putInt("hora", h).putInt("minuto", m).apply()
        if (enabled(c)) scheduleNext(c)
    }

    private fun pendingIntent(c: Context): PendingIntent = PendingIntent.getBroadcast(
        c, REQUEST_CODE, Intent(c, MissionReminderReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    fun scheduleNext(c: Context) {
        if (!enabled(c)) return
        val chosen = days(c)
        if (chosen.isEmpty()) { AlarmHelper.cancel(c, pendingIntent(c)); return }
        val target = java.util.Calendar.getInstance().apply { timeInMillis = AlarmHelper.nextTime(hour(c), minute(c)) }
        repeat(7) { if (target.get(java.util.Calendar.DAY_OF_WEEK) !in chosen) target.add(java.util.Calendar.DAY_OF_YEAR, 1) }
        AlarmHelper.set(c, target.timeInMillis, pendingIntent(c))
    }

    /** La misión y, debajo, el consejo del día (un solo aviso en la mañana). */
    fun show(c: Context, text: String) {
        val tip = com.example.serena.data.DailyTips.forToday()
        val full = "$text\n\nConsejo: ${tip.text}"
        val channelId = "serena_mision"
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(NotificationChannel(channelId, "Misión de hoy", NotificationManager.IMPORTANCE_DEFAULT))
        }
        val open = PendingIntent.getActivity(
            c, 3, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(c, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Misión de hoy")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(full))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(3003, n) }
    }
}

class MissionReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (MissionReminder.enabled(context)) {
                    // Si ya hiciste la misión o descansas hoy, solo llega el consejo
                    val text = if (Missions.status(context).isEmpty()) Missions.todayMission(context).text else "Hoy ya cumpliste o descansas. Bien hecho."
                    MissionReminder.show(context, text)
                }
                MissionReminder.scheduleNext(context)
            } finally {
                pending.finish()
            }
        }
    }
}
