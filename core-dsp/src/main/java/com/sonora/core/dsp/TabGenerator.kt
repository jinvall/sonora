package com.sonora.core.dsp

import com.sonora.core.models.ChordShape
import com.sonora.core.models.FingeringCandidate
import com.sonora.core.models.InstrumentProfile
import com.sonora.core.models.MusicTheory
import com.sonora.core.models.NoteDuration
import com.sonora.core.models.TabDocument
import com.sonora.core.models.TabEvent
import com.sonora.core.models.TabMeasure
import com.sonora.core.models.TabNote
import com.sonora.core.models.TabTechnique
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt

data class DetectedNoteEvent(
  val midiNote: Int,
  val startMs: Long,
  val durationMs: Long,
  val velocity: Int = 96,
  val confidence: Float = 0.85f,
  val chordName: String? = null,
  val centBend: Float = 0f,
  val isMutedAttack: Boolean = false,
)

/**
 * Dynamic-programming fretboard mapper and playable tablature generator.
 * Evaluates all valid (string, fret) positions per note and picks ergonomic transitions
 * respecting preferred playing position, open strings, difficulty fret span, and techniques.
 */
class TabGenerator {

  fun enumerateCandidates(
    midiNote: Int,
    profile: InstrumentProfile,
  ): List<FingeringCandidate> {
    val result = mutableListOf<FingeringCandidate>()
    val minPref = profile.playingPosition.minPreferredFret
    val maxPref = profile.playingPosition.maxPreferredFret
    profile.tuningMidiNotes.forEachIndexed { stringIdx, openMidi ->
      val fret = midiNote - openMidi
      if (fret in 0..profile.maxFret) {
        val positionPenalty = when {
          fret == 0 -> -0.35f // Open string bonus
          fret in minPref..maxPref -> 0f
          fret < minPref -> (minPref - fret) * 0.55f
          else -> (fret - maxPref) * 0.55f
        }
        val highFretPenalty = if (fret > 15) (fret - 15) * 0.25f else 0f
        result.add(
          FingeringCandidate(
            stringIndex = stringIdx,
            fret = fret,
            midiNote = midiNote,
            cost = (positionPenalty + highFretPenalty).coerceAtLeast(0f),
          )
        )
      }
    }
    return result.sortedBy { it.cost }
  }

