package com.sonora.core.models

import kotlinx.serialization.Serializable

@Serializable
enum class TabTechnique(val symbol: String, val label: String) {
  NORMAL("", "Normal"),
  HAMMER_ON("h", "Hammer-On"),
  PULL_OFF("p", "Pull-Off"),
  SLIDE_UP("/", "Slide Up"),
  SLIDE_DOWN("\\", "Slide Down"),
  BEND("b", "Bend"),
  VIBRATO("~", "Vibrato"),
  PALM_MUTE("PM", "Palm Mute"),
  HARMONIC("<>", "Harmonic"),
  OPEN_STRING("0", "Open String"),
}

@Serializable
enum class NoteDuration(val beats: Float, val symbol: String, val label: String) {
  WHOLE(4.0f, "W", "Whole"),
  HALF(2.0f, "H", "Half"),
  DOTTED_QUARTER(1.5f, "Q.", "Dotted Quarter"),
  QUARTER(1.0f, "Q", "Quarter"),
  EIGHTH(0.5f, "E", "Eighth"),
  SIXTEENTH(0.25f, "S", "Sixteenth"),
}

@Serializable
data class FingeringCandidate(
  /** 0-based string index matching tuningMidiNotes (0 = lowest pitch string). */
  val stringIndex: Int,
  val fret: Int,
  val midiNote: Int,
  val cost: Float,
)

@Serializable
data class TabNote(
  val id: String,
  val stringIndex: Int,
  val fret: Int,
  val midiNote: Int,
  val velocity: Int = 96,
  val technique: TabTechnique = TabTechnique.NORMAL,
  val bendSemitones: Float = 0f,
  val confidence: Float = 0.85f,
  val alternatives: List<FingeringCandidate> = emptyList(),
  val isUserEdited: Boolean = false,
)

@Serializable
data class TabEvent(
  val id: String,
  val measureIndex: Int,
  val beatInMeasure: Float,
  val startMs: Long,
  val durationMs: Long,
  val rhythmicDuration: NoteDuration = NoteDuration.EIGHTH,
  val notes: List<TabNote>,
  val chordName: String? = null,
  val confidence: Float = 0.85f,
  val isRest: Boolean = false,
)

@Serializable
data class ChordShape(
  val chordName: String,
  val rootNote: String,
  /** Per-string fret (-1 = muted, 0 = open, >0 = fretted), ordered lowest string to highest. */
  val frets: List<Int>,
)

@Serializable
data class TabMeasure(
  val index: Int,
  val startMs: Long,
  val durationMs: Long,
  val timeSignatureNumerator: Int = 4,
  val timeSignatureDenominator: Int = 4,
  val tempoBpm: Float = 120f,
  val chordLabel: String? = null,
  val events: List<TabEvent> = emptyList(),
)

@Serializable
data class TabDocument(
  val id: String,
  val title: String,
  val instrumentProfileId: String,
  val instrumentName: String,
  val tuningMidiNotes: List<Int>,
  val tempoBpm: Float = 120f,
  val timeSignatureNumerator: Int = 4,
  val timeSignatureDenominator: Int = 4,
  val keySignature: String = "C Major",
  val measures: List<TabMeasure> = emptyList(),
  val chordProgression: List<String> = emptyList(),
  val averageConfidence: Float = 0.85f,
  val isAiAssisted: Boolean = false,
  val updatedAtMs: Long = 0L,
) {
  val totalDurationMs: Long
    get() = measures.lastOrNull()?.let { it.startMs + it.durationMs } ?: 0L

  val allEvents: List<TabEvent>
    get() = measures.flatMap { it.events }
}
