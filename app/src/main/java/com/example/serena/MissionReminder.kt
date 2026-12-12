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
 * Se activa o apaga en Configuración > Recordatorios. Si ya hiciste la misión o es día de descanso, no avisa.
 */
object MissionReminder {
    private const val PREFS = "serena_mision_aviso"
    private const val REQUEST_CODE = 300
    val HOURS = listOf(6, 7, 8, 9, 10)

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun enabled(c: Context) = prefs(c).getBoolean("activo", true)
    fun hour(c: Context) = prefs(c).getInt("hora", 8)

    fun setEnabled(c: Context, on: Boolean) {
        prefs(c).edit().putBoolean("activo", on).apply()
        if (on) scheduleNext(c) else AlarmHelper.cancel(c, pendingIntent(c))
    }

    fun setHour(c: Context, h: Int) {
        prefs(c).edit().putInt("hora", h).apply()
        if (enabled(c)) scheduleNext(c)
    }

    private fun pendingIntent(c: Context): PendingIntent = PendingIntent.getBroadcast(
        c, REQUEST_CODE, Intent(c, MissionReminderReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    fun scheduleNext(c: Context) {
        if (!enabled(c)) return
        AlarmHelper.set(c, AlarmHelper.nextTime(hour(c), 0), pendingIntent(c))
    }

    fun show(c: Context, text: String) {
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
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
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
                if (MissionReminder.enabled(context) && Missions.status(context).isEmpty()) {
                    val m = Missions.todayMission(context)
                    MissionReminder.show(context, m.text)
                }
                MissionReminder.scheduleNext(context)
            } finally {
                pending.finish()
            }
        }
    }
}
