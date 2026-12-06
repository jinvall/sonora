package com.sonora.core.models

import kotlinx.serialization.Serializable

@Serializable
enum class AudioComponentType(val displayName: String) {
  FULL_MIX("Full Mix"),
  LEAD_GUITAR("Lead Guitar"),
  RHYTHM_GUITAR("Rhythm Guitar"),
  BASS_GUITAR("Bass Guitar"),
  ACOUSTIC_GUITAR("Acoustic Guitar"),
  PIANO_KEYS("Piano & Keys"),
  DRUMS_PERCUSSION("Drums & Percussion"),
  VOCALS("Vocals"),
  SYNTHESIZER("Synthesizer"),
  OTHER("Other"),
}

@Serializable
enum class AudioInputSourceType(val label: String) {
  MICROPHONE("Device Mic"),
  USB_INTERFACE("USB Audio Interface"),
  BLUETOOTH("Bluetooth Input"),
  IMPORTED_FILE("Imported Audio File"),
  INTERNAL_SYNTH("Internal Synth"),
}

@Serializable
data class AudioDeviceInfoModel(
  val id: Int,
  val name: String,
  val sourceType: AudioInputSourceType,
  val sampleRates: List<Int>,
  val isDefault: Boolean = false,
)

@Serializable
data class DetectedInstrument(
  val component: AudioComponentType,
  val confidence: Float,
  val energyRatio: Float,
  val isActive: Boolean,
)

@Serializable
data class ChordDetection(
  val symbol: String,
  val root: String,
  val quality: String,
  val confidence: Float,
  val timestampMs: Long = 0L,
)

@Serializable
data class SyncStatus(
  val playbackPositionMs: Long = 0L,
  val currentMeasureIndex: Int = 0,
  val currentBeat: Float = 0f,
  val activeEventId: String? = null,
  val upcomingEventId: String? = null,
  val manualOffsetMs: Long = 0L,
  val syncConfidence: Float = 0f,
  val estimatedDriftMs: Float = 0f,
  val isAudioLocked: Boolean = false,
)

@Serializable
data class AnalysisSnapshot(
  val isListening: Boolean = false,
  val isRecording: Boolean = false,
  val inputSourceName: String = "Built-in Microphone",
  val inputSourceType: AudioInputSourceType = AudioInputSourceType.MICROPHONE,
  val sampleRateHz: Int = 44100,
  val inputLevelDb: Float = -60f,
  val rmsLevel: Float = 0f,
  val peakLevel: Float = 0f,
  val isClipping: Boolean = false,
  val isSignalStable: Boolean = false,
  val detectedFrequencyHz: Double = 0.0,
  val detectedMidiNote: Int = 0,
  val detectedNoteName: String = "--",
  val centDeviation: Double = 0.0,
  val pitchConfidence: Float = 0f,
  val detectedBpm: Float = 120f,
  val bpmConfidence: Float = 0f,
  val beatPhase: Float = 0f,
  val currentMeasure: Int = 1,
  val currentBeatInMeasure: Int = 1,
  val detectedKey: String = "--",
  val keyConfidence: Float = 0f,
  val activeChord: ChordDetection? = null,
  val chordHistory: List<ChordDetection> = emptyList(),
  val detectedInstruments: List<DetectedInstrument> = emptyList(),
  val isolatedInstrument: AudioComponentType = AudioComponentType.FULL_MIX,
  val spectrumMagnitudes: List<Float> = emptyList(),
  val waveformSamples: List<Float> = emptyList(),
  val latencyEstimateMs: Float = 0f,
  val cpuProcessingMs: Float = 0f,
  val timestampMs: Long = 0L,
)

@Serializable
data class LyricWord(
  val text: String,
  val startMs: Long,
  val endMs: Long,
  val confidence: Float = 1.0f,
)

@Serializable
enum class LyricsSourceType(val label: String) {
  USER_PROVIDED("User-Provided / Authorized"),
  LIVE_DICTATION("On-Device Speech Dictation"),
  UNAVAILABLE("Transcription Unavailable"),
}

@Serializable
data class LyricLine(
  val id: String,
  val text: String,
  val startMs: Long,
  val endMs: Long,
  val words: List<LyricWord> = emptyList(),
  val confidence: Float = 1.0f,
)

@Serializable
data class LyricsTrack(
  val id: String,
  val title: String,
  val sourceType: LyricsSourceType = LyricsSourceType.UNAVAILABLE,
  val availabilityNotice: String =
    "No verified lyrics loaded. Import authorized LRC/text lyrics or use live vocal dictation.",
  val lines: List<LyricLine> = emptyList(),
)

@Serializable
data class TranscriptionSession(
  val id: String,
  val title: String,
  val artistOrSource: String = "Live Session",
  val tags: List<String> = emptyList(),
  val instrumentProfileId: String,
  val instrumentName: String,
  val tabDocument: TabDocument,
  val lyricsTrack: LyricsTrack? = null,
  val audioUriString: String? = null,
  val localRecordingPath: String? = null,
  val syncOffsetMs: Long = 0L,
  val isFavorite: Boolean = false,
  val createdAtMs: Long = 0L,
  val updatedAtMs: Long = 0L,
)

@Serializable
data class FavoriteSnippet(
  val id: String,
  val title: String,
  val snippetType: SnippetType,
  val summary: String,
  val tabEventJson: String? = null,
  val chordProgression: List<String> = emptyList(),
  val tags: List<String> = emptyList(),
  val createdAtMs: Long = 0L,
)

@Serializable
enum class SnippetType(val label: String) {
  RIFF("Favorite Riff"),
  CHORD_PROGRESSION("Chord Progression"),
  TAB_EXCERPT("Tab Excerpt"),
}
