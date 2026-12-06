package com.sonora.core.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "instrument_profiles")
data class InstrumentProfileEntity(
  @PrimaryKey val id: String,
  val name: String,
  val instrumentType: String,
  val stringCount: Int,
  val tuningMidiJson: String,
  val tuningName: String,
  val notationMode: String,
  val playingPosition: String,
  val difficulty: String,
  val maxFret: Int,
  val sampleRateHz: Int,
  val noiseGateDb: Float,
  val midiChannel: Int,
  val midiProgram: Int,
  val effectsPreset: String,
  val showChordDiagrams: Boolean,
  val showNoteNames: Boolean,
  val isDefault: Boolean,
  val isFavorite: Boolean,
  val updatedAtMs: Long,
)

@Entity(tableName = "transcription_sessions")
data class TranscriptionSessionEntity(
  @PrimaryKey val id: String,
  val title: String,
  val artistOrSource: String,
  val tagsJson: String,
  val instrumentProfileId: String,
  val instrumentName: String,
  val tabDocumentJson: String,
  val lyricsTrackJson: String?,
  val audioUriString: String?,
  val localRecordingPath: String?,
  val syncOffsetMs: Long,
  val isFavorite: Boolean,
  val createdAtMs: Long,
  val updatedAtMs: Long,
  val sessionNotes: String = "", // Added in v2 migration
)

@Entity(tableName = "favorite_snippets")
data class FavoriteSnippetEntity(
  @PrimaryKey val id: String,
  val title: String,
  val snippetType: String,
  val summary: String,
  val tabEventJson: String?,
  val chordProgressionJson: String,
  val tagsJson: String,
  val createdAtMs: Long,
  val isPinned: Boolean = false, // Added in v2 migration
)
