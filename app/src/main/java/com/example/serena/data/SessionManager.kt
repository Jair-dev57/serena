package com.example.serena.data

import android.content.Context

/** Guarda en el telefono que usuario tiene la sesion abierta. */
class SessionManager(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("serena_session", Context.MODE_PRIVATE)

    fun currentUserId(): Long? = prefs.getLong(KEY_USER_ID, -1L).takeIf { it > 0 }

    fun login(userId: Long) {
        prefs.edit().putLong(KEY_USER_ID, userId).apply()
    }

    fun logout() {
        prefs.edit().remove(KEY_USER_ID).apply()
    }

    private companion object {
        const val KEY_USER_ID = "user_id"
    }
}
