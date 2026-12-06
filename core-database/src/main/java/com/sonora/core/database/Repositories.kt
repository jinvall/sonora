package com.sonora.core.database

import com.sonora.core.models.BuiltInTunings
import com.sonora.core.models.DifficultyLevel
import com.sonora.core.models.EffectsPreset
import com.sonora.core.models.FavoriteSnippet
import com.sonora.core.models.InstrumentProfile
import com.sonora.core.models.InstrumentType
import com.sonora.core.models.LyricsTrack
import com.sonora.core.models.NotationMode
import com.sonora.core.models.PlayingPosition
import com.sonora.core.models.SnippetType
import com.sonora.core.models.TabDocument
import com.sonora.core.models.TranscriptionSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

private val dbJson = Json {
  ignoreUnknownKeys = true
  encodeDefaults = true
}

class InstrumentProfileRepository(private val dao: InstrumentProfileDao) {

  val profiles: Flow<List<InstrumentProfile>> =
    dao.observeAll().map { rows -> rows.map { it.toDomain() } }

  suspend fun ensureSeeded() {
    if (dao.count() == 0) {
      val defaults = BuiltInTunings.defaultProfiles()
      dao.upsertAll(defaults.map { it.toEntity() })
    }
  }

  suspend fun saveProfile(profile: InstrumentProfile) {
    if (profile.isDefault) {
      dao.clearDefaultFlag()
    }
    dao.upsert(profile.copy(updatedAtMs = System.currentTimeMillis()).toEntity())
  }

  suspend fun duplicateProfile(source: InstrumentProfile): InstrumentProfile {
    val copy = source.copy(
      id = UUID.randomUUID().toString(),
      name = "${source.name} (Copy)",
      isDefault = false,
      updatedAtMs = System.currentTimeMillis(),
    )
    dao.upsert(copy.toEntity())
    return copy
  }

  suspend fun setDefaultProfile(id: String) {
    dao.clearDefaultFlag()
    dao.markDefault(id)
  }

  suspend fun deleteProfile(id: String) {
    val all = dao.getAllOnce()
    if (all.size <= 1) return // Always preserve at least one active profile
    val target = all.firstOrNull { it.id == id }
    dao.deleteById(id)
    if (target?.isDefault == true) {
      val fallback = all.firstOrNull { it.id != id }
      if (fallback != null) {
        dao.markDefault(fallback.id)
      }
    }
  }

  suspend fun getAllOnce(): List<InstrumentProfile> = dao.getAllOnce().map { it.toDomain() }
}

class MusicLibraryRepository(
  private val sessionDao: TranscriptionSessionDao,
  private val snippetDao: FavoriteSnippetDao,
) {
  val sessions: Flow<List<TranscriptionSession>> =
    sessionDao.observeAll().map { rows -> rows.map { it.toDomain() } }

  val snippets: Flow<List<FavoriteSnippet>> =
    snippetDao.observeAll().map { rows -> rows.map { it.toDomain() } }

  suspend fun saveSession(session: TranscriptionSession) {
    sessionDao.upsert(session.copy(updatedAtMs = System.currentTimeMillis()).toEntity())
  }

  suspend fun toggleSessionFavorite(id: String, isFavorite: Boolean) {
    sessionDao.setFavorite(id, isFavorite, System.currentTimeMillis())
  }

  suspend fun deleteSession(session: TranscriptionSession, deleteAudioRecordingFile: Boolean = true) {
    sessionDao.deleteById(session.id)
    if (deleteAudioRecordingFile && !session.localRecordingPath.isNullOrBlank()) {
      runCatching {
        val file = File(session.localRecordingPath!!)
        if (file.exists()) file.delete()
      }
    }
  }

  suspend fun saveSnippet(snippet: FavoriteSnippet) {
    snippetDao.upsert(snippet.toEntity())
  }

  suspend fun deleteSnippet(id: String) {
    snippetDao.deleteById(id)
  }

  suspend fun getAllSessionsOnce(): List<TranscriptionSession> = sessionDao.getAllOnce().map { it.toDomain() }
  suspend fun getAllSnippetsOnce(): List<FavoriteSnippet> = snippetDao.getAllOnce().map { it.toDomain() }
}

