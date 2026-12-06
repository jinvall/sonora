package com.sonora.core.audio

import com.sonora.core.dsp.DetectedNoteEvent
import com.sonora.core.dsp.TabGenerator
import com.sonora.core.models.BuiltInTunings
import com.sonora.core.models.EffectsPreset
import com.sonora.core.models.InstrumentType
import com.sonora.core.models.TabTechnique
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

class WavWriterAndSynthTest {

  @Test
  fun `wav writer emits valid RIFF WAVE PCM16 mono header and sample payload`() {
    val samples = floatArrayOf(0f, 0.5f, -0.5f, 1.0f, -1.0f)
    val out = ByteArrayOutputStream()
    WavWriter.writePcm16Mono(out, samples, sampleRateHz = 44100)
    val bytes = out.toByteArray()

    assertEquals(44 + samples.size * 2, bytes.size)
    assertEquals("RIFF", String(bytes, 0, 4, Charsets.US_ASCII))
    assertEquals("WAVE", String(bytes, 8, 4, Charsets.US_ASCII))
    assertEquals("fmt ", String(bytes, 12, 4, Charsets.US_ASCII))
    assertEquals("data", String(bytes, 36, 4, Charsets.US_ASCII))

    val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    assertEquals(1.toShort(), bb.getShort(20)) // PCM
    assertEquals(1.toShort(), bb.getShort(22)) // Mono
    assertEquals(44100, bb.getInt(24))
    assertEquals(samples.size * 2, bb.getInt(40))
    assertEquals(0.toShort(), bb.getShort(44))
    assertEquals(32767.toShort(), bb.getShort(50))
    assertEquals((-32767).toShort(), bb.getShort(52))
  }

  @Test
  fun `instrument synth engine renders karplus strong and synth pad audio without NaN or clipping`() {
    val synth = InstrumentSynthEngine(sampleRateHz = 44100)
    val guitarSamples = synth.synthesizeNoteSamples(
      midiNote = 52,
      durationSec = 0.25f,
      instrumentType = InstrumentType.GUITAR_6,
      effectsPreset = EffectsPreset.CLEAN,
      technique = TabTechnique.NORMAL,
    )
    assertTrue(guitarSamples.isNotEmpty())
    assertTrue(guitarSamples.any { abs(it) > 0.05f })
    assertTrue(guitarSamples.all { !it.isNaN() && it in -1f..1f })

    val synthPadSamples = synth.synthesizeNoteSamples(
      midiNote = 60,
      durationSec = 0.2f,
      effectsPreset = EffectsPreset.SYNTH_PAD,
    )
    assertTrue(synthPadSamples.any { abs(it) > 0.05f })
    assertTrue(synthPadSamples.all { !it.isNaN() && it in -1f..1f })

    val profile = BuiltInTunings.defaultProfiles().first()
    val doc = TabGenerator().generateTabDocument(
      title = "Render Test",
      detectedEvents = listOf(
        DetectedNoteEvent(40, 0L, 400L),
        DetectedNoteEvent(47, 400L, 400L),
      ),
      profile = profile,
    )
    val rendered = synth.renderTabDocumentToPcm(doc, includeMetronome = true)
    assertTrue(rendered.size > 44100)
    assertTrue(rendered.any { abs(it) > 0.05f })
    assertTrue(rendered.all { !it.isNaN() && it in -1f..1f })
  }
}
