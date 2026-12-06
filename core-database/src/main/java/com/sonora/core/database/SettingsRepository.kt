package com.sonora.core.database

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.sonora.core.models.AppSettingsSnapshot
import com.sonora.core.models.DawBridgeConfig
import com.sonora.core.models.MidiMappingConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.sonoraDataStore: DataStore<Preferences> by preferencesDataStore(name = "sonora_settings")

class SettingsRepository(private val context: Context) {
  private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

  private object Keys {
    val A4_HZ = floatPreferencesKey("a4_reference_hz")
    val SAMPLE_RATE = intPreferencesKey("sample_rate_hz")
    val NOISE_GATE_DB = floatPreferencesKey("noise_gate_db")
    val CLOUD_AI_CONSENT = booleanPreferencesKey("cloud_ai_consent")
    val SHOW_CONFIDENCE = booleanPreferencesKey("show_confidence_badges")
    val AUTO_SCROLL_TABS = booleanPreferencesKey("auto_scroll_tabs")
    val SHOW_LYRICS_IN_TABS = booleanPreferencesKey("show_lyrics_in_tabs")
    val PREFER_FLATS = booleanPreferencesKey("prefer_flat_notation")
    val ACTIVE_PROFILE_ID = stringPreferencesKey("active_profile_id")
    val MIDI_CONFIG_JSON = stringPreferencesKey("midi_config_json")
    val DAW_BRIDGE_JSON = stringPreferencesKey("daw_bridge_json")
  }

  val settings: Flow<AppSettingsSnapshot> = context.sonoraDataStore.data.map { prefs ->
    AppSettingsSnapshot(
      a4ReferenceHz = prefs[Keys.A4_HZ] ?: 440f,
      sampleRateHz = prefs[Keys.SAMPLE_RATE] ?: 44100,
      noiseGateDb = prefs[Keys.NOISE_GATE_DB] ?: -52f,
      cloudAiConsentGranted = prefs[Keys.CLOUD_AI_CONSENT] ?: false,
      showConfidenceBadges = prefs[Keys.SHOW_CONFIDENCE] ?: true,
      autoScrollTabs = prefs[Keys.AUTO_SCROLL_TABS] ?: true,
      showLyricsInTabs = prefs[Keys.SHOW_LYRICS_IN_TABS] ?: true,
      preferredFlatNotation = prefs[Keys.PREFER_FLATS] ?: false,
    )
  }

  val activeProfileId: Flow<String?> = context.sonoraDataStore.data.map { it[Keys.ACTIVE_PROFILE_ID] }

  val midiConfig: Flow<MidiMappingConfig> = context.sonoraDataStore.data.map { prefs ->
    prefs[Keys.MIDI_CONFIG_JSON]?.let {
      runCatching { json.decodeFromString<MidiMappingConfig>(it) }.getOrNull()
    } ?: MidiMappingConfig()
  }

  val dawBridgeConfig: Flow<DawBridgeConfig> = context.sonoraDataStore.data.map { prefs ->
    prefs[Keys.DAW_BRIDGE_JSON]?.let {
      runCatching { json.decodeFromString<DawBridgeConfig>(it) }.getOrNull()
    } ?: DawBridgeConfig()
  }

  suspend fun updateSettings(transform: (AppSettingsSnapshot) -> AppSettingsSnapshot) {
    val current = settings.first()
    val updated = transform(current)
    context.sonoraDataStore.edit { prefs ->
      prefs[Keys.A4_HZ] = updated.a4ReferenceHz.coerceIn(415f, 465f)
      prefs[Keys.SAMPLE_RATE] = updated.sampleRateHz
      prefs[Keys.NOISE_GATE_DB] = updated.noiseGateDb.coerceIn(-80f, -20f)
      prefs[Keys.CLOUD_AI_CONSENT] = updated.cloudAiConsentGranted
      prefs[Keys.SHOW_CONFIDENCE] = updated.showConfidenceBadges
      prefs[Keys.AUTO_SCROLL_TABS] = updated.autoScrollTabs
      prefs[Keys.SHOW_LYRICS_IN_TABS] = updated.showLyricsInTabs
      prefs[Keys.PREFER_FLATS] = updated.preferredFlatNotation
    }
  }

  suspend fun setActiveProfileId(id: String) {
    context.sonoraDataStore.edit { it[Keys.ACTIVE_PROFILE_ID] = id }
  }

  suspend fun saveMidiConfig(config: MidiMappingConfig) {
    context.sonoraDataStore.edit { it[Keys.MIDI_CONFIG_JSON] = json.encodeToString(config) }
  }

  suspend fun saveDawBridgeConfig(config: DawBridgeConfig) {
    context.sonoraDataStore.edit { it[Keys.DAW_BRIDGE_JSON] = json.encodeToString(config) }
  }
}
