package com.sonora.core.dsp

import com.sonora.core.models.BuiltInTunings
import com.sonora.core.models.DifficultyLevel
import com.sonora.core.models.InstrumentProfile
import com.sonora.core.models.InstrumentType
import com.sonora.core.models.MusicTheory
import com.sonora.core.models.PlayingPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class DspEngineTest {

  @Test
  fun `yin pitch detector accurately detects guitar A4 and low bass B0 with harmonics and noise`() {
    val yin = YinPitchDetector(sampleRateHz = 44100, frameSize = 4096)

    // Test A4 (440 Hz) with harmonics and mild noise
    val a4Wave = SyntheticSignalGenerator.pluckedStringHarmonicWave(
      fundamentalHz = 440.0,
      durationSec = 0.25,
      noiseLevel = 0.03f,
    )
    val a4Res = yin.detect(a4Wave, a4ReferenceHz = 440.0)
    assertEquals(69, a4Res.midiNote)
    assertTrue("Expected freq near 440 Hz, got ${a4Res.frequencyHz}", abs(a4Res.frequencyHz - 440.0) < 3.0)
    assertTrue("Expected high confidence, got ${a4Res.confidence}", a4Res.confidence > 0.7f)

    // Test Low Guitar E2 (82.41 Hz)
    yin.resetStability()
    val e2Wave = SyntheticSignalGenerator.pluckedStringHarmonicWave(fundamentalHz = 82.41, durationSec = 0.25)
    val e2Res = yin.detect(e2Wave, a4ReferenceHz = 440.0)
    assertEquals(40, e2Res.midiNote)
    assertTrue("Expected freq near 82.41 Hz, got ${e2Res.frequencyHz}", abs(e2Res.frequencyHz - 82.41) < 2.0)

    // Test Low 5-String Bass B0 (30.87 Hz)
    yin.resetStability()
    val b0Wave = SyntheticSignalGenerator.pluckedStringHarmonicWave(fundamentalHz = 30.87, durationSec = 0.25)
    val b0Res = yin.detect(b0Wave, a4ReferenceHz = 440.0)
    assertEquals(23, b0Res.midiNote)
    assertTrue("Expected freq near 30.87 Hz, got ${b0Res.frequencyHz}", abs(b0Res.frequencyHz - 30.87) < 2.0)
  }

  @Test
  fun `a4 calibration shifts midi and cent calculation accurately`() {
    val yin = YinPitchDetector(sampleRateHz = 44100, frameSize = 4096)
    val wave432 = SyntheticSignalGenerator.sineWave(frequencyHz = 432.0, durationSec = 0.2)

    val resAt440 = yin.detect(wave432, a4ReferenceHz = 440.0)
    assertTrue("At A4=440, 432Hz should be flat (~-31.7 cents), got ${resAt440.centDeviation}", resAt440.centDeviation < -25.0)

    val resAt432 = yin.detect(wave432, a4ReferenceHz = 432.0)
    assertEquals(69, resAt432.midiNote)
    assertTrue("At A4=432, 432Hz should be in tune (< 3 cents), got ${resAt432.centDeviation}", abs(resAt432.centDeviation) < 3.0)
  }

  @Test
  fun `pitch detector flags clipping and respects noise gate`() {
    val yin = YinPitchDetector(sampleRateHz = 44100, frameSize = 4096)
    val clipped = FloatArray(4096) { 0.995f }
    val clipRes = yin.detect(clipped)
    assertTrue(clipRes.isClipping)

    val silence = FloatArray(4096) { 0.0001f }
    val quietRes = yin.detect(silence, noiseGateDb = -50f)
    assertEquals(0, quietRes.midiNote)
    assertEquals(0f, quietRes.confidence, 0.001f)
  }

  @Test
  fun `beat tracker estimates tempo accurately from synthetic click tracks`() {
    val tracker = BeatTempoTracker(sampleRateHz = 44100)
    val click120 = SyntheticSignalGenerator.clickTrack(bpm = 120f, durationSec = 6.0)
    val (est120, conf120) = tracker.estimateBpmOffline(click120)
    assertTrue("Expected ~120 BPM, got $est120", abs(est120 - 120f) <= 4f)
    assertTrue(conf120 > 0.2f)

    val click92 = SyntheticSignalGenerator.clickTrack(bpm = 92f, durationSec = 6.0)
    val (est92, _) = tracker.estimateBpmOffline(click92)
    assertTrue("Expected ~92 BPM, got $est92", abs(est92 - 92f) <= 5f)
  }

  @Test
  fun `chord recognizer identifies C major and A minor triads`() {
    val fft = FftProcessor(4096)
    val recognizer = ChordRecognizer(44100, 4096)
    val mag = FloatArray(2048)

    // C Major: C4 (261.63), E4 (329.63), G4 (392.00)
    val cMajWave = SyntheticSignalGenerator.polyphonicChordWave(listOf(261.63, 329.63, 392.00), 0.25)
    fft.computeMagnitudeSpectrum(cMajWave, 0, mag)
    val cChord = recognizer.recognizeChord(mag)
    assertNotNull(cChord)
    assertEquals("C", cChord?.symbol)

    // A Minor: A3 (220.0), C4 (261.63), E4 (329.63)
    val aMinWave = SyntheticSignalGenerator.polyphonicChordWave(listOf(220.0, 261.63, 329.63), 0.25)
    fft.computeMagnitudeSpectrum(aMinWave, 0, mag)
    val aChord = recognizer.recognizeChord(mag)
    assertNotNull(aChord)
    assertEquals("Am", aChord?.symbol)
  }

  @Test
  fun `tab generator produces playable ergonomic fingerings across multiple tunings`() {
    val generator = TabGenerator()
    val events = listOf(
      DetectedNoteEvent(40, 0L, 400L),   // E2
      DetectedNoteEvent(47, 400L, 400L), // B2
      DetectedNoteEvent(52, 800L, 400L), // E3
      DetectedNoteEvent(55, 1200L, 400L), // G3
      DetectedNoteEvent(59, 1600L, 400L), // B3
      DetectedNoteEvent(64, 2000L, 400L), // E4
    )

    val guitarProfile = BuiltInTunings.defaultProfiles().first()
    val guitarTab = generator.generateTabDocument("Em Arpeggio", events, guitarProfile, 120f)
    assertEquals(6, guitarTab.allEvents.size)
    // Open E2 (40) should map to string 0 fret 0 on Standard E
    val firstNote = guitarTab.allEvents.first().notes.first()
    assertEquals(0, firstNote.stringIndex)
    assertEquals(0, firstNote.fret)
    assertTrue(firstNote.alternatives.isNotEmpty() || firstNote.midiNote == 40)

    // Drop D profile: E2 (40) should map to string 0 fret 2
    val dropD = guitarProfile.copy(
      tuningMidiNotes = BuiltInTunings.DROP_D_GUITAR.stringMidiNotes,
      tuningName = BuiltInTunings.DROP_D_GUITAR.name,
    )
    val dropDTab = generator.generateTabDocument("Drop D", events, dropD, 120f)
    val dropDFirst = dropDTab.allEvents.first().notes.first()
    assertEquals(0, dropDFirst.stringIndex)
    assertEquals(2, dropDFirst.fret)

    // Ukulele profile (G4 C4 E4 A4)
    val ukeProfile = InstrumentProfile(
      id = "uke",
      name = "Ukulele",
      instrumentType = InstrumentType.UKULELE,
      stringCount = 4,
      tuningMidiNotes = BuiltInTunings.UKULELE_STANDARD.stringMidiNotes,
      tuningName = BuiltInTunings.UKULELE_STANDARD.name,
      playingPosition = PlayingPosition.OPEN,
      difficulty = DifficultyLevel.BEGINNER,
    )
    val ukeTab = generator.generateTabDocument("Uke", listOf(DetectedNoteEvent(60, 0L, 400L)), ukeProfile)
    assertEquals(1, ukeTab.allEvents.size)
    assertEquals(1, ukeTab.allEvents.first().notes.first().stringIndex)
    assertEquals(0, ukeTab.allEvents.first().notes.first().fret)
  }

  @Test
  fun `audio tab synchronizer tracks position drift and manual offset`() {
    val generator = TabGenerator()
    val profile = BuiltInTunings.defaultProfiles().first()
    val doc = generator.generateTabDocument(
      title = "Sync Test",
      detectedEvents = listOf(
        DetectedNoteEvent(40, 0L, 500L),
        DetectedNoteEvent(45, 500L, 500L),
        DetectedNoteEvent(50, 1000L, 500L),
      ),
      profile = profile,
    )
    val sync = AudioTabSynchronizer()
    sync.setManualOffset(120L)
    val status = sync.updateAlignment(doc, audioPositionMs = 450L, detectedMidiNote = 45, pitchConfidence = 0.9f, isOnset = true)
    assertTrue(status.playbackPositionMs >= 500L)
    assertEquals(120L, status.manualOffsetMs)
    assertTrue(status.isAudioLocked)
  }

  @Test
  fun `dsp frame processing executes well within real-time frame budget`() {
    val fft = FftProcessor(4096)
    val yin = YinPitchDetector(44100, 4096)
    val mag = FloatArray(2048)
    val signal = SyntheticSignalGenerator.pluckedStringHarmonicWave(110.0, 0.2)

    val startNs = System.nanoTime()
    repeat(20) {
      fft.computeMagnitudeSpectrum(signal, 0, mag)
      yin.detect(signal)
    }
    val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0
    val avgPerFrameMs = elapsedMs / 20.0
    // 4096 samples @ 44.1kHz is 92.8 ms; DSP frame must complete far faster
    assertTrue("Average DSP frame took $avgPerFrameMs ms", avgPerFrameMs < 30.0)
  }
}
