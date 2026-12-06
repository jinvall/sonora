package com.sonora.core.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import com.sonora.core.models.EffectsPreset
import com.sonora.core.models.InstrumentType
import com.sonora.core.models.MusicTheory
import com.sonora.core.models.TabDocument
import com.sonora.core.models.TabTechnique
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Virtual instrument synthesis engine and tab playback renderer.
 * Uses Karplus-Strong physical modeling for plucked strings (guitar, bass, ukulele)
 * and additive synthesis for piano/synth voices, playing back via low-latency [AudioTrack].
 */
class InstrumentSynthEngine(private val sampleRateHz: Int = 44100) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private var playbackJob: Job? = null
  private val rng = Random(7)

  fun synthesizeNoteSamples(
    midiNote: Int,
    durationSec: Float,
    velocity: Int = 96,
    instrumentType: InstrumentType = InstrumentType.GUITAR_6,
    effectsPreset: EffectsPreset = EffectsPreset.CLEAN,
    technique: TabTechnique = TabTechnique.NORMAL,
    a4ReferenceHz: Double = 440.0,
  ): FloatArray {
    val freq = MusicTheory.midiToFrequency(midiNote, a4ReferenceHz)
    val totalSamples = (durationSec * sampleRateHz).toInt().coerceAtLeast(512)
    val out = FloatArray(totalSamples)
    val amp = (velocity / 127f).coerceIn(0.15f, 1.0f)

    if (effectsPreset == EffectsPreset.SYNTH_PAD) {
      // Polyphonic detuned saw/sine synth voice
      for (i in 0 until totalSamples) {
        val t = i.toDouble() / sampleRateHz
        val env = (1.0 - exp(-t * 45.0)) * exp(-t * 1.8)
        val s1 = sin(2.0 * PI * freq * t)
        val s2 = 0.5 * sin(2.0 * PI * (freq * 1.003) * t)
        val s3 = 0.3 * sin(2.0 * PI * (freq * 2.0) * t)
        out[i] = (amp * 0.5f * env * (s1 + s2 + s3)).toFloat().coerceIn(-1f, 1f)
      }
      return out
    }

    // Karplus-Strong plucked string physical model
    val period = (sampleRateHz / freq).toInt().coerceIn(8, 2400)
    val delayLine = FloatArray(period)
    val isHarmonic = technique == TabTechnique.HARMONIC
    for (i in 0 until period) {
      val noise = rng.nextFloat() * 2f - 1f
      val fundamental = sin(2.0 * PI * i / period).toFloat()
      delayLine[i] = if (isHarmonic) {
        0.5f * sin(4.0 * PI * i / period).toFloat() + 0.3f * noise
      } else {
        0.55f * noise + 0.45f * fundamental
      }
    }

    val damping = when {
      technique == TabTechnique.PALM_MUTE -> 0.945f
      instrumentType in listOf(InstrumentType.BASS_4, InstrumentType.BASS_5, InstrumentType.BASS_6) -> 0.996f
      effectsPreset == EffectsPreset.WARM_ACOUSTIC -> 0.993f
      else -> 0.995f
    }

    var ptr = 0
    for (i in 0 until totalSamples) {
      val nextPtr = (ptr + 1) % period
      val filtered = damping * 0.5f * (delayLine[ptr] + delayLine[nextPtr])
      delayLine[ptr] = filtered
      var sample = filtered * amp * 1.25f

      if (effectsPreset == EffectsPreset.CRUNCH_OVERDRIVE || effectsPreset == EffectsPreset.HIGH_GAIN) {
        val drive = if (effectsPreset == EffectsPreset.HIGH_GAIN) 4.2f else 2.2f
        sample = kotlin.math.tanh((sample * drive).toDouble()).toFloat() * 0.65f
      }
      out[i] = sample.coerceIn(-1f, 1f)
      ptr = nextPtr
    }
    return out
  }

  /** Renders an entire [TabDocument] into a mono PCM FloatArray for offline playback or WAV export. */
  fun renderTabDocumentToPcm(
    document: TabDocument,
    instrumentType: InstrumentType = InstrumentType.GUITAR_6,
    effectsPreset: EffectsPreset = EffectsPreset.CLEAN,
    a4ReferenceHz: Double = 440.0,
    includeMetronome: Boolean = false,
  ): FloatArray {
    val totalMs = document.totalDurationMs.coerceAtLeast(2000L)
    val totalSamples = ((totalMs / 1000.0) * sampleRateHz).toInt() + sampleRateHz
    val mix = FloatArray(totalSamples)

    for (event in document.allEvents) {
      val startSample = ((event.startMs / 1000.0) * sampleRateHz).toInt().coerceAtLeast(0)
      val durSec = (event.durationMs / 1000f).coerceIn(0.18f, 2.5f)
      for (note in event.notes) {
        val noteSamples = synthesizeNoteSamples(
          midiNote = note.midiNote,
          durationSec = durSec,
          velocity = note.velocity,
          instrumentType = instrumentType,
          effectsPreset = effectsPreset,
          technique = note.technique,
          a4ReferenceHz = a4ReferenceHz,
        )
        for (i in noteSamples.indices) {
          val dst = startSample + i
          if (dst < mix.size) {
            mix[dst] = (mix[dst] + noteSamples[i] * 0.65f).coerceIn(-1f, 1f)
          }
        }
      }
    }

    if (includeMetronome) {
      val beatMs = (60_000.0 / document.tempoBpm.coerceAtLeast(40f))
      var tMs = 0.0
      var beatIdx = 0
      while (tMs < totalMs) {
        val start = ((tMs / 1000.0) * sampleRateHz).toInt()
        val clickFreq = if (beatIdx % document.timeSignatureNumerator == 0) 1320.0 else 880.0
        val clickLen = (sampleRateHz * 0.03).toInt()
        for (i in 0 until clickLen) {
          val dst = start + i
          if (dst < mix.size) {
            val env = exp(-i / (sampleRateHz * 0.006))
            mix[dst] = (mix[dst] + 0.35 * env * sin(2.0 * PI * clickFreq * i / sampleRateHz)).toFloat().coerceIn(-1f, 1f)
          }
        }
        tMs += beatMs
        beatIdx++
      }
    }
    return mix
  }

  fun playSingleNote(
    midiNote: Int,
    instrumentType: InstrumentType = InstrumentType.GUITAR_6,
    effectsPreset: EffectsPreset = EffectsPreset.CLEAN,
    a4ReferenceHz: Double = 440.0,
  ) {
    scope.launch {
      val samples = synthesizeNoteSamples(
        midiNote = midiNote,
        durationSec = 0.9f,
        instrumentType = instrumentType,
        effectsPreset = effectsPreset,
        a4ReferenceHz = a4ReferenceHz,
      )
      playFloatArrayBlocking(samples)
    }
  }

  fun playTabDocument(
    document: TabDocument,
    instrumentType: InstrumentType,
    effectsPreset: EffectsPreset,
    a4ReferenceHz: Double,
    startPositionMs: Long = 0L,
    tempoMultiplier: Float = 1.0f,
    onPositionUpdate: (Long) -> Unit,
    onCompleted: () -> Unit,
  ) {
    stopPlayback()
    playbackJob = scope.launch {
      val pcm = renderTabDocumentToPcm(
        document = document,
        instrumentType = instrumentType,
        effectsPreset = effectsPreset,
        a4ReferenceHz = a4ReferenceHz,
      )
      val effectiveRate = (sampleRateHz * tempoMultiplier.coerceIn(0.5f, 1.8f)).toInt()
      val startSample = ((startPositionMs / 1000.0) * sampleRateHz).toInt().coerceIn(0, pcm.size)
      val track = buildAudioTrack(effectiveRate)
      try {
        track.play()
        val chunk = ShortArray(2048)
        var cursor = startSample
        while (isActive && cursor < pcm.size) {
          val count = minOf(chunk.size, pcm.size - cursor)
          for (i in 0 until count) {
            chunk[i] = (pcm[cursor + i].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
          }
          track.write(chunk, 0, count)
          cursor += count
          val posMs = ((cursor.toLong() * 1000L) / sampleRateHz)
          onPositionUpdate(posMs)
        }
        delay(80)
      } finally {
        try {
          track.stop()
        } catch (_: Exception) {
        }
        track.release()
        onCompleted()
      }
    }
  }

  fun stopPlayback() {
    playbackJob?.cancel()
    playbackJob = null
  }

  private fun playFloatArrayBlocking(samples: FloatArray) {
    val track = buildAudioTrack(sampleRateHz)
    try {
      track.play()
      val shorts = ShortArray(samples.size) { i ->
        (samples[i].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
      }
      track.write(shorts, 0, shorts.size)
      Thread.sleep(((samples.size * 1000L) / sampleRateHz).coerceAtMost(950L))
    } catch (_: Exception) {
    } finally {
      try {
        track.stop()
      } catch (_: Exception) {
      }
      track.release()
    }
  }

  private fun buildAudioTrack(rate: Int): AudioTrack {
    val minBuf = AudioTrack.getMinBufferSize(
      rate,
      AudioFormat.CHANNEL_OUT_MONO,
      AudioFormat.ENCODING_PCM_16BIT,
    ).coerceAtLeast(4096)

    val builder = AudioTrack.Builder()
      .setAudioAttributes(
        AudioAttributes.Builder()
          .setUsage(AudioAttributes.USAGE_MEDIA)
          .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
          .build()
      )
      .setAudioFormat(
        AudioFormat.Builder()
          .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
          .setSampleRate(rate)
          .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
          .build()
      )
      .setBufferSizeInBytes(minBuf)
      .setTransferMode(AudioTrack.MODE_STREAM)

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      builder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
    }
    return builder.build()
  }
}
