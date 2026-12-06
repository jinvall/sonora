package com.sonora.core.dsp

import com.sonora.core.models.SyncStatus
import com.sonora.core.models.TabDocument
import kotlin.math.abs

/**
 * Maintains real-time synchronization between incoming audio events/timestamps
 * and a [TabDocument] timeline, tracking drift, tempo adaptation, and manual sync offset.
 */
class AudioTabSynchronizer {
  private var manualOffsetMs: Long = 0L
  private var smoothedDriftMs: Float = 0f
  private var lastSyncConfidence: Float = 0.85f

  fun setManualOffset(offsetMs: Long) {
    manualOffsetMs = offsetMs.coerceIn(-5000L, 5000L)
  }

  fun getManualOffset(): Long = manualOffsetMs

  /**
   * Aligns audio timestamp + detected pitch/onset against the tab document timeline.
   * When an audio onset and pitch match an expected tab note nearby in time, gently pulls
   * drift tracking into lock and boosts sync confidence.
   */
  fun updateAlignment(
    document: TabDocument,
    audioPositionMs: Long,
    detectedMidiNote: Int,
    pitchConfidence: Float,
    isOnset: Boolean,
  ): SyncStatus {
    val effectivePosMs = (audioPositionMs + manualOffsetMs + smoothedDriftMs.toLong())
      .coerceAtLeast(0L)

    val events = document.allEvents
    if (events.isEmpty()) {
      return SyncStatus(
        playbackPositionMs = effectivePosMs,
        manualOffsetMs = manualOffsetMs,
        syncConfidence = 0f,
      )
    }

    // Find active and upcoming event
    var activeIdx = events.indexOfLast { it.startMs <= effectivePosMs }
    if (activeIdx < 0) activeIdx = 0
    val activeEvent = events[activeIdx]
    val upcomingEvent = events.getOrNull(activeIdx + 1)

    // Audio-to-tab event matching within +/- 320 ms search window
    if (isOnset || pitchConfidence > 0.65f) {
      val nearby = events.minByOrNull { abs(it.startMs - effectivePosMs) }
      if (nearby != null) {
        val errorMs = (nearby.startMs - (audioPositionMs + manualOffsetMs)).toFloat()
        val pitchMatches = nearby.notes.any { abs(it.midiNote - detectedMidiNote) == 0 }
        if (abs(errorMs) <= 320f && pitchMatches) {
          // Phase-locked loop drift correction
          smoothedDriftMs = smoothedDriftMs * 0.75f + errorMs * 0.25f
          lastSyncConfidence = (lastSyncConfidence * 0.6f + pitchConfidence * 0.4f).coerceIn(0f, 1f)
        } else if (abs(errorMs) <= 220f && isOnset) {
          smoothedDriftMs = smoothedDriftMs * 0.88f + errorMs * 0.12f
          lastSyncConfidence = (lastSyncConfidence * 0.85f + 0.15f).coerceIn(0f, 1f)
        } else {
          lastSyncConfidence = (lastSyncConfidence * 0.96f).coerceAtLeast(0.25f)
        }
      }
    }

    val measure = document.measures.firstOrNull {
      effectivePosMs >= it.startMs && effectivePosMs < it.startMs + it.durationMs
    } ?: document.measures.lastOrNull()

    val measureIdx = measure?.index ?: activeEvent.measureIndex
    val beatMs = 60_000f / (measure?.tempoBpm ?: document.tempoBpm).coerceAtLeast(40f)
    val currentBeat = if (measure != null) {
      ((effectivePosMs - measure.startMs) / beatMs).coerceAtLeast(0f)
    } else 0f

    return SyncStatus(
      playbackPositionMs = effectivePosMs,
      currentMeasureIndex = measureIdx,
      currentBeat = currentBeat,
      activeEventId = activeEvent.id,
      upcomingEventId = upcomingEvent?.id,
      manualOffsetMs = manualOffsetMs,
      syncConfidence = lastSyncConfidence,
      estimatedDriftMs = smoothedDriftMs,
      isAudioLocked = lastSyncConfidence >= 0.6f,
    )
  }

  fun resetDrift() {
    smoothedDriftMs = 0f
    lastSyncConfidence = 0.85f
  }
}
