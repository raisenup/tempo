package com.raisen.tempo.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.raisen.tempo.data.local.entity.CategoryPresetEntity
import com.raisen.tempo.data.local.entity.SessionSettingsEntity
import com.raisen.tempo.data.local.entity.TaskEntity
import com.raisen.tempo.data.local.entity.TimeSegmentEntity
import com.raisen.tempo.domain.model.CategoryCatalog

@Database(
    entities = [
        TaskEntity::class,
        TimeSegmentEntity::class,
        SessionSettingsEntity::class,
        CategoryPresetEntity::class
    ],
    version = 7,
    exportSchema = false
)
abstract class TempoDatabase : RoomDatabase() {
    abstract fun tempoDao(): TempoDao

    companion object {
        const val DATABASE_NAME = "tempo.db"

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `daily_reviews` (
                        `id` TEXT NOT NULL,
                        `archivedAtMillis` INTEGER NOT NULL,
                        `reflection` TEXT NOT NULL,
                        `totalPlannedMillis` INTEGER NOT NULL,
                        `completedPlannedMillis` INTEGER NOT NULL,
                        `totalFocusMillis` INTEGER NOT NULL,
                        `totalIdleMillis` INTEGER NOT NULL,
                        `totalLagMillis` INTEGER NOT NULL,
                        `totalLeadMillis` INTEGER NOT NULL,
                        `completedTasksCount` INTEGER NOT NULL,
                        `totalTasksCount` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `archived_tasks` (
                        `reviewId` TEXT NOT NULL,
                        `taskId` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `position` INTEGER NOT NULL,
                        `expectedDurationMillis` INTEGER NOT NULL,
                        `actualFocusMillis` INTEGER NOT NULL,
                        `lagMillis` INTEGER NOT NULL,
                        `leadMillis` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        PRIMARY KEY(`reviewId`, `taskId`),
                        FOREIGN KEY(`reviewId`) REFERENCES `daily_reviews`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_archived_tasks_reviewId` ON `archived_tasks` (`reviewId`)"
                )
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `session_settings` ADD COLUMN `useArrowReorderControls` INTEGER NOT NULL DEFAULT 0"
                )
            }
        }

        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `category_presets` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `colorArgb` INTEGER NOT NULL,
                        `position` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                seedDefaultCategories(db)
            }
        }

        val MIGRATION_4_5: Migration = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `tasks` ADD COLUMN `scheduledStartMillis` INTEGER")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `session_settings_new` (
                        `id` INTEGER NOT NULL,
                        `autoStartNextTrack` INTEGER NOT NULL,
                        `lastSelectedCategory` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `session_settings_new` (`id`, `autoStartNextTrack`, `lastSelectedCategory`)
                    SELECT `id`, `autoStartNextTrack`, `lastSelectedCategory` FROM `session_settings`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `session_settings`")
                db.execSQL("ALTER TABLE `session_settings_new` RENAME TO `session_settings`")
            }
        }

        val MIGRATION_5_6: Migration = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `session_settings` ADD COLUMN `themeMode` TEXT NOT NULL DEFAULT 'DARK'"
                )
                db.execSQL(
                    "ALTER TABLE `session_settings` ADD COLUMN `highContrast` INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE `session_settings` ADD COLUMN `vinylColorArgb` INTEGER"
                )
            }
        }

        val MIGRATION_6_7: Migration = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS `archived_tasks`")
                db.execSQL("DROP TABLE IF EXISTS `daily_reviews`")
            }
        }

        val SEED_CALLBACK: Callback = object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                seedDefaultCategories(db)
            }
        }

        private fun seedDefaultCategories(db: SupportSQLiteDatabase) {
            CategoryCatalog.defaultPresets.forEach { preset ->
                db.execSQL(
                    "INSERT OR IGNORE INTO `category_presets` (`id`, `name`, `colorArgb`, `position`) VALUES (?, ?, ?, ?)",
                    arrayOf<Any>(preset.id, preset.name, preset.colorArgb, preset.position)
                )
            }
        }
    }
}
