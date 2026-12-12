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

    companion object {
        /** Frases tranquilas: invitan sin culpa ni amenazas. */
        private val calm = listOf(
            "Unos minutos para tu voz" to "Seri te espera cuando quieras.",
            "Respira y practica" to "Cinco minutos bastan hoy.",
            "Tu momento de calma" to "Practica a tu ritmo, sin prisa.",
            "Hola de Seri" to "¿Practicamos un ratito juntos?"
        )

        fun messageFor(daysSince: Int?): Pair<String, String> = when {
            daysSince != null && daysSince >= 3 -> "Seri te guardó un lugar" to "Volver es fácil: empieza con algo corto."
            else -> calm[java.time.LocalDate.now().dayOfYear % calm.size]
        }

        /** Para el botón "Probar" de Configuración: muestra el aviso ya mismo. */
        fun showNow(context: Context) {
            showNotification(context, calm[0].first, calm[0].second)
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
}
