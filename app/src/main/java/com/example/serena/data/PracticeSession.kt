package com.example.serena.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Una practica terminada.
 *
 * [severity] (tartamudez del dia, 0 a 9) y [anxiety] (ansiedad al hablar, 0 a 10)
 * los pone el usuario en la autoevaluacion. Son null si la salto.
 */
@Entity(tableName = "practice_sessions")
data class PracticeSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val exerciseId: Int,
    val completedAt: Long,
    val durationMinutes: Int,
    val severity: Int? = null,
    val anxiety: Int? = null,
    val note: String? = null
)
