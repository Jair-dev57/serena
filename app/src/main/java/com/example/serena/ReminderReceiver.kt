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
import com.example.serena.data.ProgressCalculator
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
                // El mensaje depende de cuántos días lleva Seri sin que practiques
                val sessions = AppDatabase.getInstance(context).practiceSessionDao().getAll()
                val (title, text) = messageFor(ProgressCalculator.seriGrowth(sessions).daysSinceLast)
                showNotification(context, title, text)
                // Deja programado el recordatorio del dia siguiente
                ReminderScheduler.scheduleNext(context)
            } finally {
                pending.finish()
            }
        }
    }

    /** Avisos de Seri: más urgentes mientras más días pasan sin practicar. */
    private fun messageFor(daysSince: Int?): Pair<String, String> = when {
        daysSince == null || daysSince <= 2 -> "Hora de practicar" to "Seri te espera: 5 minutos y sigue creciendo."
        daysSince <= 4 -> "Seri te extraña" to "Llevas $daysSince días sin practicar. 5 minutos y vuelve a estar fuerte."
        daysSince <= 8 -> "Seri se está debilitando" to "$daysSince días sin practicar. Si llegan a 10, se queda dormido."
        daysSince == 9 -> "Mañana Seri se queda dormido" to "Practica hoy para que no vuelva a ser Brote."
        else -> "Seri está dormido" to "Despiértalo con una práctica corta."
    }

    private fun showNotification(context: Context, title: String, text: String) {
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

        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        notificationManager.notify(1, notification)
    }
}