  /**
   * Generates a complete [TabDocument] from a sequence of detected pitch/note events using
   * Viterbi-style minimum-cost pathfinding across consecutive fretboard positions.
   */
  fun generateTabDocument(
    title: String,
    detectedEvents: List<DetectedNoteEvent>,
    profile: InstrumentProfile,
    tempoBpm: Float = 120f,
    keySignature: String = "C Major",
    timeSigNum: Int = 4,
    timeSigDen: Int = 4,
  ): TabDocument {
    val safeTempo = tempoBpm.coerceIn(40f, 240f)
    val beatMs = (60_000f / safeTempo)
    val measureDurationMs = (beatMs * timeSigNum).roundToInt().toLong()

    if (detectedEvents.isEmpty()) {
      return TabDocument(
        id = UUID.randomUUID().toString(),
        title = title,
        instrumentProfileId = profile.id,
        instrumentName = profile.name,
        tuningMidiNotes = profile.tuningMidiNotes,
        tempoBpm = safeTempo,
        timeSignatureNumerator = timeSigNum,
        timeSignatureDenominator = timeSigDen,
        keySignature = keySignature,
        measures = listOf(
          TabMeasure(
            index = 0,
            startMs = 0L,
            durationMs = measureDurationMs,
            timeSignatureNumerator = timeSigNum,
            timeSignatureDenominator = timeSigDen,
            tempoBpm = safeTempo,
          )
        ),
        averageConfidence = 0f,
        updatedAtMs = System.currentTimeMillis(),
      )
    }

    val sorted = detectedEvents.sortedBy { it.startMs }
    val allCandidates = sorted.map { ev ->
      val cands = enumerateCandidates(ev.midiNote, profile)
      if (cands.isNotEmpty()) cands
      else {
        // Clamp out-of-range note by octave shift into playable range so instrument tab remains playable
        val shifted = clampMidiToInstrument(ev.midiNote, profile.tuningMidiNotes, profile.maxFret)
        enumerateCandidates(shifted, profile)
      }
    }

    // Viterbi DP over fretboard positions
    val n = sorted.size
    val dpCost = Array(n) { idx -> FloatArray(allCandidates[idx].size) { Float.POSITIVE_INFINITY } }
    val parent = Array(n) { idx -> IntArray(allCandidates[idx].size) { -1 } }

    for (j in allCandidates[0].indices) {
      dpCost[0][j] = allCandidates[0][j].cost
    }

    val maxSpan = profile.difficulty.maxFretSpan
    for (i in 1 until n) {
      val prevDt = (sorted[i].startMs - sorted[i - 1].startMs).coerceAtLeast(1L)
      for (j in allCandidates[i].indices) {
        val curr = allCandidates[i][j]
        var best = Float.POSITIVE_INFINITY
        var bestPrev = 0
        for (k in allCandidates[i - 1].indices) {
          val prev = allCandidates[i - 1][k]
          val fretJump = if (curr.fret == 0 || prev.fret == 0) 0.5f else abs(curr.fret - prev.fret).toFloat()
          val spanPenalty = if (fretJump > maxSpan && prevDt < 500L) (fretJump - maxSpan) * 1.8f else 0f
          val stringJump = abs(curr.stringIndex - prev.stringIndex) * 0.45f
          val transition = fretJump * 0.7f + spanPenalty + stringJump
          val total = dpCost[i - 1][k] + curr.cost + transition
          if (total < best) {
            best = total
            bestPrev = k
          }
        }
        dpCost[i][j] = best
        parent[i][j] = bestPrev
      }
    }

    // Backtrack optimal path
    val chosenIdx = IntArray(n)
    var lastBest = 0
    var lastMin = Float.POSITIVE_INFINITY
    for (j in allCandidates[n - 1].indices) {
      if (dpCost[n - 1][j] < lastMin) {
        lastMin = dpCost[n - 1][j]
        lastBest = j
      }
    }
    chosenIdx[n - 1] = lastBest
    for (i in n - 1 downTo 1) {
      chosenIdx[i - 1] = parent[i][chosenIdx[i]].coerceAtLeast(0)
    }

    // Map into TabEvents with expressive techniques & measure grouping
    val tabEvents = mutableListOf<TabEvent>()
    val chordsSeen = linkedSetOf<String>()
    var confSum = 0f

    for (i in 0 until n) {
      val ev = sorted[i]
      val cand = allCandidates[i][chosenIdx[i]]
      val prevEv = if (i > 0) sorted[i - 1] else null
      val prevCand = if (i > 0) allCandidates[i - 1][chosenIdx[i - 1]] else null
      val technique = inferTechnique(ev, cand, prevEv, prevCand)

      val measureIdx = (ev.startMs / measureDurationMs).toInt().coerceAtLeast(0)
      val beatInMeasure = ((ev.startMs % measureDurationMs) / beatMs).coerceIn(0f, timeSigNum.toFloat())
      val rhythm = quantizeDuration(ev.durationMs, beatMs)

      val alternatives = allCandidates[i].filter { it != cand }.take(3)
      val note = TabNote(
        id = UUID.randomUUID().toString(),
        stringIndex = cand.stringIndex,
        fret = cand.fret,
        midiNote = cand.midiNote,
        velocity = ev.velocity,
        technique = technique,
        bendSemitones = if (technique == TabTechnique.BEND) abs(ev.centBend / 100f) else 0f,
        confidence = ev.confidence,
        alternatives = alternatives,
      )
      ev.chordName?.let { chordsSeen.add(it) }
      confSum += ev.confidence
      tabEvents.add(
        TabEvent(
          id = UUID.randomUUID().toString(),
          measureIndex = measureIdx,
          beatInMeasure = beatInMeasure,
          startMs = ev.startMs,
          durationMs = ev.durationMs,
          rhythmicDuration = rhythm,
          notes = listOf(note),
          chordName = ev.chordName,
          confidence = ev.confidence,
        )
      )
    }

    val maxMeasureIdx = tabEvents.maxOfOrNull { it.measureIndex } ?: 0
    val measures = (0..maxMeasureIdx).map { mIdx ->
      val mEvents = tabEvents.filter { it.measureIndex == mIdx }
      val dominantChord = mEvents.mapNotNull { it.chordName }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
      TabMeasure(
        index = mIdx,
        startMs = mIdx * measureDurationMs,
        durationMs = measureDurationMs,
        timeSignatureNumerator = timeSigNum,
        timeSignatureDenominator = timeSigDen,
        tempoBpm = safeTempo,
        chordLabel = dominantChord,
        events = mEvents,
      )
    }

    return TabDocument(
      id = UUID.randomUUID().toString(),
      title = title,
      instrumentProfileId = profile.id,
      instrumentName = profile.name,
      tuningMidiNotes = profile.tuningMidiNotes,
      tempoBpm = safeTempo,
      timeSignatureNumerator = timeSigNum,
      timeSignatureDenominator = timeSigDen,
      keySignature = keySignature,
      measures = measures,
      chordProgression = chordsSeen.toList(),
      averageConfidence = (confSum / n).coerceIn(0f, 1f),
      updatedAtMs = System.currentTimeMillis(),
    )
  }