internal fun InstrumentProfile.toEntity() = InstrumentProfileEntity(
  id = id,
  name = name,
  instrumentType = instrumentType.name,
  stringCount = stringCount,
  tuningMidiJson = dbJson.encodeToString(tuningMidiNotes),
  tuningName = tuningName,
  notationMode = notationMode.name,
  playingPosition = playingPosition.name,
  difficulty = difficulty.name,
  maxFret = maxFret,
  sampleRateHz = sampleRateHz,
  noiseGateDb = noiseGateDb,
  midiChannel = midiChannel,
  midiProgram = midiProgram,
  effectsPreset = effectsPreset.name,
  showChordDiagrams = showChordDiagrams,
  showNoteNames = showNoteNames,
  isDefault = isDefault,
  isFavorite = isFavorite,
  updatedAtMs = updatedAtMs,
)

internal fun InstrumentProfileEntity.toDomain() = InstrumentProfile(
  id = id,
  name = name,
  instrumentType = runCatching { InstrumentType.valueOf(instrumentType) }.getOrDefault(InstrumentType.GUITAR_6),
  stringCount = stringCount,
  tuningMidiNotes = runCatching { dbJson.decodeFromString<List<Int>>(tuningMidiJson) }.getOrDefault(listOf(40, 45, 50, 55, 59, 64)),
  tuningName = tuningName,
  notationMode = runCatching { NotationMode.valueOf(notationMode) }.getOrDefault(NotationMode.COMBINED),
  playingPosition = runCatching { PlayingPosition.valueOf(playingPosition) }.getOrDefault(PlayingPosition.OPEN),
  difficulty = runCatching { DifficultyLevel.valueOf(difficulty) }.getOrDefault(DifficultyLevel.INTERMEDIATE),
  maxFret = maxFret,
  sampleRateHz = sampleRateHz,
  noiseGateDb = noiseGateDb,
  midiChannel = midiChannel,
  midiProgram = midiProgram,
  effectsPreset = runCatching { EffectsPreset.valueOf(effectsPreset) }.getOrDefault(EffectsPreset.CLEAN),
  showChordDiagrams = showChordDiagrams,
  showNoteNames = showNoteNames,
  isDefault = isDefault,
  isFavorite = isFavorite,
  updatedAtMs = updatedAtMs,
)

internal fun TranscriptionSession.toEntity() = TranscriptionSessionEntity(
  id = id,
  title = title,
  artistOrSource = artistOrSource,
  tagsJson = dbJson.encodeToString(tags),
  instrumentProfileId = instrumentProfileId,
  instrumentName = instrumentName,
  tabDocumentJson = dbJson.encodeToString(tabDocument),
  lyricsTrackJson = lyricsTrack?.let { dbJson.encodeToString(it) },
  audioUriString = audioUriString,
  localRecordingPath = localRecordingPath,
  syncOffsetMs = syncOffsetMs,
  isFavorite = isFavorite,
  createdAtMs = createdAtMs,
  updatedAtMs = updatedAtMs,
)

internal fun TranscriptionSessionEntity.toDomain() = TranscriptionSession(
  id = id,
  title = title,
  artistOrSource = artistOrSource,
  tags = runCatching { dbJson.decodeFromString<List<String>>(tagsJson) }.getOrDefault(emptyList()),
  instrumentProfileId = instrumentProfileId,
  instrumentName = instrumentName,
  tabDocument = dbJson.decodeFromString<TabDocument>(tabDocumentJson),
  lyricsTrack = lyricsTrackJson?.let { runCatching { dbJson.decodeFromString<LyricsTrack>(it) }.getOrNull() },
  audioUriString = audioUriString,
  localRecordingPath = localRecordingPath,
  syncOffsetMs = syncOffsetMs,
  isFavorite = isFavorite,
  createdAtMs = createdAtMs,
  updatedAtMs = updatedAtMs,
)

internal fun FavoriteSnippet.toEntity() = FavoriteSnippetEntity(
  id = id,
  title = title,
  snippetType = snippetType.name,
  summary = summary,
  tabEventJson = tabEventJson,
  chordProgressionJson = dbJson.encodeToString(chordProgression),
  tagsJson = dbJson.encodeToString(tags),
  createdAtMs = createdAtMs,
)

internal fun FavoriteSnippetEntity.toDomain() = FavoriteSnippet(
  id = id,
  title = title,
  snippetType = runCatching { SnippetType.valueOf(snippetType) }.getOrDefault(SnippetType.RIFF),
  summary = summary,
  tabEventJson = tabEventJson,
  chordProgression = runCatching { dbJson.decodeFromString<List<String>>(chordProgressionJson) }.getOrDefault(emptyList()),
  tags = runCatching { dbJson.decodeFromString<List<String>>(tagsJson) }.getOrDefault(emptyList()),
  createdAtMs = createdAtMs,
)
