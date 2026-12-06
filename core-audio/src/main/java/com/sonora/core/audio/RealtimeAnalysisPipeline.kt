package com.sonora.core.audio

import com.sonora.core.dsp.BeatTempoTracker
import com.sonora.core.dsp.ChordRecognizer
import com.sonora.core.dsp.DetectedNoteEvent
import com.sonora.core.dsp.FftProcessor
import com.sonora.core.dsp.InstrumentClassifier
import com.sonora.core.dsp.TabGenerator
import com.sonora.core.dsp.YinPitchDetector
import com.sonora.core.models.AnalysisSnapshot
import com.sonora.core.models.AudioComponentType
import com.sonora.core.models.AudioInputSourceType
import com.sonora.core.models.ChordDetection
import com.sonora.core.models.InstrumentProfile
import com.sonora.core.models.TabDocument
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Concurrent real-time and offline-file DSP analysis pipeline.
 * Separates audio capture from heavy DSP workers (FFT, YIN pitch, Beat/BPM, Chords,
 * Instrument ID, and Tab Generation) and never touches the Android UI thread.
 */
class RealtimeAnalysisPipeline(
  private val captureEngine: AudioCaptureEngine,
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
  private val frameSize = 4096
  private var analysisJob: Job? = null

  private val _snapshot = MutableStateFlow(AnalysisSnapshot())
  val snapshot: StateFlow<AnalysisSnapshot> = _snapshot.asStateFlow()

  private val _liveTabDocument = MutableStateFlow<TabDocument?>(null)
  val liveTabDocument: StateFlow<TabDocument?> = _liveTabDocument.asStateFlow()

  private val capturedNoteEvents = mutableListOf<DetectedNoteEvent>()
  private val chordHistory = ArrayDeque<ChordDetection>(24)
  private val tabGenerator = TabGenerator()

  private var activeProfile: InstrumentProfile? = null
  private var isolatedComponent: AudioComponentType = AudioComponentType.FULL_MIX
  private var a4ReferenceHz: Double = 440.0
  private var noiseGateDb: Float = -52f

  private var lastMidiNote = 0
  private var currentNoteStartMs = 0L
  private var sessionStartMs = 0L

  fun updateParameters(
    profile: InstrumentProfile,
    a4Hz: Double,
    gateDb: Float,
    isolated: AudioComponentType,
  ) {
    activeProfile = profile
    a4ReferenceHz = a4Hz
    noiseGateDb = gateDb
    isolatedComponent = isolated
    _snapshot.value = _snapshot.value.copy(isolatedInstrument = isolated)
  }

  fun startLiveListening(
    sampleRateHz: Int = 44100,
    preferredDeviceId: Int? = null,
    inputSourceName: String = "Built-in Microphone",
    inputSourceType: AudioInputSourceType = AudioInputSourceType.MICROPHONE,
    profile: InstrumentProfile,
    onError: (String) -> Unit,
  ): Boolean {
    stopListening()
    activeProfile = profile
    capturedNoteEvents.clear()
    chordHistory.clear()
    sessionStartMs = System.currentTimeMillis()
    lastMidiNote = 0

    val started = captureEngine.startCapture(
      sampleRateHz = sampleRateHz,
      preferredDeviceId = preferredDeviceId,
      onFrameError = onError,
    )
    if (!started) return false

    _snapshot.value = _snapshot.value.copy(
      isListening = true,
      inputSourceName = inputSourceName,
      inputSourceType = inputSourceType,
      sampleRateHz = sampleRateHz,
    )

    val yin = YinPitchDetector(sampleRateHz, frameSize)
    val fft = FftProcessor(frameSize)
    val beatTracker = BeatTempoTracker(sampleRateHz, hopSize = 1024)
    val chordRecognizer = ChordRecognizer(sampleRateHz, frameSize)
    val classifier = InstrumentClassifier(sampleRateHz, frameSize)

    val rawFrame = FloatArray(frameSize)
    val filteredFrame = FloatArray(frameSize)
    val spectrum = FloatArray(frameSize / 2)

    analysisJob = scope.launch {
      while (isActive) {
        val t0 = System.nanoTime()
        val readCount = captureEngine.readLatestWindow(rawFrame)
        if (readCount >= frameSize) {
          classifier.applyInstrumentFocusFilter(rawFrame, isolatedComponent, filteredFrame)
          fft.computeMagnitudeSpectrum(filteredFrame, 0, spectrum)

          val pitch = yin.detect(filteredFrame, a4ReferenceHz, noiseGateDb)
          val beat = beatTracker.processSpectrumFrame(spectrum)
          val nowMs = System.currentTimeMillis() - sessionStartMs
          val chord = chordRecognizer.recognizeChord(spectrum, a4ReferenceHz, nowMs)
          val keyEst = chordRecognizer.estimateKey()
          val instruments = classifier.classify(
            samples = rawFrame,
            magnitudes = spectrum,
            detectedPitchHz = pitch.frequencyHz,
            pitchConfidence = pitch.confidence,
            isOnset = beat.isOnset,
          )

          if (chord != null && (chordHistory.lastOrNull()?.symbol != chord.symbol)) {
            if (chordHistory.size >= 16) chordHistory.removeFirst()
            chordHistory.addLast(chord)
          }

          trackDetectedNote(
            midiNote = pitch.midiNote,
            confidence = pitch.confidence,
            centDeviation = pitch.centDeviation.toFloat(),
            nowMs = nowMs,
            chordName = chord?.symbol,
            bpm = beat.bpm,
            keyName = keyEst.keyName,
          )

          // Downsample spectrum (48 bars) and waveform (64 pts) for lightweight UI rendering
          val compactSpectrum = downsampleSpectrum(spectrum, 48)
          val compactWaveform = downsampleWaveform(filteredFrame, 64)
          val procMs = (System.nanoTime() - t0) / 1_000_000f

          _snapshot.value = _snapshot.value.copy(
            isListening = true,
            inputLevelDb = pitch.levelDb,
            rmsLevel = pitch.rmsLevel,
            peakLevel = pitch.peakLevel,
            isClipping = pitch.isClipping,
            isSignalStable = pitch.isStable,
            detectedFrequencyHz = pitch.frequencyHz,
            detectedMidiNote = pitch.midiNote,
            detectedNoteName = pitch.noteName,
            centDeviation = pitch.centDeviation,
            pitchConfidence = pitch.confidence,
            detectedBpm = beat.bpm,
            bpmConfidence = beat.confidence,
            beatPhase = beat.beatPhase,
            currentMeasure = beat.currentMeasure,
            currentBeatInMeasure = beat.beatInMeasure,
            detectedKey = keyEst.keyName,
            keyConfidence = keyEst.confidence,
            activeChord = chord,
            chordHistory = chordHistory.toList(),
            detectedInstruments = instruments,
            spectrumMagnitudes = compactSpectrum,
            waveformSamples = compactWaveform,
            latencyEstimateMs = (frameSize * 1000f) / sampleRateHz,
            cpuProcessingMs = procMs,
            timestampMs = nowMs,
          )
        }
        delay(24) // ~41 Hz DSP analysis tick
      }
    }
    return true
  }

  /** Analyzes an entire imported or recorded PCM audio buffer offline and produces a playable [TabDocument]. */
  fun analyzeDecodedAudioBuffer(
    buffer: DecodedAudioBuffer,
    profile: InstrumentProfile,
    a4Hz: Double = 440.0,
    isolated: AudioComponentType = AudioComponentType.FULL_MIX,
  ): TabDocument {
    val sr = buffer.samples.let { buffer.sampleRateHz }
    val fft = FftProcessor(frameSize)
    val yin = YinPitchDetector(sr, frameSize)
    val beatTracker = BeatTempoTracker(sr, hopSize = 1024)
    val chordRecognizer = ChordRecognizer(sr, frameSize)
    val classifier = InstrumentClassifier(sr, frameSize)

    val (estimatedBpm, bpmConf) = beatTracker.estimateBpmOffline(buffer.samples, 2048, 1024)
    val hop = 2048
    val chunk = FloatArray(frameSize)
    val filtered = FloatArray(frameSize)
    val spectrum = FloatArray(frameSize / 2)

    val events = mutableListOf<DetectedNoteEvent>()
    var activeMidi = 0
    var activeStartMs = 0L
    var activeConfSum = 0f
    var activeFrames = 0
    var activeChord: String? = null

    var pos = 0
    while (pos + frameSize <= buffer.samples.size) {
      buffer.samples.copyInto(chunk, 0, pos, pos + frameSize)
      classifier.applyInstrumentFocusFilter(chunk, isolated, filtered)
      fft.computeMagnitudeSpectrum(filtered, 0, spectrum)
      val pitch = yin.detect(filtered, a4Hz, noiseGateDb)
      val tMs = (pos * 1000L) / sr
      val chord = chordRecognizer.recognizeChord(spectrum, a4Hz, tMs)

      if (pitch.midiNote > 0 && pitch.confidence >= 0.58f) {
        if (pitch.midiNote == activeMidi) {
          activeConfSum += pitch.confidence
          activeFrames++
        } else {
          if (activeMidi > 0 && activeFrames >= 1) {
            val dur = (tMs - activeStartMs).coerceAtLeast(140L)
            events.add(
              DetectedNoteEvent(
                midiNote = activeMidi,
                startMs = activeStartMs,
                durationMs = dur,
                confidence = activeConfSum / activeFrames,
                chordName = activeChord,
              )
            )
          }
          activeMidi = pitch.midiNote
          activeStartMs = tMs
          activeConfSum = pitch.confidence
          activeFrames = 1
          activeChord = chord?.symbol
        }
      } else if (activeMidi > 0) {
        val dur = (tMs - activeStartMs).coerceAtLeast(140L)
        events.add(
          DetectedNoteEvent(
            midiNote = activeMidi,
            startMs = activeStartMs,
            durationMs = dur,
            confidence = activeConfSum / activeFrames.coerceAtLeast(1),
            chordName = activeChord,
          )
        )
        activeMidi = 0
        activeFrames = 0
      }
      pos += hop
    }

    if (activeMidi > 0) {
      val endMs = (buffer.samples.size * 1000L) / sr
      events.add(
        DetectedNoteEvent(
          midiNote = activeMidi,
          startMs = activeStartMs,
          durationMs = (endMs - activeStartMs).coerceAtLeast(180L),
          confidence = activeConfSum / activeFrames.coerceAtLeast(1),
          chordName = activeChord,
        )
      )
    }

    val keyEst = chordRecognizer.estimateKey()
    val doc = tabGenerator.generateTabDocument(
      title = buffer.displayName,
      detectedEvents = events,
      profile = profile,
      tempoBpm = if (bpmConf > 0.25f) estimatedBpm else 120f,
      keySignature = keyEst.keyName,
    )
    _liveTabDocument.value = doc
    _snapshot.value = _snapshot.value.copy(
      inputSourceName = buffer.displayName,
      inputSourceType = AudioInputSourceType.IMPORTED_FILE,
      detectedBpm = doc.tempoBpm,
      bpmConfidence = bpmConf,
      detectedKey = keyEst.keyName,
      keyConfidence = keyEst.confidence,
    )
    return doc
  }

  private fun trackDetectedNote(
    midiNote: Int,
    confidence: Float,
    centDeviation: Float,
    nowMs: Long,
    chordName: String?,
    bpm: Float,
    keyName: String,
  ) {
    if (midiNote > 0 && confidence >= 0.62f) {
      if (midiNote != lastMidiNote) {
        if (lastMidiNote > 0) {
          val dur = (nowMs - currentNoteStartMs).coerceAtLeast(140L)
          capturedNoteEvents.add(
            DetectedNoteEvent(
              midiNote = lastMidiNote,
              startMs = currentNoteStartMs,
              durationMs = dur,
              confidence = confidence,
              chordName = chordName,
              centBend = centDeviation,
            )
          )
          rebuildLiveTabIfChanged(bpm, keyName)
        }
        lastMidiNote = midiNote
        currentNoteStartMs = nowMs
      }
    } else if (lastMidiNote > 0 && (nowMs - currentNoteStartMs) > 160L) {
      capturedNoteEvents.add(
        DetectedNoteEvent(
          midiNote = lastMidiNote,
          startMs = currentNoteStartMs,
          durationMs = (nowMs - currentNoteStartMs).coerceAtLeast(140L),
          confidence = 0.72f,
          chordName = chordName,
          centBend = centDeviation,
        )
      )
      lastMidiNote = 0
      rebuildLiveTabIfChanged(bpm, keyName)
    }
  }

  private fun rebuildLiveTabIfChanged(bpm: Float, keyName: String) {
    val profile = activeProfile ?: return
    if (capturedNoteEvents.isEmpty()) return
    val recent = if (capturedNoteEvents.size > 128) {
      capturedNoteEvents.takeLast(128)
    } else capturedNoteEvents.toList()

    _liveTabDocument.value = tabGenerator.generateTabDocument(
      title = "Live Session (${profile.name})",
      detectedEvents = recent,
      profile = profile,
      tempoBpm = bpm,
      keySignature = keyName,
    )
  }

  fun setLiveTabDocument(document: TabDocument) {
    _liveTabDocument.value = document
  }

  fun stopListening() {
    analysisJob?.cancel()
    analysisJob = null
    captureEngine.stopCapture()
    _snapshot.value = _snapshot.value.copy(
      isListening = false,
      isRecording = false,
      rmsLevel = 0f,
      inputLevelDb = -60f,
    )
  }

  private fun downsampleSpectrum(spectrum: FloatArray, buckets: Int): List<Float> {
    val out = ArrayList<Float>(buckets)
    val usable = minOf(spectrum.size, 600) // Focus on ~0–6.4 kHz musical range
    val step = (usable / buckets).coerceAtLeast(1)
    for (b in 0 until buckets) {
      var peak = 0f
      val start = b * step
      val end = minOf(start + step, usable)
      for (i in start until end) {
        if (spectrum[i] > peak) peak = spectrum[i]
      }
      out.add((peak * 4.5f).coerceIn(0f, 1f))
    }
    return out
  }

  private fun downsampleWaveform(samples: FloatArray, points: Int): List<Float> {
    val out = ArrayList<Float>(points)
    val step = (samples.size / points).coerceAtLeast(1)
    for (p in 0 until points) {
      out.add(samples[minOf(p * step, samples.size - 1)].coerceIn(-1f, 1f))
    }
    return out
  }
}
