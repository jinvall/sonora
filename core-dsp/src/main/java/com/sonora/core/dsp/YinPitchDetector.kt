package com.sonora.core.dsp

import com.sonora.core.models.MusicTheory
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

data class PitchResult(
  val frequencyHz: Double,
  val midiNote: Int,
  val noteName: String,
  val centDeviation: Double,
  val confidence: Float,
  val rmsLevel: Float,
  val peakLevel: Float,
  val levelDb: Float,
  val isClipping: Boolean,
  val isStable: Boolean,
)

/**
 * Hybrid YIN + FFT harmonic validation pitch detector.
 * Supports low bass fundamentals down to ~22 Hz (8-string F#0 / 5-string B0) up to ~2000 Hz,
 * adjustable A4 calibration, clipping detection, noise-gate filtering, and stability tracking.
 */
class YinPitchDetector(
  private val sampleRateHz: Int = 44100,
  private val frameSize: Int = 4096,
  private val yinThreshold: Float = 0.14f,
) {
  private val maxLag = minOf(frameSize / 2, (sampleRateHz / 22.0).toInt().coerceAtLeast(64))
  private val minLag = (sampleRateHz / 2100.0).toInt().coerceAtLeast(4)
  private val difference = FloatArray(maxLag + 1)
  private val cmndf = FloatArray(maxLag + 1)
  private val fftProcessor = FftProcessor(frameSize)
  private val spectrumBuffer = FloatArray(frameSize / 2)

  private var lastStableFrequency = 0.0
  private var consecutiveStableFrames = 0

  fun resetStability() {
    lastStableFrequency = 0.0
    consecutiveStableFrames = 0
  }

  fun detect(
    samples: FloatArray,
    a4ReferenceHz: Double = 440.0,
    noiseGateDb: Float = -54f,
  ): PitchResult {
    val len = minOf(samples.size, frameSize)
    if (len < 256) {
      return emptyPitchResult()
    }

    var sumSq = 0.0
    var peak = 0f
    var mean = 0.0
    for (i in 0 until len) {
      val s = samples[i]
      mean += s
      val absS = abs(s)
      if (absS > peak) peak = absS
      sumSq += (s * s).toDouble()
    }
    mean /= len

    val rms = sqrt(sumSq / len).toFloat()
    val levelDb = if (rms > 1e-7f) (20.0 * log10(rms.toDouble())).toFloat() else -96f
    val isClipping = peak >= 0.985f

    if (levelDb < noiseGateDb) {
      consecutiveStableFrames = 0
      return PitchResult(
        frequencyHz = 0.0,
        midiNote = 0,
        noteName = "--",
        centDeviation = 0.0,
        confidence = 0f,
        rmsLevel = rms,
        peakLevel = peak,
        levelDb = levelDb,
        isClipping = isClipping,
        isStable = false,
      )
    }

    val effectiveMaxLag = minOf(maxLag, len / 2)
    difference.fill(0f)
    cmndf.fill(1f)

    // Step 1: Difference function (DC-removed)
    for (tau in 1 until effectiveMaxLag) {
      var acc = 0.0
      val limit = len - tau
      for (i in 0 until limit) {
        val d = (samples[i] - mean) - (samples[i + tau] - mean)
        acc += d * d
      }
      difference[tau] = acc.toFloat()
    }

    // Step 2: Cumulative mean normalized difference function (CMNDF)
    cmndf[0] = 1f
    var runningSum = 0f
    for (tau in 1 until effectiveMaxLag) {
      runningSum += difference[tau]
      cmndf[tau] = if (runningSum > 1e-9f) difference[tau] * tau / runningSum else 1f
    }

    // Step 3: Absolute threshold search for first local minimum
    var tauEstimate = -1
    for (tau in minLag until effectiveMaxLag - 1) {
      if (cmndf[tau] < yinThreshold) {
        var bestTau = tau
        while (bestTau + 1 < effectiveMaxLag && cmndf[bestTau + 1] < cmndf[bestTau]) {
          bestTau++
        }
        tauEstimate = bestTau
        break
      }
    }

    // Fallback to global minimum in valid range if threshold not crossed
    var minVal = Float.MAX_VALUE
    var globalMinTau = -1
    if (tauEstimate == -1) {
      for (tau in minLag until effectiveMaxLag - 1) {
        if (cmndf[tau] < minVal) {
          minVal = cmndf[tau]
          globalMinTau = tau
        }
      }
      if (globalMinTau != -1 && minVal < 0.45f) {
        tauEstimate = globalMinTau
      }
    }

    if (tauEstimate == -1) {
      consecutiveStableFrames = 0
      return PitchResult(
        frequencyHz = 0.0,
        midiNote = 0,
        noteName = "--",
        centDeviation = 0.0,
        confidence = 0f,
        rmsLevel = rms,
        peakLevel = peak,
        levelDb = levelDb,
        isClipping = isClipping,
        isStable = false,
      )
    }

    // Step 4: Parabolic interpolation for sub-sample precision
    val betterTau = parabolicInterpolation(cmndf, tauEstimate)
    val rawFrequency = sampleRateHz / betterTau
    val rawConfidence = (1f - cmndf[tauEstimate]).coerceIn(0f, 1f)

    // Step 5: Hybrid FFT harmonic validation (prevents octave/sub-harmonic lock errors)
    fftProcessor.computeMagnitudeSpectrum(samples, 0, spectrumBuffer)
    val validatedFrequency = validateWithHarmonicSpectrum(rawFrequency, spectrumBuffer)
    val finalConfidence =
      if (abs(validatedFrequency - rawFrequency) < rawFrequency * 0.03) {
        rawConfidence
      } else {
        (rawConfidence * 0.88f).coerceIn(0f, 1f)
      }

    val (midi, cents) = MusicTheory.frequencyToMidiAndCents(validatedFrequency, a4ReferenceHz)
    val noteName = MusicTheory.midiToNoteName(midi)

    // Step 6: Temporal stability tracking
    if (finalConfidence >= 0.65f) {
      val ratio =
        if (lastStableFrequency > 0.0) abs(validatedFrequency - lastStableFrequency) / lastStableFrequency
        else 1.0
      if (ratio < 0.025) {
        consecutiveStableFrames++
      } else {
        consecutiveStableFrames = 1
      }
      lastStableFrequency = validatedFrequency
    } else {
      consecutiveStableFrames = 0
    }

    val isStable = finalConfidence >= 0.70f && consecutiveStableFrames >= 2

    return PitchResult(
      frequencyHz = validatedFrequency,
      midiNote = midi,
      noteName = noteName,
      centDeviation = cents,
      confidence = finalConfidence,
      rmsLevel = rms,
      peakLevel = peak,
      levelDb = levelDb,
      isClipping = isClipping,
      isStable = isStable,
    )
  }

  private fun parabolicInterpolation(array: FloatArray, tau: Int): Double {
    if (tau <= 1 || tau >= array.size - 1) return tau.toDouble()
    val s0 = array[tau - 1].toDouble()
    val s1 = array[tau].toDouble()
    val s2 = array[tau + 1].toDouble()
    val denom = 2.0 * (2.0 * s1 - s2 - s0)
    if (abs(denom) < 1e-9) return tau.toDouble()
    val shift = (s2 - s0) / denom
    return (tau + shift.coerceIn(-0.5, 0.5))
  }

  private fun validateWithHarmonicSpectrum(candidateFreq: Double, magnitudes: FloatArray): Double {
    if (candidateFreq <= 0.0) return candidateFreq
    val binHz = sampleRateHz.toDouble() / frameSize
    val f0Bin = (candidateFreq / binHz).toInt().coerceIn(1, magnitudes.size - 2)
    val halfBin = ((candidateFreq * 0.5) / binHz).toInt().coerceIn(1, magnitudes.size - 2)
    val doubleBin = ((candidateFreq * 2.0) / binHz).toInt().coerceIn(1, magnitudes.size - 2)

    val e0 = localPeak(magnitudes, f0Bin)
    val eHalf = localPeak(magnitudes, halfBin)
    val eDouble = localPeak(magnitudes, doubleBin)

    // If sub-harmonic energy is strong (> 65% of f0) and candidate > 90 Hz, true fundamental may be an octave lower
    if (candidateFreq > 90.0 && eHalf > e0 * 0.72f && eHalf > 0.01f) {
      return candidateFreq * 0.5
    }
    // If f0 is weak noise and 2*f0 dominates overwhelmingly (> 4x) for high notes, check octave up
    if (candidateFreq < 120.0 && e0 < 0.004f && eDouble > max(0.02f, e0 * 6f)) {
      return candidateFreq * 2.0
    }
    return candidateFreq
  }

  private fun localPeak(magnitudes: FloatArray, center: Int): Float {
    val start = (center - 2).coerceAtLeast(0)
    val end = (center + 2).coerceAtMost(magnitudes.size - 1)
    var best = 0f
    for (i in start..end) {
      if (magnitudes[i] > best) best = magnitudes[i]
    }
    return best
  }

  private fun emptyPitchResult() =
    PitchResult(
      frequencyHz = 0.0,
      midiNote = 0,
      noteName = "--",
      centDeviation = 0.0,
      confidence = 0f,
      rmsLevel = 0f,
      peakLevel = 0f,
      levelDb = -96f,
      isClipping = false,
      isStable = false,
    )
}
