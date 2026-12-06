package com.sonora.core.ml

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.sonora.core.models.LyricLine
import com.sonora.core.models.LyricWord
import com.sonora.core.models.LyricsSourceType
import com.sonora.core.models.LyricsTrack
import java.util.UUID

/**
 * On-device lyrics engine supporting:
 * 1. Standard LRC [mm:ss.xx] parsing & word-level interpolation.
 * 2. Authorized user-provided plain text import + beat-grid distribution.
 * 3. Manual tap-to-sync timestamping.
 * 4. On-device [SpeechRecognizer] live vocal dictation (never fabricates lyrics).
 */
class LocalLyricSyncEngine {

  private val lrcLineRegex = Regex("""^\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?](.*)$""")
  private var speechRecognizer: SpeechRecognizer? = null

  fun parseLrcOrText(
    title: String,
    rawContent: String,
    bpm: Float = 120f,
    sourceType: LyricsSourceType = LyricsSourceType.USER_PROVIDED,
  ): LyricsTrack {
    val rawLines = rawContent.lines().map { it.trim() }.filter { it.isNotEmpty() }
    if (rawLines.isEmpty()) {
      return LyricsTrack(
        id = UUID.randomUUID().toString(),
        title = title,
        sourceType = LyricsSourceType.UNAVAILABLE,
        availabilityNotice = "No lyrics text provided. Paste authorized lyrics, import an LRC file, or use live vocal dictation.",
      )
    }

    val lrcParsed = mutableListOf<Pair<Long, String>>()
    var hasTimestamps = false
    for (line in rawLines) {
      val match = lrcLineRegex.matchEntire(line)
      if (match != null) {
        hasTimestamps = true
        val min = match.groupValues[1].toLongOrNull() ?: 0L
        val sec = match.groupValues[2].toLongOrNull() ?: 0L
        val fracStr = match.groupValues[3]
        val millis = when (fracStr.length) {
          0 -> 0L
          1 -> fracStr.toLong() * 100L
          2 -> fracStr.toLong() * 10L
          else -> fracStr.take(3).toLong()
        }
        val text = match.groupValues[4].trim()
        if (text.isNotEmpty()) {
          lrcParsed.add((min * 60_000L + sec * 1000L + millis) to text)
        }
      }
    }

    val lines = if (hasTimestamps && lrcParsed.isNotEmpty()) {
      val sorted = lrcParsed.sortedBy { it.first }
      sorted.mapIndexed { idx, (startMs, text) ->
        val endMs = sorted.getOrNull(idx + 1)?.first ?: (startMs + 3200L)
        buildLineWithWords(text, startMs, endMs, confidence = 1.0f)
      }
    } else {
      // Distribute plain lines evenly on 2-bar intervals at current BPM for manual tap refinement
      val barMs = ((60_000f / bpm.coerceIn(40f, 240f)) * 4f).toLong()
      val lineSpanMs = (barMs * 2L).coerceAtLeast(2400L)
      rawLines.mapIndexed { idx, text ->
        val start = idx * lineSpanMs
        buildLineWithWords(text, start, start + lineSpanMs, confidence = 0.65f)
      }
    }

    return LyricsTrack(
      id = UUID.randomUUID().toString(),
      title = title,
      sourceType = sourceType,
      availabilityNotice = if (hasTimestamps) {
        "Synchronized timestamps loaded (${lines.size} lines)."
      } else {
        "Aligned to ${bpm.toInt()} BPM beat grid. Use Tap-to-Sync during playback for exact timing."
      },
      lines = lines,
    )
  }

  fun stampLineAtTimestamp(
    track: LyricsTrack,
    lineId: String,
    newStartMs: Long,
  ): LyricsTrack {
    val updated = track.lines.mapIndexed { idx, line ->
      if (line.id == lineId) {
        val nextStart = track.lines.getOrNull(idx + 1)?.startMs
        val duration = (line.endMs - line.startMs).coerceIn(1200L, 6000L)
        val endMs = if (nextStart != null && nextStart > newStartMs + 600L) nextStart else newStartMs + duration
        buildLineWithWords(line.text, newStartMs, endMs, confidence = 1.0f, existingId = line.id)
      } else {
        line
      }
    }.sortedBy { it.startMs }

    return track.copy(
      lines = updated,
      availabilityNotice = "Manual synchronization updated.",
    )
  }

  fun isSpeechRecognitionAvailable(context: Context): Boolean =
    SpeechRecognizer.isRecognitionAvailable(context)

  fun startVocalDictation(
    context: Context,
    onPartialText: (String) -> Unit,
    onFinalLine: (String, Float) -> Unit,
    onError: (String) -> Unit,
  ) {
    if (!SpeechRecognizer.isRecognitionAvailable(context)) {
      onError("On-device speech recognition is unavailable on this device. Import authorized lyrics or enter text manually.")
      return
    }
    stopVocalDictation()
    val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
    speechRecognizer = recognizer

    recognizer.setRecognitionListener(object : RecognitionListener {
      override fun onReadyForSpeech(params: Bundle?) {}
      override fun onBeginningOfSpeech() {}
      override fun onRmsChanged(rmsdB: Float) {}
      override fun onBufferReceived(buffer: ByteArray?) {}
      override fun onEndOfSpeech() {}
      override fun onEvent(eventType: Int, params: Bundle?) {}

      override fun onError(error: Int) {
        val msg = when (error) {
          SpeechRecognizer.ERROR_NO_MATCH,
          SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No clear vocals detected — transcription uncertain."
          SpeechRecognizer.ERROR_AUDIO -> "Audio input error during vocal transcription."
          SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required for vocal transcription."
          else -> "Vocal transcription unavailable (code $error)."
        }
        onError(msg)
      }

      override fun onPartialResults(partialResults: Bundle?) {
        val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
        val text = matches?.firstOrNull().orEmpty()
        if (text.isNotBlank()) onPartialText(text)
      }

      override fun onResults(results: Bundle?) {
        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
        val scores = results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)
        val text = matches?.firstOrNull().orEmpty()
        val conf = scores?.firstOrNull()?.takeIf { it >= 0f } ?: 0.72f
        if (text.isNotBlank()) {
          onFinalLine(text, conf)
        } else {
          onError("Vocal transcription uncertain — no recognizable words.")
        }
      }
    })

    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
      putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
      putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
      putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
    }
    recognizer.startListening(intent)
  }

  fun stopVocalDictation() {
    try {
      speechRecognizer?.stopListening()
      speechRecognizer?.destroy()
    } catch (_: Exception) {
    }
    speechRecognizer = null
  }

  fun buildLineWithWords(
    text: String,
    startMs: Long,
    endMs: Long,
    confidence: Float,
    existingId: String = UUID.randomUUID().toString(),
  ): LyricLine {
    val tokens = text.split(Regex("\\s+")).filter { it.isNotBlank() }
    val safeEnd = maxOf(endMs, startMs + 500L)
    val span = safeEnd - startMs
    val words = if (tokens.isNotEmpty()) {
      val step = span / tokens.size
      tokens.mapIndexed { idx, word ->
        val wStart = startMs + idx * step
        val wEnd = if (idx == tokens.lastIndex) safeEnd else wStart + step
        LyricWord(word, wStart, wEnd, confidence)
      }
    } else emptyList()
    return LyricLine(
      id = existingId,
      text = text,
      startMs = startMs,
      endMs = safeEnd,
      words = words,
      confidence = confidence,
    )
  }
}
