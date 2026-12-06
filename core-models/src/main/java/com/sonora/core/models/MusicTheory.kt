package com.sonora.core.models

import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

/** Music theory utilities supporting adjustable A4 calibration and pitch-to-MIDI mapping. */
object MusicTheory {
  val NOTE_NAMES_SHARP = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
  val NOTE_NAMES_FLAT = listOf("C", "Db", "D", "Eb", "E", "F", "Gb", "G", "Ab", "A", "Bb", "B")

  fun midiToFrequency(midiNote: Int, a4ReferenceHz: Double = 440.0): Double {
    return a4ReferenceHz * 2.0.pow((midiNote - 69) / 12.0)
  }

  fun frequencyToExactMidi(frequencyHz: Double, a4ReferenceHz: Double = 440.0): Double {
    if (frequencyHz <= 0.0 || a4ReferenceHz <= 0.0) return 0.0
    return 69.0 + 12.0 * (ln(frequencyHz / a4ReferenceHz) / ln(2.0))
  }

  fun frequencyToMidiAndCents(
    frequencyHz: Double,
    a4ReferenceHz: Double = 440.0,
  ): Pair<Int, Double> {
    if (frequencyHz <= 0.0) return 0 to 0.0
    val exactMidi = frequencyToExactMidi(frequencyHz, a4ReferenceHz)
    val nearestMidi = exactMidi.roundToInt().coerceIn(0, 127)
    val cents = (exactMidi - nearestMidi) * 100.0
    return nearestMidi to cents
  }

  fun midiToNoteName(midiNote: Int, preferFlats: Boolean = false): String {
    val clamped = midiNote.coerceIn(0, 127)
    val pitchClass = clamped % 12
    val octave = (clamped / 12) - 1
    val names = if (preferFlats) NOTE_NAMES_FLAT else NOTE_NAMES_SHARP
    return "${names[pitchClass]}$octave"
  }

  fun midiToPitchClassName(midiNote: Int, preferFlats: Boolean = false): String {
    val pitchClass = ((midiNote % 12) + 12) % 12
    return if (preferFlats) NOTE_NAMES_FLAT[pitchClass] else NOTE_NAMES_SHARP[pitchClass]
  }
}
