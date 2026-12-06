package com.sonora.core.models

import kotlinx.serialization.Serializable

@Serializable
enum class InstrumentType(val displayName: String, val defaultStringCount: Int, val maxFret: Int) {
  GUITAR_6("6-String Guitar", 6, 24),
  GUITAR_7("7-String Guitar", 7, 24),
  GUITAR_8("8-String Guitar", 8, 24),
  BASS_4("4-String Bass", 4, 24),
  BASS_5("5-String Bass", 5, 24),
  BASS_6("6-String Bass", 6, 24),
  UKULELE("Ukulele", 4, 18),
  CUSTOM("Custom Stringed", 6, 24),
}

@Serializable
enum class NotationMode(val label: String) {
  TABLATURE("Tablature"),
  STANDARD_NOTATION("Standard"),
  CHORD_CHARTS("Chords"),
  COMBINED("Combined"),
}

@Serializable
enum class PlayingPosition(val label: String, val minPreferredFret: Int, val maxPreferredFret: Int) {
  OPEN("Open (0–5)", 0, 5),
  MID_NECK("Mid Neck (5–12)", 5, 12),
  UPPER_NECK("Upper Neck (12–22)", 12, 22),
  ANY("Full Fretboard", 0, 24),
}

@Serializable
enum class DifficultyLevel(val label: String, val maxFretSpan: Int) {
  BEGINNER("Beginner", 3),
  INTERMEDIATE("Intermediate", 4),
  ADVANCED("Advanced", 6),
}

@Serializable
enum class EffectsPreset(val label: String) {
  CLEAN("Clean DI"),
  WARM_ACOUSTIC("Warm Acoustic"),
  CRUNCH_OVERDRIVE("Crunch Drive"),
  HIGH_GAIN("Lead Gain"),
  SYNTH_PAD("Poly Synth"),
}

@Serializable
data class TuningPreset(
  val id: String,
  val name: String,
  val instrumentType: InstrumentType,
  /** Ordered from lowest-pitched string (index 0) to highest-pitched string (last index). */
  val stringMidiNotes: List<Int>,
  val description: String = "",
) {
  fun stringLabels(): List<String> = stringMidiNotes.map { MusicTheory.midiToNoteName(it) }
}

@Serializable
data class InstrumentProfile(
  val id: String,
  val name: String,
  val instrumentType: InstrumentType,
  val stringCount: Int,
  /** Ordered lowest string (e.g. Low E2 = 40) to highest string (e.g. High E4 = 64). */
  val tuningMidiNotes: List<Int>,
  val tuningName: String,
  val notationMode: NotationMode = NotationMode.COMBINED,
  val playingPosition: PlayingPosition = PlayingPosition.OPEN,
  val difficulty: DifficultyLevel = DifficultyLevel.INTERMEDIATE,
  val maxFret: Int = instrumentType.maxFret,
  val sampleRateHz: Int = 44100,
  val noiseGateDb: Float = -52f,
  val midiChannel: Int = 1,
  val midiProgram: Int = 25, // General MIDI Acoustic/Steel Guitar
  val effectsPreset: EffectsPreset = EffectsPreset.CLEAN,
  val showChordDiagrams: Boolean = true,
  val showNoteNames: Boolean = false,
  val isDefault: Boolean = false,
  val isFavorite: Boolean = false,
  val updatedAtMs: Long = 0L,
)

