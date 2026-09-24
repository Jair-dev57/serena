package com.example.serena

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.serena.data.AppDatabase
import com.example.serena.data.DailyTips
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = AppDatabase.getInstance(context).userPreferencesDao().get()
                if (prefs?.remindersEnabled == false) return@launch

                showNotification(context, includeTip = prefs?.dailyTipsEnabled ?: true)
                // Deja programado el recordatorio del dia siguiente
                ReminderScheduler.scheduleNext(context)
            } finally {
                pending.finish()
            }
        }
    }

    private fun showNotification(context: Context, includeTip: Boolean) {
        val channelId = "serena_reminders"
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Recordatorios de practica",
                NotificationManager.IMPORTANCE_DEFAULT
            )
            notificationManager.createNotificationChannel(channel)
        }

        val openAppIntent = Intent(context, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            openAppIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val baseText = "Unos minutos de practica hoy te acercan a hablar con mas calma."
        val bigText = if (includeTip) {
            "$baseText\n\nConsejo del dia: ${DailyTips.forToday().text}"
        } else {
            baseText
        }

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Hora de practicar")
            .setContentText(baseText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        notificationManager.notify(1, notification)
    }
}
