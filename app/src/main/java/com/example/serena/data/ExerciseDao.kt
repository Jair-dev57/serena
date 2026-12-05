package com.example.serena.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query

@Dao
interface ExerciseDao {
    @Query("SELECT * FROM exercises ORDER BY id")
    suspend fun getAllExercises(): List<ExerciseEntity>

    @Insert
    suspend fun insertAll(exercises: List<ExerciseEntity>)

    @Query("SELECT COUNT(*) FROM exercises")
    suspend fun countExercises(): Int

    @Query("SELECT COUNT(*) FROM exercises WHERE shortName = :shortName")
    suspend fun countByShortName(shortName: String): Int

    @Query("UPDATE exercises SET name = :name, description = :description, durationMinutes = :minutes WHERE shortName = :shortName")
    suspend fun updateInfo(shortName: String, name: String, description: String, minutes: Int)
}