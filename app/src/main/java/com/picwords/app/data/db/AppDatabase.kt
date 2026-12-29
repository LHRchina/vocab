package com.picwords.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [DeckEntity::class, CardEntity::class, ReviewLogEntity::class, EpisodeEntity::class, CueEntity::class],
    version = 3,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun deckDao(): DeckDao
    abstract fun cardDao(): CardDao
    abstract fun reviewLogDao(): ReviewLogDao
    abstract fun episodeDao(): EpisodeDao
    abstract fun cueDao(): CueDao

    companion object {
        /** Version 2 added the tables of the listening module. */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `episodes` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`title` TEXT NOT NULL, `series` TEXT NOT NULL, `audio` TEXT NOT NULL, " +
                        "`durationMs` INTEGER NOT NULL, `positionMs` INTEGER NOT NULL, `deckKey` TEXT, " +
                        "`builtinKey` TEXT, `sortKey` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `cues` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`episodeId` INTEGER NOT NULL, `idx` INTEGER NOT NULL, `startMs` INTEGER NOT NULL, " +
                        "`endMs` INTEGER NOT NULL, `speaker` TEXT NOT NULL, `text` TEXT NOT NULL, " +
                        "`translation` TEXT NOT NULL)",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cues_episodeId` ON `cues` (`episodeId`)")
            }
        }

        /** Version 3 noted on each episode the deck that words picked out of it were added to. */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `episodes` ADD COLUMN `deckId` INTEGER")
            }
        }

        fun build(context: Context): AppDatabase = Room.databaseBuilder(
            context.applicationContext,
            AppDatabase::class.java,
            "picwords.db",
        ).addMigrations(MIGRATION_1_2, MIGRATION_2_3).build()
    }
}
