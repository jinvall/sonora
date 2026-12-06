package com.example

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.di.SonoraContainer
import com.sonora.core.audio.DecodedAudioBuffer
import com.sonora.core.audio.WavWriter
import com.sonora.core.dsp.DetectedNoteEvent
import com.sonora.core.dsp.SyntheticSignalGenerator
import com.sonora.core.midi.MusicXmlExporter
import com.sonora.core.midi.StandardMidiExporter
import com.sonora.core.ml.AiArrangementInsight
import com.sonora.core.models.AnalysisSnapshot
import com.sonora.core.models.AppSettingsSnapshot
import com.sonora.core.models.AudioComponentType
import com.sonora.core.models.AudioDeviceInfoModel
import com.sonora.core.models.BuiltInTunings
import com.sonora.core.models.DawBridgeConfig
import com.sonora.core.models.FavoriteSnippet
import com.sonora.core.models.InstrumentProfile
import com.sonora.core.models.LyricsSourceType
import com.sonora.core.models.LyricsTrack
import com.sonora.core.models.MidiDeviceSummary
import com.sonora.core.models.MidiMappingConfig
import com.sonora.core.models.MidiMessageLog
import com.sonora.core.models.MusicTheory
import com.sonora.core.models.NotationMode
import com.sonora.core.models.SnippetType
import com.sonora.core.models.SyncStatus
import com.sonora.core.models.TabDocument
import com.sonora.core.models.TabEvent
import com.sonora.core.models.TabNote
import com.sonora.core.models.TabTechnique
import com.sonora.core.models.TranscriptionSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

sealed interface AiInsightUiState {
  data object Idle : AiInsightUiState
  data object Loading : AiInsightUiState
  data class Success(val insight: AiArrangementInsight) : AiInsightUiState
  data class Error(val message: String) : AiInsightUiState
}

data class TunerUiState(
  val selectedStringIndex: Int? = null, // null = automatic string detection
  val tuningHistoryCents: List<Float> = emptyList(),
  val calibrationPresetHz: Float = 440f,
)

data class PlaybackUiState(
  val isPlaying: Boolean = false,
  val tempoMultiplier: Float = 1.0f,
  val notationMode: NotationMode = NotationMode.COMBINED,
  val showLyricsOverlay: Boolean = true,
  val autoScrollEnabled: Boolean = true,
)

