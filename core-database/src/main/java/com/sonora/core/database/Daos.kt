package com.sonora.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface InstrumentProfileDao {
  @Query("SELECT * FROM instrument_profiles ORDER BY isDefault DESC, updatedAtMs DESC")
  fun observeAll(): Flow<List<InstrumentProfileEntity>>

  @Query("SELECT * FROM instrument_profiles ORDER BY isDefault DESC, updatedAtMs DESC")
  suspend fun getAllOnce(): List<InstrumentProfileEntity>

  @Query("SELECT COUNT(*) FROM instrument_profiles")
  suspend fun count(): Int

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entity: InstrumentProfileEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(entities: List<InstrumentProfileEntity>)

  @Query("UPDATE instrument_profiles SET isDefault = 0")
  suspend fun clearDefaultFlag()

  @Query("UPDATE instrument_profiles SET isDefault = 1 WHERE id = :id")
  suspend fun markDefault(id: String)

  @Query("DELETE FROM instrument_profiles WHERE id = :id")
  suspend fun deleteById(id: String)
}

@Dao
interface TranscriptionSessionDao {
  @Query("SELECT * FROM transcription_sessions ORDER BY updatedAtMs DESC")
  fun observeAll(): Flow<List<TranscriptionSessionEntity>>

  @Query("SELECT * FROM transcription_sessions ORDER BY updatedAtMs DESC")
  suspend fun getAllOnce(): List<TranscriptionSessionEntity>

  @Query("SELECT * FROM transcription_sessions WHERE id = :id LIMIT 1")
  suspend fun getById(id: String): TranscriptionSessionEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entity: TranscriptionSessionEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(entities: List<TranscriptionSessionEntity>)

  @Query("UPDATE transcription_sessions SET isFavorite = :favorite, updatedAtMs = :updatedAtMs WHERE id = :id")
  suspend fun setFavorite(id: String, favorite: Boolean, updatedAtMs: Long)

  @Query("DELETE FROM transcription_sessions WHERE id = :id")
  suspend fun deleteById(id: String)
}

@Dao
interface FavoriteSnippetDao {
  @Query("SELECT * FROM favorite_snippets ORDER BY isPinned DESC, createdAtMs DESC")
  fun observeAll(): Flow<List<FavoriteSnippetEntity>>

  @Query("SELECT * FROM favorite_snippets ORDER BY isPinned DESC, createdAtMs DESC")
  suspend fun getAllOnce(): List<FavoriteSnippetEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(entity: FavoriteSnippetEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertAll(entities: List<FavoriteSnippetEntity>)

  @Query("DELETE FROM favorite_snippets WHERE id = :id")
  suspend fun deleteById(id: String)
}
