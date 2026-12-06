package com.sonora.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
  entities = [
    InstrumentProfileEntity::class,
    TranscriptionSessionEntity::class,
    FavoriteSnippetEntity::class,
  ],
  version = 2,
  exportSchema = false,
)
abstract class SonoraDatabase : RoomDatabase() {
  abstract fun instrumentProfileDao(): InstrumentProfileDao
  abstract fun transcriptionSessionDao(): TranscriptionSessionDao
  abstract fun favoriteSnippetDao(): FavoriteSnippetDao

  companion object {
    val MIGRATION_1_2 = object : Migration(1, 2) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE transcription_sessions ADD COLUMN sessionNotes TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE favorite_snippets ADD COLUMN isPinned INTEGER NOT NULL DEFAULT 0")
      }
    }

    @Volatile
    private var INSTANCE: SonoraDatabase? = null

    fun getInstance(context: Context): SonoraDatabase {
      return INSTANCE ?: synchronized(this) {
        INSTANCE ?: Room.databaseBuilder(
          context.applicationContext,
          SonoraDatabase::class.java,
          "sonora.db",
        )
          .addMigrations(MIGRATION_1_2)
          .build()
          .also { INSTANCE = it }
      }
    }
  }
}