object BuiltInTunings {
  val STANDARD_E_GUITAR =
    TuningPreset(
      id = "guitar_6_standard",
      name = "Standard E (E A D G B E)",
      instrumentType = InstrumentType.GUITAR_6,
      stringMidiNotes = listOf(40, 45, 50, 55, 59, 64),
      description = "Standard 6-string guitar tuning",
    )
  val DROP_D_GUITAR =
    TuningPreset(
      id = "guitar_6_drop_d",
      name = "Drop D (D A D G B E)",
      instrumentType = InstrumentType.GUITAR_6,
      stringMidiNotes = listOf(38, 45, 50, 55, 59, 64),
      description = "Dropped 6th string for rock and acoustic",
    )
  val DADGAD_ACOUSTIC =
    TuningPreset(
      id = "guitar_6_dadgad",
      name = "DADGAD Acoustic",
      instrumentType = InstrumentType.GUITAR_6,
      stringMidiNotes = listOf(38, 45, 50, 55, 57, 62),
      description = "Celtic modal acoustic tuning",
    )
  val DROP_C_GUITAR =
    TuningPreset(
      id = "guitar_6_drop_c",
      name = "Drop C (C G C F A D)",
      instrumentType = InstrumentType.GUITAR_6,
      stringMidiNotes = listOf(36, 43, 48, 53, 57, 62),
      description = "Low heavy tuning a whole step down with Drop C",
    )
  val OPEN_G_GUITAR =
    TuningPreset(
      id = "guitar_6_open_g",
      name = "Open G (D G D G B D)",
      instrumentType = InstrumentType.GUITAR_6,
      stringMidiNotes = listOf(38, 43, 50, 55, 59, 62),
      description = "Open G major slide and blues tuning",
    )
  val SEVEN_STRING_STANDARD =
    TuningPreset(
      id = "guitar_7_standard",
      name = "7-String Standard (B E A D G B E)",
      instrumentType = InstrumentType.GUITAR_7,
      stringMidiNotes = listOf(35, 40, 45, 50, 55, 59, 64),
      description = "Standard 7-string extended range guitar",
    )
  val EIGHT_STRING_STANDARD =
    TuningPreset(
      id = "guitar_8_standard",
      name = "8-String Standard (F# B E A D G B E)",
      instrumentType = InstrumentType.GUITAR_8,
      stringMidiNotes = listOf(30, 35, 40, 45, 50, 55, 59, 64),
      description = "Standard 8-string extended range guitar",
    )
  val BASS_4_STANDARD =
    TuningPreset(
      id = "bass_4_standard",
      name = "4-String Bass (E A D G)",
      instrumentType = InstrumentType.BASS_4,
      stringMidiNotes = listOf(28, 33, 38, 43),
      description = "Standard 4-string bass tuning",
    )
  val BASS_5_STANDARD =
    TuningPreset(
      id = "bass_5_standard",
      name = "5-String Bass (B E A D G)",
      instrumentType = InstrumentType.BASS_5,
      stringMidiNotes = listOf(23, 28, 33, 38, 43),
      description = "5-string bass with low B0",
    )
  val BASS_6_STANDARD =
    TuningPreset(
      id = "bass_6_standard",
      name = "6-String Bass (B E A D G C)",
      instrumentType = InstrumentType.BASS_6,
      stringMidiNotes = listOf(23, 28, 33, 38, 43, 48),
      description = "6-string bass with low B and high C",
    )
  val UKULELE_STANDARD =
    TuningPreset(
      id = "ukulele_standard",
      name = "Ukulele Standard (G4 C4 E4 A4)",
      instrumentType = InstrumentType.UKULELE,
      stringMidiNotes = listOf(67, 60, 64, 69),
      description = "Reentrant standard soprano/concert/tenor ukulele",
    )

  val ALL: List<TuningPreset> =
    listOf(
      STANDARD_E_GUITAR,
      DROP_D_GUITAR,
      DADGAD_ACOUSTIC,
      DROP_C_GUITAR,
      OPEN_G_GUITAR,
      SEVEN_STRING_STANDARD,
      EIGHT_STRING_STANDARD,
      BASS_4_STANDARD,
      BASS_5_STANDARD,
      BASS_6_STANDARD,
      UKULELE_STANDARD,
    )

