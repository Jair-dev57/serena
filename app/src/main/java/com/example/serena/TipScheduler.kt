package com.example.serena

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.example.serena.data.AppDatabase

object TipScheduler {

    private const val REQUEST_CODE = 101

    private fun pendingIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST_CODE,
        Intent(context, TipReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    /** Si no se pasa hora, usa la que el usuario guardo en Perfil (por defecto 8:00 a. m.). */
    suspend fun scheduleNext(context: Context, hour: Int? = null, minute: Int? = null) {
        val prefs = AppDatabase.getInstance(context).userPreferencesDao().get()
        val targetHour = hour ?: prefs?.tipHour ?: 8
        val targetMinute = minute ?: prefs?.tipMinute ?: 0
        AlarmHelper.set(context, AlarmHelper.nextTime(targetHour, targetMinute), pendingIntent(context))
    }

    fun cancel(context: Context) {
        AlarmHelper.cancel(context, pendingIntent(context))
    }
}