class SonoraViewModel(
  application: Application,
  val container: SonoraContainer,
) : AndroidViewModel(application) {

  private val appContext: Context get() = getApplication<Application>().applicationContext

  val profiles: StateFlow<List<InstrumentProfile>> =
    container.profileRepository.profiles.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000),
      BuiltInTunings.defaultProfiles(),
    )

  val settings: StateFlow<AppSettingsSnapshot> =
    container.settingsRepository.settings.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000),
      AppSettingsSnapshot(),
    )

  val activeProfile: StateFlow<InstrumentProfile> =
    combine(profiles, container.settingsRepository.activeProfileId) { list, activeId ->
      list.firstOrNull { it.id == activeId }
        ?: list.firstOrNull { it.isDefault }
        ?: list.firstOrNull()
        ?: BuiltInTunings.defaultProfiles().first()
    }.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000),
      BuiltInTunings.defaultProfiles().first(),
    )

  val sessions: StateFlow<List<TranscriptionSession>> =
    container.libraryRepository.sessions.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000),
      emptyList(),
    )

  val snippets: StateFlow<List<FavoriteSnippet>> =
    container.libraryRepository.snippets.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000),
      emptyList(),
    )

  val midiConfig: StateFlow<MidiMappingConfig> =
    container.settingsRepository.midiConfig.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000),
      MidiMappingConfig(),
    )

  val dawBridgeConfig: StateFlow<DawBridgeConfig> =
    container.settingsRepository.dawBridgeConfig.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000),
      DawBridgeConfig(),
    )

  val analysisSnapshot: StateFlow<AnalysisSnapshot> = container.analysisPipeline.snapshot
  val midiDevices: StateFlow<List<MidiDeviceSummary>> = container.midiController.devices
  val midiLogs: StateFlow<List<MidiMessageLog>> = container.midiController.logs

  private val _audioInputDevices = MutableStateFlow<List<AudioDeviceInfoModel>>(emptyList())
  val audioInputDevices: StateFlow<List<AudioDeviceInfoModel>> = _audioInputDevices.asStateFlow()

  private val _selectedInputDeviceId = MutableStateFlow<Int?>(null)
  val selectedInputDeviceId: StateFlow<Int?> = _selectedInputDeviceId.asStateFlow()

  private val _currentTab = MutableStateFlow<TabDocument?>(null)
  val currentTab: StateFlow<TabDocument?> = _currentTab.asStateFlow()

  private val _syncStatus = MutableStateFlow(SyncStatus())
  val syncStatus: StateFlow<SyncStatus> = _syncStatus.asStateFlow()

  private val _lyricsTrack = MutableStateFlow(
    LyricsTrack(
      id = "empty_lyrics",
      title = "No Lyrics Loaded",
      sourceType = LyricsSourceType.UNAVAILABLE,
      availabilityNotice = "No verified lyrics loaded. Import authorized LRC/text lyrics or use live vocal dictation.",
    )
  )
  val lyricsTrack: StateFlow<LyricsTrack> = _lyricsTrack.asStateFlow()

  private val _partialVocalText = MutableStateFlow("")
  val partialVocalText: StateFlow<String> = _partialVocalText.asStateFlow()

  private val _isDictatingLyrics = MutableStateFlow(false)
  val isDictatingLyrics: StateFlow<Boolean> = _isDictatingLyrics.asStateFlow()

  private val _tunerState = MutableStateFlow(TunerUiState())
  val tunerState: StateFlow<TunerUiState> = _tunerState.asStateFlow()

  private val _playbackState = MutableStateFlow(PlaybackUiState())
  val playbackState: StateFlow<PlaybackUiState> = _playbackState.asStateFlow()

  private val _aiInsightState = MutableStateFlow<AiInsightUiState>(AiInsightUiState.Idle)
  val aiInsightState: StateFlow<AiInsightUiState> = _aiInsightState.asStateFlow()

  private val _statusMessage = MutableStateFlow<String?>(null)
  val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

  private val _hasMicPermission = MutableStateFlow(false)
  val hasMicPermission: StateFlow<Boolean> = _hasMicPermission.asStateFlow()

  private val _isRecordingWav = MutableStateFlow(false)
  val isRecordingWav: StateFlow<Boolean> = _isRecordingWav.asStateFlow()

  private var lastRecordedWavPath: String? = null
  private var lastImportedAudioUri: String? = null
  private var lastSelectedSessionId: String? = null

  init {
    viewModelScope.launch {
      container.profileRepository.ensureSeeded()
      refreshAudioInputDevices()
      container.midiController.startDiscovery()
    }

    // Observe live tab generation from pipeline
    viewModelScope.launch {
      container.analysisPipeline.liveTabDocument.collect { generated ->
        if (generated != null) {
          _currentTab.value = generated
        }
      }
    }

    // Feed live pitch/onset into audio-tab synchronizer, tuner history, and MIDI out
    viewModelScope.launch {
      var lastSentMidi = -1
      analysisSnapshot.collect { snap ->
        if (snap.isListening) {
          if (snap.pitchConfidence >= 0.55f && snap.detectedMidiNote > 0) {
            val prevHist = _tunerState.value.tuningHistoryCents
            val nextHist = (prevHist + snap.centDeviation.toFloat()).takeLast(24)
            _tunerState.value = _tunerState.value.copy(tuningHistoryCents = nextHist)

            val mCfg = midiConfig.value
            if (mCfg.sendNotesOnDetect && snap.detectedMidiNote != lastSentMidi) {
              if (lastSentMidi > 0) container.midiController.sendNoteOff(mCfg.outputChannel, lastSentMidi)
              container.midiController.sendNoteOn(mCfg.outputChannel, snap.detectedMidiNote, 96)
              lastSentMidi = snap.detectedMidiNote
            }
          }

          val doc = _currentTab.value
          if (doc != null && !_playbackState.value.isPlaying) {
            _syncStatus.value = container.synchronizer.updateAlignment(
              document = doc,
              audioPositionMs = snap.timestampMs,
              detectedMidiNote = snap.detectedMidiNote,
              pitchConfidence = snap.pitchConfidence,
              isOnset = snap.beatPhase < 0.1f,
            )
          }
        } else if (lastSentMidi > 0) {
          container.midiController.sendNoteOff(midiConfig.value.outputChannel, lastSentMidi)
          lastSentMidi = -1
        }
      }
    }

    // Play incoming MIDI notes through SONORA virtual instrument synth!
    viewModelScope.launch {
      container.midiController.incomingNotes.collect { note ->
        if (note.isNoteOn) {
          val prof = activeProfile.value
          container.synthEngine.playSingleNote(
            midiNote = note.note,
            instrumentType = prof.instrumentType,
            effectsPreset = prof.effectsPreset,
            a4ReferenceHz = settings.value.a4ReferenceHz.toDouble(),
          )
        }
      }
    }
  }

  fun setMicPermissionGranted(granted: Boolean) {
    _hasMicPermission.value = granted
  }

  fun clearStatusMessage() {
    _statusMessage.value = null
  }

  fun refreshAudioInputDevices() {
    _audioInputDevices.value = container.audioCaptureEngine.listInputDevices()
  }

  fun selectAudioInputDevice(deviceId: Int) {
    _selectedInputDeviceId.value = deviceId
  }

  fun toggleListening() {
    if (analysisSnapshot.value.isListening) {
      stopListening()
    } else {
      startListening()
    }
  }

  fun startListening() {
    if (!_hasMicPermission.value) {
      _statusMessage.value = "Grant microphone permission to listen to live audio."
      return
    }
    val profile = activeProfile.value
    val cfg = settings.value
    val dev = _audioInputDevices.value.firstOrNull { it.id == _selectedInputDeviceId.value }
      ?: _audioInputDevices.value.firstOrNull()
    container.analysisPipeline.updateParameters(
      profile = profile,
      a4Hz = cfg.a4ReferenceHz.toDouble(),
      gateDb = cfg.noiseGateDb,
      isolated = analysisSnapshot.value.isolatedInstrument,
    )
    val ok = container.analysisPipeline.startLiveListening(
      sampleRateHz = cfg.sampleRateHz,
      preferredDeviceId = dev?.id,
      inputSourceName = dev?.name ?: "Built-in Microphone",
      inputSourceType = dev?.sourceType ?: com.sonora.core.models.AudioInputSourceType.MICROPHONE,
      profile = profile,
      onError = { msg -> _statusMessage.value = msg },
    )
    if (!ok) {
      _statusMessage.value = "Could not start microphone audio stream."
    }
  }

  fun stopListening() {
    if (_isRecordingWav.value) {
      stopWavRecording()
    }
    container.analysisPipeline.stopListening()
  }

  fun toggleWavRecording() {
    if (!analysisSnapshot.value.isListening) {
      startListening()
    }
    if (_isRecordingWav.value) {
      stopWavRecording()
    } else {
      container.audioCaptureEngine.startRecordingSession()
      _isRecordingWav.value = true
      _statusMessage.value = "Recording audio locally to private app storage."
    }
  }

  private fun stopWavRecording() {
    _isRecordingWav.value = false
    val dir = File(appContext.filesDir, "recordings")
    val outFile = File(dir, "sonora_${System.currentTimeMillis()}.wav")
    viewModelScope.launch(Dispatchers.IO) {
      val saved = container.audioCaptureEngine.stopRecordingAndSave(outFile)
      if (saved != null) {
        lastRecordedWavPath = saved.absolutePath
        _statusMessage.value = "Saved recording (${saved.length() / 1024} KB)."
      }
    }
  }

  fun selectIsolatedInstrument(component: AudioComponentType) {
    container.analysisPipeline.updateParameters(
      profile = activeProfile.value,
      a4Hz = settings.value.a4ReferenceHz.toDouble(),
      gateDb = settings.value.noiseGateDb,
      isolated = component,
    )
  }

  fun importAndAnalyzeAudioUri(uri: Uri, displayName: String) {
    viewModelScope.launch {
      _statusMessage.value = "Decoding and analyzing $displayName..."
      lastImportedAudioUri = uri.toString()
      runCatching {
        val decoded = container.audioFileDecoder.decodeUri(uri, displayName)
        withContext(Dispatchers.Default) {
          container.analysisPipeline.analyzeDecodedAudioBuffer(
            buffer = decoded,
            profile = activeProfile.value,
            a4Hz = settings.value.a4ReferenceHz.toDouble(),
            isolated = analysisSnapshot.value.isolatedInstrument,
          )
        }
      }.onSuccess { doc ->
        _currentTab.value = doc
        _syncStatus.value = container.synchronizer.updateAlignment(doc, 0L, 0, 0f, false)
        _statusMessage.value = "Transcribed ${doc.allEvents.size} notes at ${doc.tempoBpm.toInt()} BPM."
      }.onFailure { e ->
        _statusMessage.value = e.localizedMessage ?: "Failed to decode audio file."
      }
    }
  }

  /**
   * Diagnostic / Calibration Utility: synthesizes a real guitar arpeggio PCM buffer using
   * [SyntheticSignalGenerator], runs it through the real DSP transcription pipeline, and builds
   * a playable synchronized tab so users can inspect DSP behavior even without a live mic signal.
   */
  fun runDiagnosticCalibrationRiff() {
    viewModelScope.launch(Dispatchers.Default) {
      val sr = 44100
      val riffNotes = listOf(40, 47, 52, 55, 59, 64, 59, 55) // Em arpeggio
      val stepSamples = (sr * 0.35).toInt()
      val total = stepSamples * riffNotes.size
      val buffer = FloatArray(total)
      riffNotes.forEachIndexed { idx, midi ->
        val freq = MusicTheory.midiToFrequency(midi, settings.value.a4ReferenceHz.toDouble())
        val noteWave = SyntheticSignalGenerator.pluckedStringHarmonicWave(freq, 0.34, sr)
        val offset = idx * stepSamples
        for (i in noteWave.indices) {
          if (offset + i < buffer.size) buffer[offset + i] = noteWave[i]
        }
      }
      val doc = container.analysisPipeline.analyzeDecodedAudioBuffer(
        buffer = DecodedAudioBuffer(buffer, sr, (total * 1000L) / sr, "Calibration Riff (Em)"),
        profile = activeProfile.value,
        a4Hz = settings.value.a4ReferenceHz.toDouble(),
      )
      _currentTab.value = doc
      _syncStatus.value = container.synchronizer.updateAlignment(doc, 0L, 0, 0f, false)
      _statusMessage.value = "Calibration signal transcribed (${doc.allEvents.size} notes)."
    }
  }

  // --- Tab Playback, Editing & Sync ---

  fun toggleTabPlayback() {
    val doc = _currentTab.value ?: return
    if (_playbackState.value.isPlaying) {
      container.synthEngine.stopPlayback()
      _playbackState.value = _playbackState.value.copy(isPlaying = false)
    } else {
      val profile = activeProfile.value
      _playbackState.value = _playbackState.value.copy(isPlaying = true)
      container.synthEngine.playTabDocument(
        document = doc,
        instrumentType = profile.instrumentType,
        effectsPreset = profile.effectsPreset,
        a4ReferenceHz = settings.value.a4ReferenceHz.toDouble(),
        startPositionMs = _syncStatus.value.playbackPositionMs.coerceAtMost((doc.totalDurationMs - 200L).coerceAtLeast(0L)),
        tempoMultiplier = _playbackState.value.tempoMultiplier,
        onPositionUpdate = { posMs ->
          val updatedSync = container.synchronizer.updateAlignment(
            document = doc,
            audioPositionMs = posMs,
            detectedMidiNote = 0,
            pitchConfidence = 0f,
            isOnset = false,
          )
          _syncStatus.value = updatedSync
        },
        onCompleted = {
          _playbackState.value = _playbackState.value.copy(isPlaying = false)
        },
      )
    }
  }

  fun seekTabPosition(positionMs: Long) {
    val doc = _currentTab.value ?: return
    _syncStatus.value = container.synchronizer.updateAlignment(doc, positionMs, 0, 0f, false)
  }

  fun adjustSyncOffset(deltaMs: Long) {
    val next = container.synchronizer.getManualOffset() + deltaMs
    container.synchronizer.setManualOffset(next)
    _currentTab.value?.let { doc ->
      _syncStatus.value = container.synchronizer.updateAlignment(doc, _syncStatus.value.playbackPositionMs, 0, 0f, false)
    }
  }

  fun setTempoMultiplier(multiplier: Float) {
    _playbackState.value = _playbackState.value.copy(tempoMultiplier = multiplier.coerceIn(0.5f, 1.5f))
  }

  fun setNotationMode(mode: NotationMode) {
    _playbackState.value = _playbackState.value.copy(notationMode = mode)
  }

  fun toggleLyricsOverlay() {
    _playbackState.value = _playbackState.value.copy(showLyricsOverlay = !_playbackState.value.showLyricsOverlay)
  }

  fun editTabNote(
    eventId: String,
    noteId: String,
    newStringIndex: Int,
    newFret: Int,
    newTechnique: TabTechnique,
  ) {
    val doc = _currentTab.value ?: return
    val tuning = doc.tuningMidiNotes
    val clampedString = newStringIndex.coerceIn(0, tuning.lastIndex)
    val clampedFret = newFret.coerceIn(0, activeProfile.value.maxFret)
    val newMidi = tuning[clampedString] + clampedFret

    val updatedMeasures = doc.measures.map { measure ->
      measure.copy(
        events = measure.events.map { event ->
          if (event.id == eventId) {
            event.copy(
              notes = event.notes.map { note ->
                if (note.id == noteId) {
                  note.copy(
                    stringIndex = clampedString,
                    fret = clampedFret,
                    midiNote = newMidi,
                    technique = newTechnique,
                    isUserEdited = true,
                    confidence = 1.0f,
                  )
                } else note
              }
            )
          } else event
        }
      )
    }
    _currentTab.value = doc.copy(measures = updatedMeasures, updatedAtMs = System.currentTimeMillis())
  }

  fun addManualTabNote(stringIndex: Int, fret: Int) {
    val profile = activeProfile.value
    val existing = _currentTab.value ?: TabDocument(
      id = UUID.randomUUID().toString(),
      title = "Manual Tab (${profile.name})",
      instrumentProfileId = profile.id,
      instrumentName = profile.name,
      tuningMidiNotes = profile.tuningMidiNotes,
      tempoBpm = 120f,
      updatedAtMs = System.currentTimeMillis(),
    )
    val tuning = existing.tuningMidiNotes
    val sIdx = stringIndex.coerceIn(0, tuning.lastIndex)
    val midi = tuning[sIdx] + fret.coerceIn(0, profile.maxFret)
    val lastEnd = existing.allEvents.lastOrNull()?.let { it.startMs + it.durationMs } ?: 0L
    val beatMs = (60_000f / existing.tempoBpm).toLong()
    val measureDur = beatMs * existing.timeSignatureNumerator
    val measureIdx = (lastEnd / measureDur).toInt()
    val newEvent = TabEvent(
      id = UUID.randomUUID().toString(),
      measureIndex = measureIdx,
      beatInMeasure = ((lastEnd % measureDur).toFloat() / beatMs),
      startMs = lastEnd,
      durationMs = beatMs,
      notes = listOf(
        TabNote(
          id = UUID.randomUUID().toString(),
          stringIndex = sIdx,
          fret = fret,
          midiNote = midi,
          technique = if (fret == 0) TabTechnique.OPEN_STRING else TabTechnique.NORMAL,
          confidence = 1.0f,
          isUserEdited = true,
        )
      ),
      confidence = 1.0f,
    )
    val mergedEvents = existing.allEvents + newEvent
    val detected = mergedEvents.map { ev ->
      val n = ev.notes.first()
      DetectedNoteEvent(n.midiNote, ev.startMs, ev.durationMs, n.velocity, ev.confidence, ev.chordName)
    }
    val regenerated = container.tabGenerator.generateTabDocument(
      title = existing.title,
      detectedEvents = detected,
      profile = profile,
      tempoBpm = existing.tempoBpm,
      keySignature = existing.keySignature,
    )
    _currentTab.value = regenerated
  }

  fun playVirtualInstrumentNote(stringIndex: Int, fret: Int) {
    val profile = activeProfile.value
    val openMidi = profile.tuningMidiNotes.getOrElse(stringIndex) { 40 }
    val midi = (openMidi + fret).coerceIn(12, 120)
    container.synthEngine.playSingleNote(
      midiNote = midi,
      instrumentType = profile.instrumentType,
      effectsPreset = profile.effectsPreset,
      a4ReferenceHz = settings.value.a4ReferenceHz.toDouble(),
    )
    if (midiConfig.value.sendNotesOnDetect) {
      container.midiController.sendNoteOn(midiConfig.value.outputChannel, midi, 100)
    }
  }

  // --- Cloud AI Insight (Consent-Gated) ---

  fun requestCloudAiArrangementInsight() {
    val doc = _currentTab.value ?: run {
      _aiInsightState.value = AiInsightUiState.Error("Record or transcribe a musical passage first.")
      return
    }
    viewModelScope.launch {
      _aiInsightState.value = AiInsightUiState.Loading
      val result = container.cloudAiAssistant.analyzeTabArrangement(
        document = doc,
        profile = activeProfile.value,
        consentGranted = settings.value.cloudAiConsentGranted,
      )
      _aiInsightState.value = result.fold(
        onSuccess = { AiInsightUiState.Success(it) },
        onFailure = { AiInsightUiState.Error(it.localizedMessage ?: "Cloud AI analysis failed.") },
      )
    }
  }

  // --- Lyrics ---

  fun importLyricsText(title: String, rawText: String) {
    val bpm = _currentTab.value?.tempoBpm ?: analysisSnapshot.value.detectedBpm
    _lyricsTrack.value = container.lyricSyncEngine.parseLrcOrText(
      title = title.ifBlank { "Authorized Lyrics" },
      rawContent = rawText,
      bpm = bpm,
      sourceType = LyricsSourceType.USER_PROVIDED,
    )
  }

  fun stampLyricLineNow(lineId: String) {
    val ts = _syncStatus.value.playbackPositionMs.takeIf { it > 0L } ?: analysisSnapshot.value.timestampMs
    _lyricsTrack.value = container.lyricSyncEngine.stampLineAtTimestamp(_lyricsTrack.value, lineId, ts)
  }

  fun toggleVocalDictation() {
    if (_isDictatingLyrics.value) {
      container.lyricSyncEngine.stopVocalDictation()
      _isDictatingLyrics.value = false
      _partialVocalText.value = ""
      return
    }
    if (!_hasMicPermission.value) {
      _statusMessage.value = "Grant microphone permission for vocal dictation."
      return
    }
    _isDictatingLyrics.value = true
    container.lyricSyncEngine.startVocalDictation(
      context = appContext,
      onPartialText = { partial -> _partialVocalText.value = partial },
      onFinalLine = { lineText, conf ->
        val current = _lyricsTrack.value
        val startMs = _syncStatus.value.playbackPositionMs
        val newLine = container.lyricSyncEngine.buildLineWithWords(lineText, startMs, startMs + 2800L, conf)
        _lyricsTrack.value = current.copy(
          title = current.title.takeIf { it != "No Lyrics Loaded" } ?: "Live Vocal Dictation",
          sourceType = LyricsSourceType.LIVE_DICTATION,
          availabilityNotice = "On-device speech dictation active (confidence ${(conf * 100).toInt()}%).",
          lines = current.lines + newLine,
        )
        _partialVocalText.value = ""
        _isDictatingLyrics.value = false
      },
      onError = { err ->
        _partialVocalText.value = ""
        _isDictatingLyrics.value = false
        _lyricsTrack.value = _lyricsTrack.value.copy(availabilityNotice = err)
      },
    )
  }

  // --- Tuner ---

  fun selectTunerString(index: Int?) {
    _tunerState.value = _tunerState.value.copy(selectedStringIndex = index)
  }

  fun setA4Calibration(hz: Float) {
    val clamped = hz.coerceIn(415f, 465f)
    _tunerState.value = _tunerState.value.copy(calibrationPresetHz = clamped)
    viewModelScope.launch {
      container.settingsRepository.updateSettings { it.copy(a4ReferenceHz = clamped) }
    }
  }

  // --- Profiles ---

  fun saveInstrumentProfile(profile: InstrumentProfile) {
    viewModelScope.launch {
      container.profileRepository.saveProfile(profile)
      if (profile.isDefault) {
        container.settingsRepository.setActiveProfileId(profile.id)
      }
      _statusMessage.value = "Saved instrument profile \"${profile.name}\"."
    }
  }

  fun duplicateInstrumentProfile(profile: InstrumentProfile) {
    viewModelScope.launch {
      container.profileRepository.duplicateProfile(profile)
      _statusMessage.value = "Duplicated \"${profile.name}\"."
    }
  }

  fun deleteInstrumentProfile(id: String) {
    viewModelScope.launch {
      container.profileRepository.deleteProfile(id)
    }
  }

  fun selectActiveProfile(id: String) {
    viewModelScope.launch {
      container.settingsRepository.setActiveProfileId(id)
      container.profileRepository.setDefaultProfile(id)
    }
  }

  // --- Library ---

  fun saveCurrentSessionToLibrary(customTitle: String, tagsCsv: String) {
    val profile = activeProfile.value
    val doc = _currentTab.value ?: container.tabGenerator.generateTabDocument(
      title = customTitle.ifBlank { "Untitled Session" },
      detectedEvents = emptyList(),
      profile = profile,
      tempoBpm = analysisSnapshot.value.detectedBpm,
      keySignature = analysisSnapshot.value.detectedKey,
    )
    val finalDoc = doc.copy(title = customTitle.ifBlank { doc.title })
    val tags = tagsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
    val session = TranscriptionSession(
      id = lastSelectedSessionId ?: UUID.randomUUID().toString(),
      title = finalDoc.title,
      artistOrSource = analysisSnapshot.value.inputSourceName,
      tags = tags,
      instrumentProfileId = profile.id,
      instrumentName = profile.name,
      tabDocument = finalDoc,
      lyricsTrack = _lyricsTrack.value.takeIf { it.lines.isNotEmpty() },
      audioUriString = lastImportedAudioUri,
      localRecordingPath = lastRecordedWavPath,
      syncOffsetMs = container.synchronizer.getManualOffset(),
      isFavorite = true,
      createdAtMs = System.currentTimeMillis(),
      updatedAtMs = System.currentTimeMillis(),
    )
    viewModelScope.launch {
      container.libraryRepository.saveSession(session)
      lastSelectedSessionId = session.id
      _statusMessage.value = "Saved \"${session.title}\" to offline Library."
    }
  }

  fun saveFavoriteChordSnippet(title: String, chords: List<String>) {
    if (chords.isEmpty()) return
    viewModelScope.launch {
      container.libraryRepository.saveSnippet(
        FavoriteSnippet(
          id = UUID.randomUUID().toString(),
          title = title.ifBlank { chords.take(4).joinToString(" - ") },
          snippetType = SnippetType.CHORD_PROGRESSION,
          summary = chords.joinToString(" -> "),
          chordProgression = chords,
          tags = listOf("chords", activeProfile.value.instrumentType.displayName),
          createdAtMs = System.currentTimeMillis(),
        )
      )
      _statusMessage.value = "Saved chord progression to Favorites."
    }
  }

  fun loadSession(session: TranscriptionSession) {
    lastSelectedSessionId = session.id
    _currentTab.value = session.tabDocument
    session.lyricsTrack?.let { _lyricsTrack.value = it }
    container.synchronizer.setManualOffset(session.syncOffsetMs)
    _syncStatus.value = container.synchronizer.updateAlignment(session.tabDocument, 0L, 0, 0f, false)
    _statusMessage.value = "Loaded \"${session.title}\"."
  }

  fun toggleSessionFavorite(session: TranscriptionSession) {
    viewModelScope.launch {
      container.libraryRepository.toggleSessionFavorite(session.id, !session.isFavorite)
    }
  }

  fun deleteSession(session: TranscriptionSession) {
    viewModelScope.launch {
      container.libraryRepository.deleteSession(session, deleteAudioRecordingFile = true)
      _statusMessage.value = "Deleted \"${session.title}\" and any local recording."
    }
  }

  fun deleteSnippet(id: String) {
    viewModelScope.launch {
      container.libraryRepository.deleteSnippet(id)
      _statusMessage.value = "Removed snippet from Favorites."
    }
  }

  // --- Exports & Backup ---

  fun exportCurrentTabMidi(uri: Uri) {
    val doc = _currentTab.value ?: return
    val prof = activeProfile.value
    viewModelScope.launch(Dispatchers.IO) {
      runCatching {
        appContext.contentResolver.openOutputStream(uri)?.use { out ->
          StandardMidiExporter.writeToStream(out, doc, prof.midiChannel, prof.midiProgram)
        }
      }.onSuccess {
        _statusMessage.value = "Exported Standard MIDI (.mid)."
      }.onFailure { e ->
        _statusMessage.value = e.localizedMessage ?: "MIDI export failed."
      }
    }
  }

  fun exportCurrentTabMusicXml(uri: Uri) {
    val doc = _currentTab.value ?: return
    viewModelScope.launch(Dispatchers.IO) {
      runCatching {
        val xml = MusicXmlExporter.exportMusicXml(doc)
        appContext.contentResolver.openOutputStream(uri)?.use { out ->
          out.write(xml.toByteArray(Charsets.UTF_8))
          out.flush()
        }
      }.onSuccess {
        _statusMessage.value = "Exported MusicXML (.musicxml)."
      }.onFailure { e ->
        _statusMessage.value = e.localizedMessage ?: "MusicXML export failed."
      }
    }
  }

  fun exportCurrentTabWav(uri: Uri) {
    val doc = _currentTab.value ?: return
    val prof = activeProfile.value
    viewModelScope.launch(Dispatchers.IO) {
      runCatching {
        val pcm = container.synthEngine.renderTabDocumentToPcm(
          document = doc,
          instrumentType = prof.instrumentType,
          effectsPreset = prof.effectsPreset,
          a4ReferenceHz = settings.value.a4ReferenceHz.toDouble(),
        )
        appContext.contentResolver.openOutputStream(uri)?.use { out ->
          WavWriter.writePcm16Mono(out, pcm, 44100)
        }
      }.onSuccess {
        _statusMessage.value = "Exported synthesized WAV audio."
      }.onFailure { e ->
        _statusMessage.value = e.localizedMessage ?: "WAV export failed."
      }
    }
  }

  fun exportLibraryBackup(uri: Uri) {
    viewModelScope.launch(Dispatchers.IO) {
      runCatching {
        val json = container.backupManager.exportJson()
        appContext.contentResolver.openOutputStream(uri)?.use { out ->
          out.write(json.toByteArray(Charsets.UTF_8))
          out.flush()
        }
      }.onSuccess {
        _statusMessage.value = "Library backup exported."
      }.onFailure { e ->
        _statusMessage.value = e.localizedMessage ?: "Backup export failed."
      }
    }
  }

  fun restoreLibraryBackup(uri: Uri) {
    viewModelScope.launch(Dispatchers.IO) {
      runCatching {
        val raw = appContext.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
          ?: error("Could not read backup file.")
        container.backupManager.restoreFromJson(raw).getOrThrow()
      }.onSuccess { count ->
        _statusMessage.value = "Restored $count items from backup."
      }.onFailure { e ->
        _statusMessage.value = e.localizedMessage ?: "Backup restore failed."
      }
    }
  }

  // --- DAW / MIDI & Settings ---

  fun connectMidiDevice(deviceId: Int) {
    container.midiController.connectToDevice(deviceId) { _, msg ->
      _statusMessage.value = msg
    }
  }

  fun disconnectMidiDevice() {
    container.midiController.disconnect()
  }

  fun updateMidiConfig(config: MidiMappingConfig) {
    viewModelScope.launch { container.settingsRepository.saveMidiConfig(config) }
  }

  fun updateDawBridgeConfig(config: DawBridgeConfig) {
    viewModelScope.launch { container.settingsRepository.saveDawBridgeConfig(config) }
  }

  fun sendTestOscPing() {
    val cfg = dawBridgeConfig.value
    viewModelScope.launch {
      container.oscBridgeClient.sendPacket(
        host = cfg.oscHost,
        port = cfg.oscPort,
        address = "/sonora/status",
        analysisSnapshot.value.detectedBpm,
        analysisSnapshot.value.detectedNoteName,
      ).onSuccess {
        _statusMessage.value = "Sent OSC packet to ${cfg.oscHost}:${cfg.oscPort}"
      }.onFailure { e ->
        _statusMessage.value = "OSC send failed: ${e.localizedMessage}"
      }
    }
  }

  fun updateSettings(transform: (AppSettingsSnapshot) -> AppSettingsSnapshot) {
    viewModelScope.launch { container.settingsRepository.updateSettings(transform) }
  }

  override fun onCleared() {
    super.onCleared()
    container.analysisPipeline.stopListening()
    container.synthEngine.stopPlayback()
    container.midiController.stopDiscovery()
    container.lyricSyncEngine.stopVocalDictation()
  }

  class Factory(
    private val application: Application,
    private val container: SonoraContainer,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
      return SonoraViewModel(application, container) as T
    }
  }
}