  fun defaultProfiles(nowMs: Long = System.currentTimeMillis()): List<InstrumentProfile> =
    listOf(
      InstrumentProfile(
        id = "profile_standard_guitar",
        name = "Standard E Guitar",
        instrumentType = InstrumentType.GUITAR_6,
        stringCount = 6,
        tuningMidiNotes = STANDARD_E_GUITAR.stringMidiNotes,
        tuningName = STANDARD_E_GUITAR.name,
        notationMode = NotationMode.COMBINED,
        playingPosition = PlayingPosition.OPEN,
        difficulty = DifficultyLevel.INTERMEDIATE,
        effectsPreset = EffectsPreset.CLEAN,
        midiChannel = 1,
        midiProgram = 25,
        isDefault = true,
        isFavorite = true,
        updatedAtMs = nowMs,
      ),
      InstrumentProfile(
        id = "profile_drop_d",
        name = "Drop D Guitar",
        instrumentType = InstrumentType.GUITAR_6,
        stringCount = 6,
        tuningMidiNotes = DROP_D_GUITAR.stringMidiNotes,
        tuningName = DROP_D_GUITAR.name,
        notationMode = NotationMode.TABLATURE,
        playingPosition = PlayingPosition.OPEN,
        difficulty = DifficultyLevel.INTERMEDIATE,
        effectsPreset = EffectsPreset.CRUNCH_OVERDRIVE,
        midiChannel = 1,
        midiProgram = 29,
        updatedAtMs = nowMs,
      ),
      InstrumentProfile(
        id = "profile_dadgad",
        name = "DADGAD Acoustic",
        instrumentType = InstrumentType.GUITAR_6,
        stringCount = 6,
        tuningMidiNotes = DADGAD_ACOUSTIC.stringMidiNotes,
        tuningName = DADGAD_ACOUSTIC.name,
        notationMode = NotationMode.COMBINED,
        playingPosition = PlayingPosition.OPEN,
        difficulty = DifficultyLevel.INTERMEDIATE,
        effectsPreset = EffectsPreset.WARM_ACOUSTIC,
        midiChannel = 2,
        midiProgram = 24,
        updatedAtMs = nowMs,
      ),
      InstrumentProfile(
        id = "profile_7_string",
        name = "Seven-String Guitar",
        instrumentType = InstrumentType.GUITAR_7,
        stringCount = 7,
        tuningMidiNotes = SEVEN_STRING_STANDARD.stringMidiNotes,
        tuningName = SEVEN_STRING_STANDARD.name,
        notationMode = NotationMode.TABLATURE,
        playingPosition = PlayingPosition.MID_NECK,
        difficulty = DifficultyLevel.ADVANCED,
        effectsPreset = EffectsPreset.HIGH_GAIN,
        midiChannel = 3,
        midiProgram = 30,
        updatedAtMs = nowMs,
      ),
      InstrumentProfile(
        id = "profile_standard_bass",
        name = "Standard Bass",
        instrumentType = InstrumentType.BASS_4,
        stringCount = 4,
        tuningMidiNotes = BASS_4_STANDARD.stringMidiNotes,
        tuningName = BASS_4_STANDARD.name,
        notationMode = NotationMode.TABLATURE,
        playingPosition = PlayingPosition.OPEN,
        difficulty = DifficultyLevel.INTERMEDIATE,
        effectsPreset = EffectsPreset.CLEAN,
        midiChannel = 4,
        midiProgram = 33,
        updatedAtMs = nowMs,
      ),
      InstrumentProfile(
        id = "profile_drop_c",
        name = "Drop C Guitar",
        instrumentType = InstrumentType.GUITAR_6,
        stringCount = 6,
        tuningMidiNotes = DROP_C_GUITAR.stringMidiNotes,
        tuningName = DROP_C_GUITAR.name,
        notationMode = NotationMode.TABLATURE,
        playingPosition = PlayingPosition.OPEN,
        difficulty = DifficultyLevel.ADVANCED,
        effectsPreset = EffectsPreset.HIGH_GAIN,
        midiChannel = 5,
        midiProgram = 30,
        updatedAtMs = nowMs,
      ),
    )
}
