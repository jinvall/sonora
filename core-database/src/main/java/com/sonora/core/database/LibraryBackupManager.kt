package com.sonora.core.database

import com.sonora.core.models.AppSettingsSnapshot
import com.sonora.core.models.FavoriteSnippet
import com.sonora.core.models.InstrumentProfile
import com.sonora.core.models.TranscriptionSession
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class SonoraBackupPayload(
  val schemaVersion: Int = 2,
  val exportedAtMs: Long,
  val profiles: List<InstrumentProfile>,
  val sessions: List<TranscriptionSession>,
  val snippets: List<FavoriteSnippet>,
  val settings: AppSettingsSnapshot,
)

class LibraryBackupManager(
  private val profileRepository: InstrumentProfileRepository,
  private val libraryRepository: MusicLibraryRepository,
  private val settingsRepository: SettingsRepository,
) {
  private val json = Json {
    prettyPrint = true
    ignoreUnknownKeys = true
    encodeDefaults = true
  }

  suspend fun exportJson(): String {
    val payload = SonoraBackupPayload(
      exportedAtMs = System.currentTimeMillis(),
      profiles = profileRepository.getAllOnce(),
      sessions = libraryRepository.getAllSessionsOnce(),
      snippets = libraryRepository.getAllSnippetsOnce(),
      settings = settingsRepository.settings.first(),
    )
    return json.encodeToString(payload)
  }

  suspend fun restoreFromJson(rawJson: String): Result<Int> = runCatching {
    val payload = json.decodeFromString<SonoraBackupPayload>(rawJson)
    payload.profiles.forEach { profileRepository.saveProfile(it) }
    payload.sessions.forEach { libraryRepository.saveSession(it) }
    payload.snippets.forEach { libraryRepository.saveSnippet(it) }
    settingsRepository.updateSettings { payload.settings }
    payload.profiles.size + payload.sessions.size + payload.snippets.size
  }
}
