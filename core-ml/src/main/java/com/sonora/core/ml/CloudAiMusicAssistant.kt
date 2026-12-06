package com.sonora.core.ml

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import com.sonora.core.models.InstrumentProfile
import com.sonora.core.models.MusicTheory
import com.sonora.core.models.TabDocument
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

data class AiArrangementInsight(
  val suggestedKey: String,
  val harmonicAnalysis: String,
  val playablePositionAdvice: String,
  val recommendedTechniques: List<String>,
  val confidenceNote: String,
)

/**
 * Optional, consent-gated Firebase AI Logic musical arrangement & transcription assistant.
 * Uses gemini-4-hydrogen (ThinkingLevel.LOW) with automatic failover to gemini-3.5-flash-lite
 * (ThinkingLevel.MINIMAL) and strict split-timeout cancellation handling.
 * Never invoked unless the user explicitly grants Cloud AI consent.
 */
class CloudAiMusicAssistant {
  companion object {
    private const val TAG = "CloudAiMusicAssistant"
    private const val PRIMARY_TIMEOUT_MS = 25_000L
    private const val FALLBACK_TIMEOUT_MS = 35_000L
    private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
    private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
    private val TRANSIENT_PHRASES = listOf(
      "unavailable",
      "overloaded",
      "high demand",
      "resource exhausted",
      "resource_exhausted",
      "quota",
      "rate limit",
      "too many requests",
      "deadline exceeded",
    )
  }

  private val insightSchema = Schema.obj(
    properties = mapOf(
      "suggestedKey" to Schema.string(description = "Detected or confirmed musical key and mode"),
      "harmonicAnalysis" to Schema.string(description = "Concise chord progression and harmonic function summary"),
      "playablePositionAdvice" to Schema.string(description = "Ergonomic fretboard position and fingering advice for the user's tuning"),
      "recommendedTechniques" to Schema.array(
        items = Schema.string(),
        description = "Suggested expressive techniques (hammer-on, slide, palm mute, etc.)"
      ),
      "confidenceNote" to Schema.string(description = "Transparent statement of uncertainty or transcription caveats"),
    )
  )

  private fun buildConfig(level: ThinkingLevel) = generationConfig {
    responseMimeType = "application/json"
    responseSchema = insightSchema
    maxOutputTokens = 4096
    thinkingConfig = thinkingConfig {
      thinkingLevel = level
    }
  }

  private val primaryModel: GenerativeModel by lazy {
    Firebase.ai.generativeModel(
      modelName = "gemini-4-hydrogen",
      generationConfig = buildConfig(ThinkingLevel.LOW),
    )
  }

  private val fallbackModel: GenerativeModel by lazy {
    Firebase.ai.generativeModel(
      modelName = "gemini-3.5-flash-lite",
      generationConfig = buildConfig(ThinkingLevel.MINIMAL),
    )
  }

  suspend fun analyzeTabArrangement(
    document: TabDocument,
    profile: InstrumentProfile,
    consentGranted: Boolean,
  ): Result<AiArrangementInsight> {
    if (!consentGranted) {
      return Result.failure(
        IllegalStateException("Cloud AI consent is disabled. Enable Cloud AI in Settings to request AI arrangement insights.")
      )
    }

    val tuningNames = profile.tuningMidiNotes.joinToString(" ") { MusicTheory.midiToNoteName(it) }
    val eventsSummary = document.allEvents.take(40).joinToString("; ") { ev ->
      val notesStr = ev.notes.joinToString(",") { "str${it.stringIndex + 1}:fret${it.fret}(${MusicTheory.midiToNoteName(it.midiNote)})" }
      "${ev.startMs}ms[$notesStr|conf=${"%.2f".format(ev.confidence)}]"
    }
    val chords = document.chordProgression.joinToString(" -> ").ifBlank { "None detected" }

    val prompt = """
      You are a music transcription and fretboard pedagogy specialist.
      Analyze this locally transcribed musical performance for a ${profile.instrumentType.displayName} tuned to $tuningNames.
      Detected Tempo: ${document.tempoBpm.toInt()} BPM, Key estimate: ${document.keySignature}, Chords: $chords.
      Note events: $eventsSummary
      Provide ergonomic fretboard fingering advice respecting ${profile.playingPosition.label} and ${profile.difficulty.label} difficulty.
      Never claim certainty where note confidence is below 0.70.
    """.trimIndent()

    return try {
      val jsonString = runWithFallback { model ->
        val buffer = StringBuilder()
        model.generateContentStream(prompt).collect { chunk ->
          val delta = chunk.text
          if (!delta.isNullOrEmpty()) {
            buffer.append(delta)
          }
        }
        buffer.toString()
      }
      if (jsonString.isBlank()) {
        return Result.failure(IllegalStateException("AI model returned an empty response."))
      }
      val json = JSONObject(jsonString)
      val techArr = json.optJSONArray("recommendedTechniques")
      val techniques = if (techArr != null) {
        (0 until techArr.length()).map { techArr.getString(it) }
      } else emptyList()

      Result.success(
        AiArrangementInsight(
          suggestedKey = json.optString("suggestedKey", document.keySignature),
          harmonicAnalysis = json.optString("harmonicAnalysis", ""),
          playablePositionAdvice = json.optString("playablePositionAdvice", ""),
          recommendedTechniques = techniques,
          confidenceNote = json.optString("confidenceNote", "Verify uncertain passages manually."),
        )
      )
    } catch (e: TimeoutCancellationException) {
      Log.e(TAG, "AI arrangement analysis timed out after fallback", e)
      Result.failure(Exception("Cloud AI request timed out. Local transcription remains unaffected."))
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e(TAG, "AI arrangement analysis failed", e)
      Result.failure(e)
    }
  }

  private fun isTransientAiFailure(e: Exception): Boolean {
    if (e is RequestTimeoutException || e is QuotaExceededException) return true
    if (e is ServerException) {
      val msg = e.message.orEmpty().lowercase()
      if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
      return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
    }
    return false
  }

  private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
    try {
      return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
    } catch (e: TimeoutCancellationException) {
      currentCoroutineContext().ensureActive()
      Log.w(TAG, "Primary model timed out; failing over to gemini-3.5-flash-lite", e)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      if (!isTransientAiFailure(e)) throw e
      Log.w(TAG, "Primary model transient error; failing over to gemini-3.5-flash-lite", e)
    }
    return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
  }
}
