package com.example.feature.tabs

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.AiInsightUiState
import com.example.PlaybackUiState
import com.example.feature.components.ConfidenceBadge
import com.example.feature.components.StudioCard
import com.sonora.core.dsp.TabGenerator
import com.sonora.core.models.InstrumentProfile
import com.sonora.core.models.LyricsTrack
import com.sonora.core.models.MusicTheory
import com.sonora.core.models.NotationMode
import com.sonora.core.models.SyncStatus
import com.sonora.core.models.TabDocument
import com.sonora.core.models.TabEvent
import com.sonora.core.models.TabMeasure
import com.sonora.core.models.TabNote
import com.sonora.core.models.TabTechnique

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LiveTabsScreen(
  document: TabDocument?,
  activeProfile: InstrumentProfile,
  syncStatus: SyncStatus,
  playbackState: PlaybackUiState,
  lyricsTrack: LyricsTrack,
  aiInsightState: AiInsightUiState,
  cloudAiConsentGranted: Boolean,
  onTogglePlay: () -> Unit,
  onSeekMs: (Long) -> Unit,
  onAdjustSyncOffset: (Long) -> Unit,
  onSetTempoMultiplier: (Float) -> Unit,
  onSetNotationMode: (NotationMode) -> Unit,
  onToggleLyricsOverlay: () -> Unit,
  onEditNote: (eventId: String, noteId: String, stringIdx: Int, fret: Int, technique: TabTechnique) -> Unit,
  onAddManualNote: (stringIdx: Int, fret: Int) -> Unit,
  onRequestAiInsight: () -> Unit,
  onSaveSession: () -> Unit,
  onExportMidi: () -> Unit,
  onExportMusicXml: () -> Unit,
  onExportWav: () -> Unit,
  onRunCalibrationRiff: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var editingTarget by remember { mutableStateOf<Pair<TabEvent, TabNote>?>(null) }
  var showAddNoteDialog by remember { mutableStateOf(false) }
  val measureListState = rememberLazyListState()

  // Music-synchronized automatic scrolling to current active measure
  LaunchedEffect(syncStatus.currentMeasureIndex, playbackState.autoScrollEnabled) {
    if (playbackState.autoScrollEnabled && document != null &&
      syncStatus.currentMeasureIndex in document.measures.indices
    ) {
      measureListState.animateScrollToItem(syncStatus.currentMeasureIndex)
    }
  }

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .padding(horizontal = 16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // Transport, Notation Mode & Sync Controls
    item {
      Spacer(modifier = Modifier.height(4.dp))
      StudioCard {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = document?.title ?: "Live Tablature Workspace",
              style = MaterialTheme.typography.titleLarge,
            )
            Text(
              text = if (document != null) {
                "${document.instrumentName} • ${document.tempoBpm.toInt()} BPM • ${document.keySignature}"
              } else {
                "${activeProfile.name} • ${activeProfile.tuningName}"
              },
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          ConfidenceBadge(
            confidence = syncStatus.syncConfidence,
            label = if (syncStatus.isAudioLocked) "Sync" else "Timer",
          )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Button(
            onClick = onTogglePlay,
            enabled = document != null && document.allEvents.isNotEmpty(),
            modifier = Modifier.testTag("tab_play_button"),
          ) {
            Icon(
              imageVector = if (playbackState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
              contentDescription = if (playbackState.isPlaying) "Pause" else "Play",
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(if (playbackState.isPlaying) "Pause" else "Play Tab")
          }

          OutlinedButton(
            onClick = { showAddNoteDialog = true },
            modifier = Modifier.testTag("add_tab_note_button"),
          ) {
            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Add Note")
          }

          IconButton(
            onClick = onToggleLyricsOverlay,
            modifier = Modifier.testTag("toggle_lyrics_overlay_button"),
          ) {
            Icon(
              Icons.Filled.Subtitles,
              contentDescription = "Toggle Lyrics Panel",
              tint = if (playbackState.showLyricsOverlay) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        // Notation Mode Switcher
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          NotationMode.entries.forEach { mode ->
            FilterChip(
              selected = playbackState.notationMode == mode,
              onClick = { onSetNotationMode(mode) },
              label = { Text(mode.label) },
            )
          }
        }

        // Tempo Multiplier & Manual Sync Offset
        Spacer(modifier = Modifier.height(6.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Speed ${(playbackState.tempoMultiplier * 100).toInt()}%",
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.width(96.dp),
          )
          Slider(
            value = playbackState.tempoMultiplier,
            onValueChange = onSetTempoMultiplier,
            valueRange = 0.5f..1.5f,
            modifier = Modifier.weight(1f),
          )
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Audio Sync Offset: ${syncStatus.manualOffsetMs} ms",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            OutlinedButton(onClick = { onAdjustSyncOffset(-50L) }) { Text("-50ms") }
            OutlinedButton(onClick = { onAdjustSyncOffset(50L) }) { Text("+50ms") }
          }
        }
      }
    }

    // Synchronized Lyrics Mini-Panel
    if (playbackState.showLyricsOverlay) {
      item {
        val currentMs = syncStatus.playbackPositionMs
        val activeLine = lyricsTrack.lines.firstOrNull { currentMs in it.startMs..it.endMs }
          ?: lyricsTrack.lines.firstOrNull()
        StudioCard(containerColor = MaterialTheme.colorScheme.surface) {
          Text(
            text = "SYNCED LYRICS",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.secondary,
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = activeLine?.text ?: lyricsTrack.availabilityNotice,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }
      }
    }

    // Empty State or Active Tab Canvas/Measures
    if (document == null || document.allEvents.isEmpty()) {
      item {
        StudioCard {
          Text(
            text = "No Tablature Generated Yet",
            style = MaterialTheme.typography.titleMedium,
          )
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = "Listen to live music, import an audio file, tap Add Note to compose manually, or run the Calibration Riff.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(10.dp))
          Button(onClick = onRunCalibrationRiff) {
            Text("Generate From Calibration Riff")
          }
        }
      }
    } else {
      // Upcoming Note Preview
      item {
        val allEvs = document.allEvents
        val activeEv = allEvs.firstOrNull { it.id == syncStatus.activeEventId }
        val nextEv = allEvs.firstOrNull { it.id == syncStatus.upcomingEventId }
        StudioCard(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Column {
              Text("NOW PLAYING", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
              val nowDesc = activeEv?.notes?.joinToString(" ") {
                "S${it.stringIndex + 1}:F${it.fret} (${MusicTheory.midiToNoteName(it.midiNote)})"
              } ?: "--"
              Text(nowDesc, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            Column(horizontalAlignment = Alignment.End) {
              Text("UPCOMING", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
              val nextDesc = nextEv?.notes?.joinToString(" ") {
                "S${it.stringIndex + 1}:F${it.fret} (${MusicTheory.midiToNoteName(it.midiNote)})"
              } ?: "End"
              Text(nextDesc, style = MaterialTheme.typography.titleMedium)
            }
          }
        }
      }

      // Chord Charts View (when CHORD_CHARTS or COMBINED)
      if ((playbackState.notationMode == NotationMode.CHORD_CHARTS || playbackState.notationMode == NotationMode.COMBINED) &&
        document.chordProgression.isNotEmpty()
      ) {
        item {
          val tabGen = remember { TabGenerator() }
          StudioCard {
            Text("Chord Shapes (${activeProfile.tuningName})", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
              items(document.chordProgression) { chord ->
                val shape = remember(chord, document.tuningMidiNotes) {
                  tabGen.generateChordShape(chord, document.tuningMidiNotes)
                }
                Surface(
                  shape = MaterialTheme.shapes.small,
                  color = MaterialTheme.colorScheme.surfaceContainerHigh,
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                  Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(shape.chordName, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.secondary)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                      text = shape.frets.joinToString(" ") { if (it < 0) "x" else it.toString() },
                      style = MaterialTheme.typography.labelMedium,
                    )
                  }
                }
              }
            }
          }
        }
      }

      // Synchronized Tablature Measures with Moving Playback Cursor
      if (playbackState.notationMode != NotationMode.CHORD_CHARTS) {
        item {
          StudioCard {
            Text(
              text = "Synchronized ${playbackState.notationMode.label} (Tap any note to edit)",
              style = MaterialTheme.typography.titleMedium,
            )
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(
              state = measureListState,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              items(document.measures, key = { it.index }) { measure ->
                TabMeasureCard(
                  measure = measure,
                  tuningMidiNotes = document.tuningMidiNotes,
                  notationMode = playbackState.notationMode,
                  isCurrentMeasure = syncStatus.currentMeasureIndex == measure.index,
                  activeEventId = syncStatus.activeEventId,
                  upcomingEventId = syncStatus.upcomingEventId,
                  playbackProgressInMeasure = if (syncStatus.currentMeasureIndex == measure.index && measure.durationMs > 0) {
                    ((syncStatus.playbackPositionMs - measure.startMs).toFloat() / measure.durationMs).coerceIn(0f, 1f)
                  } else -1f,
                  onTapMeasure = { onSeekMs(measure.startMs) },
                  onTapNote = { ev, note -> editingTarget = ev to note },
                )
              }
            }
          }
        }
      }
    }

    // Optional Consent-Gated Cloud AI Arrangement Insight
    item {
      StudioCard {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Cloud AI Arrangement Insight", style = MaterialTheme.typography.titleMedium)
            Text(
              text = if (cloudAiConsentGranted) "Enabled — sends transcribed note summary only on request."
              else "Disabled for privacy. Enable Cloud AI consent in Settings to request.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          OutlinedButton(
            onClick = onRequestAiInsight,
            enabled = document != null && aiInsightState !is AiInsightUiState.Loading,
            modifier = Modifier.testTag("ai_insight_button"),
          ) {
            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text(if (aiInsightState is AiInsightUiState.Loading) "Analyzing..." else "Analyze")
          }
        }
        when (aiInsightState) {
          is AiInsightUiState.Success -> {
            Spacer(modifier = Modifier.height(8.dp))
            Text("Key: ${aiInsightState.insight.suggestedKey}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Text(aiInsightState.insight.harmonicAnalysis, style = MaterialTheme.typography.bodyMedium)
            Spacer(modifier = Modifier.height(4.dp))
            Text(aiInsightState.insight.playablePositionAdvice, style = MaterialTheme.typography.bodyMedium)
            if (aiInsightState.insight.recommendedTechniques.isNotEmpty()) {
              Text(
                "Techniques: ${aiInsightState.insight.recommendedTechniques.joinToString(", ")}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary,
              )
            }
            Text(aiInsightState.insight.confidenceNote, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
          is AiInsightUiState.Error -> {
            Spacer(modifier = Modifier.height(6.dp))
            Text(aiInsightState.message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
          }
          else -> {}
        }
      }
    }

    // Save & Export Actions
    item {
      StudioCard {
        Text("Save & Export Tab", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Button(onClick = onSaveSession, modifier = Modifier.testTag("tab_save_button")) {
            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Save to Library")
          }
          OutlinedButton(onClick = onExportMidi, enabled = document != null) {
            Icon(Icons.Filled.Download, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Export .MID")
          }
          OutlinedButton(onClick = onExportMusicXml, enabled = document != null) {
            Text("Export MusicXML")
          }
          OutlinedButton(onClick = onExportWav, enabled = document != null) {
            Text("Export .WAV")
          }
        }
      }
      Spacer(modifier = Modifier.height(16.dp))
    }
  }

  // Note Edit Dialog (Manual Fret, String, Technique & Alternatives)
  editingTarget?.let { (ev, note) ->
    EditTabNoteDialog(
      note = note,
      stringCount = document?.tuningMidiNotes?.size ?: activeProfile.stringCount,
      maxFret = activeProfile.maxFret,
      onDismiss = { editingTarget = null },
      onConfirm = { sIdx, fret, tech ->
        onEditNote(ev.id, note.id, sIdx, fret, tech)
        editingTarget = null
      },
    )
  }

  if (showAddNoteDialog) {
    AddManualNoteDialog(
      tuningMidiNotes = document?.tuningMidiNotes ?: activeProfile.tuningMidiNotes,
      maxFret = activeProfile.maxFret,
      onDismiss = { showAddNoteDialog = false },
      onConfirm = { sIdx, fret ->
        onAddManualNote(sIdx, fret)
        showAddNoteDialog = false
      },
    )
  }
}

@Composable
private fun TabMeasureCard(
  measure: TabMeasure,
  tuningMidiNotes: List<Int>,
  notationMode: NotationMode,
  isCurrentMeasure: Boolean,
  activeEventId: String?,
  upcomingEventId: String?,
  playbackProgressInMeasure: Float,
  onTapMeasure: () -> Unit,
  onTapNote: (TabEvent, TabNote) -> Unit,
) {
  val border = if (isCurrentMeasure) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
  val cursorColor = MaterialTheme.colorScheme.primary
  val lineColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
  val stringCount = tuningMidiNotes.size.coerceAtLeast(1)

  Surface(
    shape = MaterialTheme.shapes.small,
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    border = BorderStroke(if (isCurrentMeasure) 2.dp else 1.dp, border),
    modifier = Modifier
      .width((measure.events.size.coerceAtLeast(3) * 56 + 44).dp)
      .clickable(onClick = onTapMeasure),
  ) {
    Column(modifier = Modifier.padding(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = "M${measure.index + 1}",
          style = MaterialTheme.typography.labelSmall,
          color = if (isCurrentMeasure) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        measure.chordLabel?.let {
          Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
        }
      }
      Spacer(modifier = Modifier.height(6.dp))

      Box(modifier = Modifier.fillMaxWidth()) {
        // String lines + Moving Playback Cursor Canvas
        Canvas(
          modifier = Modifier
            .fillMaxWidth()
            .height((stringCount * 24).dp)
        ) {
          val rowH = size.height / stringCount
          for (s in 0 until stringCount) {
            val y = rowH * s + rowH * 0.5f
            drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.5f)
          }
          if (playbackProgressInMeasure in 0f..1f) {
            val cx = size.width * playbackProgressInMeasure
            drawLine(cursorColor, Offset(cx, 0f), Offset(cx, size.height), strokeWidth = 4f)
          }
        }

        // Note Fret Markers aligned per string (highest string at top)
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Column(modifier = Modifier.width(24.dp)) {
            for (s in stringCount - 1 downTo 0) {
              Box(modifier = Modifier.height(24.dp), contentAlignment = Alignment.CenterStart) {
                Text(
                  text = MusicTheory.midiToPitchClassName(tuningMidiNotes[s]),
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }

          measure.events.forEach { ev ->
            val isActive = ev.id == activeEventId
            val isUpcoming = ev.id == upcomingEventId
            Column(modifier = Modifier.width(44.dp)) {
              for (s in stringCount - 1 downTo 0) {
                val note = ev.notes.firstOrNull { it.stringIndex == s }
                Box(
                  modifier = Modifier
                    .height(24.dp)
                    .fillMaxWidth()
                    .then(
                      if (note != null) Modifier.clickable { onTapNote(ev, note) } else Modifier
                    ),
                  contentAlignment = Alignment.Center,
                ) {
                  if (note != null) {
                    val badgeBg = when {
                      isActive -> MaterialTheme.colorScheme.primary
                      isUpcoming -> MaterialTheme.colorScheme.secondaryContainer
                      else -> MaterialTheme.colorScheme.surface
                    }
                    val badgeFg = when {
                      isActive -> MaterialTheme.colorScheme.onPrimary
                      isUpcoming -> MaterialTheme.colorScheme.secondary
                      else -> MaterialTheme.colorScheme.onSurface
                    }
                    val label = if (notationMode == NotationMode.STANDARD_NOTATION) {
                      MusicTheory.midiToNoteName(note.midiNote)
                    } else {
                      "${note.fret}${note.technique.symbol}"
                    }
                    Surface(
                      shape = MaterialTheme.shapes.small,
                      color = badgeBg,
                    ) {
                      Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = badgeFg,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditTabNoteDialog(
  note: TabNote,
  stringCount: Int,
  maxFret: Int,
  onDismiss: () -> Unit,
  onConfirm: (Int, Int, TabTechnique) -> Unit,
) {
  var selectedString by remember { mutableIntStateOf(note.stringIndex) }
  var selectedFret by remember { mutableIntStateOf(note.fret) }
  var selectedTech by remember { mutableStateOf(note.technique) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Edit Tab Note (${MusicTheory.midiToNoteName(note.midiNote)})") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("String (1 = lowest, $stringCount = highest): ${selectedString + 1}", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(onClick = { if (selectedString > 0) selectedString-- }) { Text("-") }
          OutlinedButton(onClick = { if (selectedString < stringCount - 1) selectedString++ }) { Text("+") }
        }
        Text("Fret: $selectedFret", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(onClick = { if (selectedFret > 0) selectedFret-- }) { Text("-1") }
          OutlinedButton(onClick = { if (selectedFret < maxFret) selectedFret++ }) { Text("+1") }
        }
        if (note.alternatives.isNotEmpty()) {
          Text("Alternative Playable Fingerings:", style = MaterialTheme.typography.labelSmall)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            note.alternatives.forEach { alt ->
              FilterChip(
                selected = selectedString == alt.stringIndex && selectedFret == alt.fret,
                onClick = {
                  selectedString = alt.stringIndex
                  selectedFret = alt.fret
                },
                label = { Text("S${alt.stringIndex + 1}:F${alt.fret}") },
              )
            }
          }
        }
        Text("Technique:", style = MaterialTheme.typography.labelSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          TabTechnique.entries.forEach { tech ->
            FilterChip(
              selected = selectedTech == tech,
              onClick = { selectedTech = tech },
              label = { Text(tech.label) },
            )
          }
        }
      }
    },
    confirmButton = {
      Button(onClick = { onConfirm(selectedString, selectedFret, selectedTech) }) {
        Text("Apply")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}

@Composable
private fun AddManualNoteDialog(
  tuningMidiNotes: List<Int>,
  maxFret: Int,
  onDismiss: () -> Unit,
  onConfirm: (Int, Int) -> Unit,
) {
  var stringIdx by remember { mutableIntStateOf(0) }
  var fret by remember { mutableIntStateOf(0) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Append Manual Tab Note") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val stringLabel = MusicTheory.midiToNoteName(tuningMidiNotes.getOrElse(stringIdx) { 40 })
        Text("String ${stringIdx + 1} ($stringLabel)", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(onClick = { if (stringIdx > 0) stringIdx-- }) { Text("Lower String") }
          OutlinedButton(onClick = { if (stringIdx < tuningMidiNotes.lastIndex) stringIdx++ }) { Text("Higher String") }
        }
        Text("Fret $fret -> ${MusicTheory.midiToNoteName(tuningMidiNotes.getOrElse(stringIdx) { 40 } + fret)}", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(onClick = { if (fret > 0) fret-- }) { Text("-1 Fret") }
          OutlinedButton(onClick = { if (fret < maxFret) fret++ }) { Text("+1 Fret") }
        }
      }
    },
    confirmButton = {
      Button(onClick = { onConfirm(stringIdx, fret) }) { Text("Add Note") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}
