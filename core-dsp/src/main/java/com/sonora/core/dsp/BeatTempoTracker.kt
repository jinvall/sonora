package com.sonora.core.dsp

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

data class BeatAnalysisResult(
  val bpm: Float,
  val confidence: Float,
  val isOnset: Boolean,
  val onsetStrength: Float,
  val beatPhase: Float,
  val currentBeatNumber: Int,
  val currentMeasure: Int,
  val beatInMeasure: Int,
)

/**
 * Real-time spectral flux onset detector and autocorrelation BPM tracker.
 * Adapts continuously to tempo changes and tracks measure/beat phase.
 */
class BeatTempoTracker(
  private val sampleRateHz: Int = 44100,
  private val hopSize: Int = 1024,
  private val timeSignatureNumerator: Int = 4,
) {
  private val frameRateHz = sampleRateHz.toFloat() / hopSize
  private val historyCapacity = (frameRateHz * 8f).toInt().coerceAtLeast(128) // 8-second rolling window
  private val onsetHistory = FloatArray(historyCapacity)
  private var historyWriteIdx = 0
  private var historyCount = 0

  private var prevSpectrum = FloatArray(1024)
  private var currentBpm = 120f
  private var bpmConfidence = 0f
  private var beatPhase = 0f
  private var totalBeats = 0
  private var lastOnsetFrame = -100
  private var frameCounter = 0

  fun reset() {
    onsetHistory.fill(0f)
    historyWriteIdx = 0
    historyCount = 0
    prevSpectrum.fill(0f)
    currentBpm = 120f
    bpmConfidence = 0f
    beatPhase = 0f
    totalBeats = 0
    lastOnsetFrame = -100
    frameCounter = 0
  }

  fun processSpectrumFrame(magnitudes: FloatArray): BeatAnalysisResult {
    if (prevSpectrum.size != magnitudes.size) {
      prevSpectrum = FloatArray(magnitudes.size)
    }

    // Half-wave rectified spectral flux
    var flux = 0f
    for (i in magnitudes.indices) {
      val diff = magnitudes[i] - prevSpectrum[i]
      if (diff > 0f) flux += diff
      prevSpectrum[i] = magnitudes[i]
    }

    onsetHistory[historyWriteIdx] = flux
    historyWriteIdx = (historyWriteIdx + 1) % historyCapacity
    if (historyCount < historyCapacity) historyCount++
    frameCounter++

    // Adaptive peak threshold over recent 16 frames
    val localMean = computeRecentMean(16)
    val localThreshold = max(0.08f, localMean * 1.65f)
    val minInterOnsetFrames = (frameRateHz * 0.11f).toInt().coerceAtLeast(3) // max ~545 notes/min
    val isOnset = flux > localThreshold && (frameCounter - lastOnsetFrame) >= minInterOnsetFrames
    if (isOnset) {
      lastOnsetFrame = frameCounter
    }

    // Re-estimate BPM periodically via autocorrelation on the onset envelope
    if (historyCount >= (frameRateHz * 2.5f).toInt() && frameCounter % 8 == 0) {
      estimateTempoFromHistory()
    }

    // Advance beat phase and phase-lock gently toward detected strong onsets
    val beatsPerFrame = (currentBpm / 60f) / frameRateHz
    beatPhase += beatsPerFrame
    if (isOnset && bpmConfidence > 0.35f) {
      // Gentle phase correction (PLL) when onset falls near beat boundary
      if (beatPhase > 0.82f) {
        beatPhase = 1.0f
      } else if (beatPhase < 0.18f) {
        beatPhase = 0f
      }
    }
    if (beatPhase >= 1f) {
      beatPhase -= 1f
      totalBeats++
    }

    val measure = (totalBeats / timeSignatureNumerator) + 1
    val beatInMeasure = (totalBeats % timeSignatureNumerator) + 1

    return BeatAnalysisResult(
      bpm = currentBpm,
      confidence = bpmConfidence,
      isOnset = isOnset,
      onsetStrength = flux,
      beatPhase = beatPhase,
      currentBeatNumber = totalBeats,
      currentMeasure = measure,
      beatInMeasure = beatInMeasure,
    )
  }

  /** Batch BPM estimation for an offline audio buffer using spectral flux + autocorrelation. */
  fun estimateBpmOffline(
    samples: FloatArray,
    fftSize: Int = 2048,
    hop: Int = 1024,
  ): Pair<Float, Float> {
    if (samples.size < fftSize * 4) return 120f to 0f
    val fft = FftProcessor(fftSize)
    val prev = FloatArray(fftSize / 2)
    val curr = FloatArray(fftSize / 2)
    val fluxList = ArrayList<Float>((samples.size - fftSize) / hop + 1)

    var pos = 0
    while (pos + fftSize <= samples.size) {
      fft.computeMagnitudeSpectrum(samples, pos, curr)
      var flux = 0f
      for (i in curr.indices) {
        val d = curr[i] - prev[i]
        if (d > 0f) flux += d
        prev[i] = curr[i]
      }
      fluxList.add(flux)
      pos += hop
    }

    if (fluxList.size < 20) return 120f to 0f
    val fluxArray = FloatArray(fluxList.size) { fluxList[it] }
    return autocorrelateTempo(fluxArray, fluxArray.size, sampleRateHz.toFloat() / hop)
  }

  private fun computeRecentMean(window: Int): Float {
    val count = minOf(window, historyCount)
    if (count == 0) return 0f
    var sum = 0f
    for (i in 0 until count) {
      val idx = (historyWriteIdx - 1 - i + historyCapacity) % historyCapacity
      sum += onsetHistory[idx]
    }
    return sum / count
  }

  private fun estimateTempoFromHistory() {
    val linear = FloatArray(historyCount)
    val start = (historyWriteIdx - historyCount + historyCapacity) % historyCapacity
    for (i in 0 until historyCount) {
      linear[i] = onsetHistory[(start + i) % historyCapacity]
    }
    val (estBpm, conf) = autocorrelateTempo(linear, historyCount, frameRateHz)
    if (conf > 0.25f) {
      // Smoothly adapt to tempo changes while allowing true shifts
      currentBpm = if (abs(estBpm - currentBpm) > 12f && conf > 0.55f) {
        estBpm
      } else {
        currentBpm * 0.7f + estBpm * 0.3f
      }
      bpmConfidence = conf
    }
  }

  private fun autocorrelateTempo(
    flux: FloatArray,
    length: Int,
    effFrameRate: Float,
  ): Pair<Float, Float> {
    // Smooth onset envelope with [0.2, 0.6, 0.2] kernel so sub-frame impulse timing aligns smoothly
    val smoothed = FloatArray(length)
    for (i in 0 until length) {
      val prev = if (i > 0) flux[i - 1] else flux[i]
      val next = if (i + 1 < length) flux[i + 1] else flux[i]
      smoothed[i] = 0.2f * prev + 0.6f * flux[i] + 0.2f * next
    }

    var mean = 0f
    for (i in 0 until length) mean += smoothed[i]
    mean /= length

    val centered = FloatArray(length) { max(0f, smoothed[it] - mean) }
    var energy = 0f
    for (i in 0 until length) {
      energy += centered[i] * centered[i]
    }
    if (energy < 1e-6f) return currentBpm to 0f
    val meanEnergy = energy / length

    val minLag = (effFrameRate * 60f / 210f).toInt().coerceAtLeast(2)
    val maxLag = (effFrameRate * 60f / 45f).toInt().coerceAtMost(length / 2)
    if (minLag >= maxLag) return currentBpm to 0f

    val rawScores = FloatArray(maxLag + 1)
    val weightedScores = FloatArray(maxLag + 1)
    var bestLag = minLag
    var bestWeighted = -1f

    for (lag in minLag..maxLag) {
      var corr = 0f
      val count = length - lag
      for (i in 0 until count) {
        corr += centered[i] * centered[i + lag]
      }
      val norm = (corr / count) / meanEnergy
      rawScores[lag] = norm

      val candidateBpm = 60f * effFrameRate / lag
      val tempoWeight = when {
        candidateBpm in 75f..165f -> 1.0f
        candidateBpm in 55f..190f -> 0.85f
        else -> 0.72f
      }
      val weighted = norm * tempoWeight
      weightedScores[lag] = weighted
      if (weighted > bestWeighted) {
        bestWeighted = weighted
        bestLag = lag
      }
    }

    // Subharmonic guard: if bestLag corresponds to a slow half-tempo (< 85 BPM),
    // check whether half the lag (double BPM) has strong correlation in the canonical 75..170 BPM range.
    val initialBpm = 60f * effFrameRate / bestLag
    if (initialBpm < 85f) {
      val halfLagCenter = (bestLag / 2f).roundToInt()
      var bestHalfLag = -1
      var bestHalfRaw = -1f
      for (dl in -1..1) {
        val candidateLag = halfLagCenter + dl
        if (candidateLag in minLag..maxLag && rawScores[candidateLag] > bestHalfRaw) {
          bestHalfRaw = rawScores[candidateLag]
          bestHalfLag = candidateLag
        }
      }
      if (bestHalfLag > 0) {
        val doubleBpm = 60f * effFrameRate / bestHalfLag
        if (doubleBpm in 75f..170f && bestHalfRaw >= rawScores[bestLag] * 0.55f) {
          bestLag = bestHalfLag
          bestWeighted = weightedScores[bestHalfLag]
        }
      }
    }

    // Parabolic interpolation around bestLag for sub-frame BPM accuracy
    var refinedLag = bestLag.toFloat()
    if (bestLag in (minLag + 1) until maxLag) {
      val sPrev = rawScores[bestLag - 1]
      val sCurr = rawScores[bestLag]
      val sNext = rawScores[bestLag + 1]
      val denom = 2f * (sPrev - 2f * sCurr + sNext)
      if (abs(denom) > 1e-6f) {
        val shift = ((sPrev - sNext) / denom).coerceIn(-0.5f, 0.5f)
        refinedLag += shift
      }
    }

    val rawBpm = (60f * effFrameRate / refinedLag).roundToInt().toFloat().coerceIn(45f, 210f)
    val confidence = (rawScores[bestLag] * 1.4f).coerceIn(0f, 1f)
    return rawBpm to confidence
  }
}