  /** Computes playable chord shapes for a given chord symbol on any tuning. */
  fun generateChordShape(chordSymbol: String, tuningMidiNotes: List<Int>): ChordShape {
    val parsedRoot = parseRootPitchClass(chordSymbol)
    val intervals = when {
      chordSymbol.endsWith("maj7") -> setOf(0, 4, 7, 11)
      chordSymbol.endsWith("m7") -> setOf(0, 3, 7, 10)
      chordSymbol.endsWith("7") -> setOf(0, 4, 7, 10)
      chordSymbol.endsWith("m") -> setOf(0, 3, 7)
      chordSymbol.endsWith("sus4") -> setOf(0, 5, 7)
      chordSymbol.endsWith("sus2") -> setOf(0, 2, 7)
      chordSymbol.endsWith("dim") -> setOf(0, 3, 6)
      chordSymbol.endsWith("5") -> setOf(0, 7)
      else -> setOf(0, 4, 7)
    }
    var hasRoot = false
    val frets = tuningMidiNotes.map { openMidi ->
      var chosen = -1
      for (f in 0..5) {
        val pc = (openMidi + f) % 12
        if (pc in intervals.map { (parsedRoot + it) % 12 }) {
          if (pc == parsedRoot || hasRoot) {
            chosen = f
            if (pc == parsedRoot) hasRoot = true
            break
          }
        }
      }
      chosen
    }
    return ChordShape(
      chordName = chordSymbol,
      rootNote = MusicTheory.NOTE_NAMES_SHARP[parsedRoot],
      frets = frets,
    )
  }

  private fun inferTechnique(
    curr: DetectedNoteEvent,
    currCand: FingeringCandidate,
    prev: DetectedNoteEvent?,
    prevCand: FingeringCandidate?,
  ): TabTechnique {
    if (currCand.fret == 0) return TabTechnique.OPEN_STRING
    if (curr.isMutedAttack) return TabTechnique.PALM_MUTE
    if (abs(curr.centBend) >= 38f) return TabTechnique.BEND
    if (currCand.fret == 12 && curr.durationMs > 450L) return TabTechnique.HARMONIC
    if (prev != null && prevCand != null && prevCand.stringIndex == currCand.stringIndex) {
      val dt = curr.startMs - prev.startMs
      val df = currCand.fret - prevCand.fret
      if (dt in 35L..210L) {
        if (df in 1..3) return TabTechnique.HAMMER_ON
        if (df in -3..-1) return TabTechnique.PULL_OFF
        if (df >= 4) return TabTechnique.SLIDE_UP
        if (df <= -4) return TabTechnique.SLIDE_DOWN
      }
    }
    if (curr.durationMs >= 700L && abs(curr.centBend) in 12f..37f) return TabTechnique.VIBRATO
    return TabTechnique.NORMAL
  }

  private fun quantizeDuration(durationMs: Long, beatMs: Float): NoteDuration {
    val beats = durationMs / beatMs
    return when {
      beats >= 3.0f -> NoteDuration.WHOLE
      beats >= 1.75f -> NoteDuration.HALF
      beats >= 1.25f -> NoteDuration.DOTTED_QUARTER
      beats >= 0.75f -> NoteDuration.QUARTER
      beats >= 0.375f -> NoteDuration.EIGHTH
      else -> NoteDuration.SIXTEENTH
    }
  }

  private fun clampMidiToInstrument(midi: Int, tuning: List<Int>, maxFret: Int): Int {
    val minMidi = tuning.minOrNull() ?: 40
    val maxMidi = (tuning.maxOrNull() ?: 64) + maxFret
    var m = midi
    while (m < minMidi) m += 12
    while (m > maxMidi) m -= 12
    return m.coerceIn(minMidi, maxMidi)
  }

  private fun parseRootPitchClass(symbol: String): Int {
    if (symbol.isEmpty()) return 0
    val two = if (symbol.length >= 2) symbol.substring(0, 2) else ""
    val idxSharp2 = MusicTheory.NOTE_NAMES_SHARP.indexOf(two)
    if (idxSharp2 >= 0) return idxSharp2
    val idxFlat2 = MusicTheory.NOTE_NAMES_FLAT.indexOf(two)
    if (idxFlat2 >= 0) return idxFlat2
    val one = symbol.substring(0, 1)
    return MusicTheory.NOTE_NAMES_SHARP.indexOf(one).coerceAtLeast(0)
  }
}
