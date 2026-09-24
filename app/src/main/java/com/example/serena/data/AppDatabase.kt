package com.example.serena.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ExerciseEntity::class,
        RecordingEntity::class,
        PracticeSessionEntity::class,
        UserPreferencesEntity::class,
        BlockEntryEntity::class,
        UserEntity::class
    ],
    version = 11,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun exerciseDao(): ExerciseDao
    abstract fun recordingDao(): RecordingDao
    abstract fun practiceSessionDao(): PracticeSessionDao
    abstract fun userPreferencesDao(): UserPreferencesDao
    abstract fun blockEntryDao(): BlockEntryDao
    abstract fun userDao(): UserDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        /** Agrega la tabla de usuarios sin borrar los datos que ya existen. */
        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `users` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`firstName` TEXT NOT NULL, " +
                        "`lastName` TEXT NOT NULL, " +
                        "`age` INTEGER NOT NULL, " +
                        "`email` TEXT NOT NULL, " +
                        "`city` TEXT NOT NULL, " +
                        "`country` TEXT NOT NULL, " +
                        "`phone` TEXT NOT NULL, " +
                        "`passwordHash` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_users_email` ON `users` (`email`)")
            }
        }

        /** Interruptor del consejo del dia (activo por defecto). */
        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `user_preferences` ADD COLUMN `dailyTipsEnabled` INTEGER NOT NULL DEFAULT 1")
            }
        }

        /** Hora configurable del recordatorio (por defecto 8:00 p. m.). */
        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `user_preferences` ADD COLUMN `reminderHour` INTEGER NOT NULL DEFAULT 20")
                db.execSQL("ALTER TABLE `user_preferences` ADD COLUMN `reminderMinute` INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** Ruta de la foto de perfil (opcional). */
        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `users` ADD COLUMN `photoPath` TEXT")
            }
        }

        /** Hora de la notificacion del consejo del dia (por defecto 8:00 a. m.). */
        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `user_preferences` ADD COLUMN `tipHour` INTEGER NOT NULL DEFAULT 8")
                db.execSQL("ALTER TABLE `user_preferences` ADD COLUMN `tipMinute` INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "serena.db"
                )
                    .addMigrations(MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11)
                    .fallbackToDestructiveMigration(false)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
