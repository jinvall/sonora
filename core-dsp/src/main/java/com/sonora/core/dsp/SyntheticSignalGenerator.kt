package com.sonora.core.dsp

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Deterministic synthetic audio signal generator used for calibration, unit testing,
 * and DSP verification across pitches, chords, tempos, and noisy environments.
 */
object SyntheticSignalGenerator {

  fun sineWave(
    frequencyHz: Double,
    durationSec: Double,
    sampleRateHz: Int = 44100,
    amplitude: Float = 0.6f,
  ): FloatArray {
    val count = (durationSec * sampleRateHz).toInt()
    return FloatArray(count) { i ->
      (amplitude * sin(2.0 * PI * frequencyHz * i / sampleRateHz)).toFloat()
    }
  }

  fun pluckedStringHarmonicWave(
    fundamentalHz: Double,
    durationSec: Double,
    sampleRateHz: Int = 44100,
    amplitude: Float = 0.7f,
    noiseLevel: Float = 0f,
    seed: Int = 42,
  ): FloatArray {
    val count = (durationSec * sampleRateHz).toInt()
    val rng = Random(seed)
    return FloatArray(count) { i ->
      val t = i.toDouble() / sampleRateHz
      val env = exp(-t * 2.2)
      val h1 = sin(2.0 * PI * fundamentalHz * t)
      val h2 = 0.45 * sin(2.0 * PI * fundamentalHz * 2.0 * t)
      val h3 = 0.22 * sin(2.0 * PI * fundamentalHz * 3.0 * t)
      val h4 = 0.10 * sin(2.0 * PI * fundamentalHz * 4.0 * t)
      val clean = amplitude * env * (h1 + h2 + h3 + h4) / 1.5
      val noise = if (noiseLevel > 0f) (rng.nextFloat() * 2f - 1f) * noiseLevel else 0f
      (clean + noise).toFloat().coerceIn(-1f, 1f)
    }
  }

  fun polyphonicChordWave(
    frequenciesHz: List<Double>,
    durationSec: Double,
    sampleRateHz: Int = 44100,
    amplitude: Float = 0.6f,
  ): FloatArray {
    val count = (durationSec * sampleRateHz).toInt()
    val scale = amplitude / frequenciesHz.size.coerceAtLeast(1)
    return FloatArray(count) { i ->
      val t = i.toDouble() / sampleRateHz
      var sum = 0.0
      for (f in frequenciesHz) {
        sum += sin(2.0 * PI * f * t) + 0.35 * sin(2.0 * PI * f * 2.0 * t)
      }
      (sum * scale).toFloat().coerceIn(-1f, 1f)
    }
  }

  fun clickTrack(
    bpm: Float,
    durationSec: Double,
    sampleRateHz: Int = 44100,
  ): FloatArray {
    val count = (durationSec * sampleRateHz).toInt()
    val out = FloatArray(count)
    val intervalSamples = (sampleRateHz * 60f / bpm).toInt().coerceAtLeast(1)
    val clickSamples = (sampleRateHz * 0.025).toInt()
    var pos = 0
    while (pos < count) {
      for (j in 0 until clickSamples) {
        if (pos + j >= count) break
        val t = j.toDouble() / sampleRateHz
        val env = exp(-t * 140.0)
        out[pos + j] = (0.85 * env * sin(2.0 * PI * 1100.0 * t)).toFloat()
      }
      pos += intervalSamples
    }
    return out
  }
}
