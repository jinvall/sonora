package com.example.di

import android.content.Context
import com.sonora.core.audio.AudioCaptureEngine
import com.sonora.core.audio.AudioFileDecoder
import com.sonora.core.audio.InstrumentSynthEngine
import com.sonora.core.audio.RealtimeAnalysisPipeline
import com.sonora.core.database.InstrumentProfileRepository
import com.sonora.core.database.LibraryBackupManager
import com.sonora.core.database.MusicLibraryRepository
import com.sonora.core.database.SettingsRepository
import com.sonora.core.database.SonoraDatabase
import com.sonora.core.dsp.AudioTabSynchronizer
import com.sonora.core.dsp.TabGenerator
import com.sonora.core.midi.AndroidMidiController
import com.sonora.core.midi.OscBridgeClient
import com.sonora.core.ml.CloudAiMusicAssistant
import com.sonora.core.ml.LocalLyricSyncEngine

/**
 * Constructor-injected dependency container for SONORA core engines and repositories.
 */
class SonoraContainer(context: Context) {
  private val appContext = context.applicationContext

  val database: SonoraDatabase by lazy { SonoraDatabase.getInstance(appContext) }
  val profileRepository: InstrumentProfileRepository by lazy {
    InstrumentProfileRepository(database.instrumentProfileDao())
  }
  val libraryRepository: MusicLibraryRepository by lazy {
    MusicLibraryRepository(database.transcriptionSessionDao(), database.favoriteSnippetDao())
  }
  val settingsRepository: SettingsRepository by lazy { SettingsRepository(appContext) }
  val backupManager: LibraryBackupManager by lazy {
    LibraryBackupManager(profileRepository, libraryRepository, settingsRepository)
  }

  val audioCaptureEngine: AudioCaptureEngine by lazy { AudioCaptureEngine(appContext) }
  val audioFileDecoder: AudioFileDecoder by lazy { AudioFileDecoder(appContext) }
  val synthEngine: InstrumentSynthEngine by lazy { InstrumentSynthEngine() }
  val analysisPipeline: RealtimeAnalysisPipeline by lazy { RealtimeAnalysisPipeline(audioCaptureEngine) }
  val tabGenerator: TabGenerator by lazy { TabGenerator() }
  val synchronizer: AudioTabSynchronizer by lazy { AudioTabSynchronizer() }

  val midiController: AndroidMidiController by lazy { AndroidMidiController(appContext) }
  val oscBridgeClient: OscBridgeClient by lazy { OscBridgeClient() }

  val cloudAiAssistant: CloudAiMusicAssistant by lazy { CloudAiMusicAssistant() }
  val lyricSyncEngine: LocalLyricSyncEngine by lazy { LocalLyricSyncEngine() }
}
