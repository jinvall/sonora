package com.sonora.core.dsp

import com.sonora.core.models.ChordDetection
import com.sonora.core.models.MusicTheory
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class KeyEstimate(
  val keyName: String,
  val confidence: Float,
)

/**
 * 12-bin chromagram chord recognizer & Krumhansl-Schmuckler musical key detector.
 * Supports Major, Minor, 7th, Maj7, Min7, Sus2, Sus4, Dim, and Power (5) chords.
 */
class ChordRecognizer(
  private val sampleRateHz: Int = 44100,
  private val fftSize: Int = 4096,
) {
  private data class ChordTemplate(
    val suffix: String,
    val quality: String,
    val intervals: IntArray,
  )

  private val templates = listOf(
    ChordTemplate("", "Major", intArrayOf(0, 4, 7)),
    ChordTemplate("m", "Minor", intArrayOf(0, 3, 7)),
    ChordTemplate("7", "Dominant 7", intArrayOf(0, 4, 7, 10)),
    ChordTemplate("maj7", "Major 7", intArrayOf(0, 4, 7, 11)),
    ChordTemplate("m7", "Minor 7", intArrayOf(0, 3, 7, 10)),
    ChordTemplate("5", "Power", intArrayOf(0, 7)),
    ChordTemplate("sus4", "Sus4", intArrayOf(0, 5, 7)),
    ChordTemplate("sus2", "Sus2", intArrayOf(0, 2, 7)),
    ChordTemplate("dim", "Diminished", intArrayOf(0, 3, 6)),
  )

  // Krumhansl-Schmuckler key profiles
  private val majorProfile = floatArrayOf(6.35f, 2.23f, 3.48f, 2.33f, 4.38f, 4.09f, 2.52f, 5.19f, 2.39f, 3.66f, 2.29f, 2.88f)
  private val minorProfile = floatArrayOf(6.33f, 2.68f, 3.52f, 5.38f, 2.60f, 3.53f, 2.54f, 4.75f, 3.98f, 2.69f, 3.34f, 3.17f)

  private val rollingChroma = FloatArray(12)

  fun resetKeyAccumulator() {
    rollingChroma.fill(0f)
  }

  fun computeChromagram(
    magnitudes: FloatArray,
    a4ReferenceHz: Double = 440.0,
  ): FloatArray {
    val chroma = FloatArray(12)
    val binHz = sampleRateHz.toDouble() / fftSize
    val minBin = (55.0 / binHz).toInt().coerceAtLeast(1)
    val maxBin = (2000.0 / binHz).toInt().coerceAtMost(magnitudes.size - 1)

    for (bin in minBin..maxBin) {
      val mag = magnitudes[bin]
      if (mag <= 1e-4f) continue
      val freq = bin * binHz
      val exactMidi = 69.0 + 12.0 * (ln(freq / a4ReferenceHz) / ln(2.0))
      val pitchClass = ((exactMidi.roundToInt() % 12) + 12) % 12
      // Weight squared magnitude to favor musical peaks over broadband noise
      chroma[pitchClass] += mag * mag
    }

    normalizeInPlace(chroma)
    for (i in 0 until 12) {
      rollingChroma[i] = rollingChroma[i] * 0.96f + chroma[i] * 0.04f
    }
    return chroma
  }

  fun recognizeChord(
    magnitudes: FloatArray,
    a4ReferenceHz: Double = 440.0,
    timestampMs: Long = 0L,
  ): ChordDetection? {
    val chroma = computeChromagram(magnitudes, a4ReferenceHz)
    return recognizeChordFromChroma(chroma, timestampMs)
  }

  fun recognizeChordFromChroma(
    chroma: FloatArray,
    timestampMs: Long = 0L,
  ): ChordDetection? {
    var energy = 0f
    for (v in chroma) energy += v * v
    if (energy < 0.01f) return null

    var bestSymbol = ""
    var bestRoot = ""
    var bestQuality = ""
    var bestScore = -1f
    var secondScore = -1f

    for (root in 0 until 12) {
      val rootName = MusicTheory.NOTE_NAMES_SHARP[root]
      for (template in templates) {
        var dot = 0f
        var templateNorm = 0f
        var penalty = 0f
        val active = BooleanArray(12)
        for (interval in template.intervals) {
          val pc = (root + interval) % 12
          active[pc] = true
          dot += chroma[pc]
          templateNorm += 1f
        }
        for (pc in 0 until 12) {
          if (!active[pc]) penalty += chroma[pc] * 0.35f
        }
        // Slight parsimony bonus for triads over ambiguous power chords when 3rd is present
        val score = ((dot / sqrt(templateNorm)) - penalty).coerceAtLeast(0f)
        if (score > bestScore) {
          secondScore = bestScore
          bestScore = score
          bestSymbol = "$rootName${template.suffix}"
          bestRoot = rootName
          bestQuality = template.quality
        } else if (score > secondScore) {
          secondScore = score
        }
      }
    }

    val margin = (bestScore - secondScore).coerceAtLeast(0f)
    val confidence = (bestScore * 0.75f + margin * 1.2f).coerceIn(0f, 1f)
    if (confidence < 0.25f) return null

    return ChordDetection(
      symbol = bestSymbol,
      root = bestRoot,
      quality = bestQuality,
      confidence = confidence,
      timestampMs = timestampMs,
    )
  }

  fun estimateKey(): KeyEstimate {
    var total = 0f
    for (v in rollingChroma) total += v
    if (total < 1e-4f) return KeyEstimate("--", 0f)

    val normChroma = rollingChroma.copyOf()
    normalizeInPlace(normChroma)

    var bestKey = "C Major"
    var bestCorr = -1f
    var secondCorr = -1f

    for (tonic in 0 until 12) {
      val rootName = MusicTheory.NOTE_NAMES_SHARP[tonic]
      val majScore = pearsonCorrelation(normChroma, majorProfile, tonic)
      if (majScore > bestCorr) {
        secondCorr = bestCorr
        bestCorr = majScore
        bestKey = "$rootName Major"
      } else if (majScore > secondCorr) {
        secondCorr = majScore
      }

      val minScore = pearsonCorrelation(normChroma, minorProfile, tonic)
      if (minScore > bestCorr) {
        secondCorr = bestCorr
        bestCorr = minScore
        bestKey = "$rootName Minor"
      } else if (minScore > secondCorr) {
        secondCorr = minScore
      }
    }

    val confidence = ((bestCorr + 1f) * 0.5f * 0.7f + (bestCorr - secondCorr).coerceAtLeast(0f) * 0.8f).coerceIn(0f, 1f)
    return KeyEstimate(bestKey, confidence)
  }

  private fun pearsonCorrelation(chroma: FloatArray, profile: FloatArray, shift: Int): Float {
    var meanC = 0f
    var meanP = 0f
    for (i in 0 until 12) {
      meanC += chroma[(i + shift) % 12]
      meanP += profile[i]
    }
    meanC /= 12f
    meanP /= 12f

    var num = 0f
    var denC = 0f
    var denP = 0f
    for (i in 0 until 12) {
      val dc = chroma[(i + shift) % 12] - meanC
      val dp = profile[i] - meanP
      num += dc * dp
      denC += dc * dc
      denP += dp * dp
    }
    val denom = sqrt(denC * denP)
    return if (denom > 1e-6f) num / denom else 0f
  }

  private fun normalizeInPlace(arr: FloatArray) {
    var sumSq = 0f
    for (v in arr) sumSq += v * v
    val norm = sqrt(sumSq)
    if (norm > 1e-6f) {
      for (i in arr.indices) arr[i] /= norm
    }
  }
}
