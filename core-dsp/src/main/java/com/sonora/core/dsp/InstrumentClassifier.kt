package com.sonora.core.dsp

import com.sonora.core.models.AudioComponentType
import com.sonora.core.models.DetectedInstrument
import kotlin.math.abs

/**
 * Multi-band spectral timbre classifier + band-focus isolation filter.
 * Transparently outputs confidence scores for Lead Guitar, Rhythm Guitar, Bass, Acoustic,
 * Piano/Keys, Drums/Percussion, Vocals, and Synthesizers based on acoustic features.
 */
class InstrumentClassifier(
  private val sampleRateHz: Int = 44100,
  private val fftSize: Int = 4096,
) {
  private var prevRms = 0f

  fun classify(
    samples: FloatArray,
    magnitudes: FloatArray,
    detectedPitchHz: Double,
    pitchConfidence: Float,
    isOnset: Boolean,
  ): List<DetectedInstrument> {
    val binHz = sampleRateHz.toFloat() / fftSize
    var totalEnergy = 0f
    var subBassEnergy = 0f // 30–140 Hz (Bass / Kick)
    var lowMidEnergy = 0f  // 140–550 Hz (Rhythm Guitar / Piano / Low Vocals)
    var midEnergy = 0f     // 550–2200 Hz (Lead Guitar / Vocals / Keys)
    var presenceEnergy = 0f // 2200–5000 Hz (Vocal formants / Acoustic pick attack / Snare)
    var highEnergy = 0f    // 5000–12000 Hz (Cymbals / Hi-hats / Synth air)
    var weightedFreqSum = 0f

    for (i in 1 until magnitudes.size) {
      val freq = i * binHz
      if (freq > 12000f) break
      val e = magnitudes[i] * magnitudes[i]
      totalEnergy += e
      weightedFreqSum += freq * e
      when {
        freq < 140f -> subBassEnergy += e
        freq < 550f -> lowMidEnergy += e
        freq < 2200f -> midEnergy += e
        freq < 5000f -> presenceEnergy += e
        else -> highEnergy += e
      }
    }

    if (totalEnergy < 1e-7f) {
      return emptyList()
    }

    val centroid = weightedFreqSum / totalEnergy
    var zcr = 0f
    var rms = 0f
    val n = minOf(samples.size, 2048)
    for (i in 1 until n) {
      if ((samples[i] >= 0f) != (samples[i - 1] >= 0f)) zcr += 1f
      rms += samples[i] * samples[i]
    }
    zcr /= n.coerceAtLeast(1)
    val attackSlope = (rms - prevRms).coerceAtLeast(0f)
    prevRms = rms

    val subRatio = subBassEnergy / totalEnergy
    val lowMidRatio = lowMidEnergy / totalEnergy
    val midRatio = midEnergy / totalEnergy
    val presenceRatio = presenceEnergy / totalEnergy
    val highRatio = highEnergy / totalEnergy

    val candidates = mutableListOf<DetectedInstrument>()

    // Bass Guitar
    val bassConf =
      (subRatio * 1.15f + (if (detectedPitchHz in 28.0..180.0 && pitchConfidence > 0.55f) 0.45f else 0f))
        .coerceIn(0f, 0.96f)
    if (bassConf > 0.18f) {
      candidates.add(DetectedInstrument(AudioComponentType.BASS_GUITAR, bassConf, subRatio, bassConf > 0.4f))
    }

    // Lead Guitar
    val leadConf =
      (midRatio * 0.85f + (if (detectedPitchHz in 160.0..1200.0 && pitchConfidence > 0.6f) 0.35f else 0f) +
        (if (centroid in 600f..2600f) 0.15f else 0f)).coerceIn(0f, 0.95f)
    if (leadConf > 0.2f) {
      candidates.add(DetectedInstrument(AudioComponentType.LEAD_GUITAR, leadConf, midRatio, leadConf > 0.42f))
    }

    // Rhythm Guitar
    val rhythmConf =
      (lowMidRatio * 0.85f + midRatio * 0.35f + (if (attackSlope > 0.01f) 0.15f else 0f)).coerceIn(0f, 0.92f)
    if (rhythmConf > 0.2f) {
      candidates.add(DetectedInstrument(AudioComponentType.RHYTHM_GUITAR, rhythmConf, lowMidRatio, rhythmConf > 0.4f))
    }

    // Acoustic Guitar
    val acousticConf =
      ((lowMidRatio + presenceRatio) * 0.65f + (if (isOnset && zcr in 0.04f..0.18f) 0.25f else 0f))
        .coerceIn(0f, 0.9f)
    if (acousticConf > 0.22f) {
      candidates.add(
        DetectedInstrument(AudioComponentType.ACOUSTIC_GUITAR, acousticConf, (lowMidRatio + presenceRatio) * 0.5f, acousticConf > 0.45f)
      )
    }

    // Piano & Keys
    val pianoConf =
      (lowMidRatio * 0.55f + midRatio * 0.45f + (if (pitchConfidence > 0.6f && zcr < 0.08f) 0.2f else 0f))
        .coerceIn(0f, 0.9f)
    if (pianoConf > 0.22f) {
      candidates.add(DetectedInstrument(AudioComponentType.PIANO_KEYS, pianoConf, midRatio, pianoConf > 0.45f))
    }

    // Drums & Percussion
    val drumConf =
      ((if (isOnset) 0.35f else 0f) + highRatio * 1.1f + (if (pitchConfidence < 0.45f && zcr > 0.12f) 0.35f else 0f))
        .coerceIn(0f, 0.94f)
    if (drumConf > 0.18f) {
      candidates.add(DetectedInstrument(AudioComponentType.DRUMS_PERCUSSION, drumConf, highRatio, drumConf > 0.42f))
    }

    // Vocals
    val vocalConf =
      ((midRatio + presenceRatio) * 0.7f + (if (detectedPitchHz in 95.0..650.0 && zcr in 0.03f..0.14f) 0.28f else 0f))
        .coerceIn(0f, 0.92f)
    if (vocalConf > 0.22f) {
      candidates.add(DetectedInstrument(AudioComponentType.VOCALS, vocalConf, presenceRatio, vocalConf > 0.46f))
    }

    // Synthesizer
    val synthConf =
      ((if (highRatio > 0.15f && pitchConfidence > 0.7f) 0.45f else 0f) + midRatio * 0.35f).coerceIn(0f, 0.9f)
    if (synthConf > 0.2f) {
      candidates.add(DetectedInstrument(AudioComponentType.SYNTHESIZER, synthConf, highRatio, synthConf > 0.45f))
    }

    return candidates.sortedByDescending { it.confidence }
  }

  /**
   * Applies a lightweight single-pole biquad/EMA band-focus filter on PCM samples
   * so downstream transcription focuses on the user's selected instrument frequency range.
   */
  fun applyInstrumentFocusFilter(
    input: FloatArray,
    component: AudioComponentType,
    output: FloatArray = FloatArray(input.size),
  ): FloatArray {
    if (component == AudioComponentType.FULL_MIX || component == AudioComponentType.OTHER) {
      input.copyInto(output)
      return output
    }
    val (lowHz, highHz) = when (component) {
      AudioComponentType.BASS_GUITAR -> 28f to 280f
      AudioComponentType.RHYTHM_GUITAR -> 80f to 1600f
      AudioComponentType.LEAD_GUITAR -> 160f to 3600f
      AudioComponentType.ACOUSTIC_GUITAR -> 90f to 4500f
      AudioComponentType.PIANO_KEYS -> 55f to 4200f
      AudioComponentType.VOCALS -> 110f to 3800f
      AudioComponentType.DRUMS_PERCUSSION -> 40f to 10000f
      AudioComponentType.SYNTHESIZER -> 60f to 8000f
      AudioComponentType.FULL_MIX, AudioComponentType.OTHER -> 20f to 12000f
    }
    val dt = 1f / sampleRateHz
    val rcHigh = 1f / (2f * Math.PI.toFloat() * lowHz)
    val alphaHp = rcHigh / (rcHigh + dt)
    val rcLow = 1f / (2f * Math.PI.toFloat() * highHz)
    val alphaLp = dt / (rcLow + dt)

    var prevIn = 0f
    var prevHp = 0f
    var prevLp = 0f
    for (i in input.indices) {
      val x = input[i]
      val hp = alphaHp * (prevHp + x - prevIn)
      prevIn = x
      prevHp = hp
      val lp = prevLp + alphaLp * (hp - prevLp)
      prevLp = lp
      output[i] = lp.coerceIn(-1f, 1f)
    }
    return output
  }
}
