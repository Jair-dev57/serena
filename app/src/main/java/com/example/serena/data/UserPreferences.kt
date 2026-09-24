package com.example.serena.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "user_preferences")
data class UserPreferencesEntity(
    @PrimaryKey val id: Int = 1,
    val dailyGoal: Int = 15,
    val remindersEnabled: Boolean = true,
    val soundsEnabled: Boolean = true,
    val shareTherapist: Boolean = false,
    val darkModeEnabled: Boolean = true,
    @ColumnInfo(defaultValue = "1") val dailyTipsEnabled: Boolean = true,
    @ColumnInfo(defaultValue = "20") val reminderHour: Int = 20,
    @ColumnInfo(defaultValue = "0") val reminderMinute: Int = 0,
    @ColumnInfo(defaultValue = "8") val tipHour: Int = 8,
    @ColumnInfo(defaultValue = "0") val tipMinute: Int = 0
)
