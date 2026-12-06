package com.example.feature.lyrics

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.feature.components.ConfidenceBadge
import com.example.feature.components.StudioCard
import com.sonora.core.models.LyricsSourceType
import com.sonora.core.models.LyricsTrack
import com.sonora.core.models.SyncStatus

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LyricsScreen(
  lyricsTrack: LyricsTrack,
  syncStatus: SyncStatus,
  isDictating: Boolean,
  partialVocalText: String,
  onToggleVocalDictation: () -> Unit,
  onImportLyricsText: (title: String, content: String) -> Unit,
  onImportLrcFile: () -> Unit,
  onStampLineNow: (lineId: String) -> Unit,
  modifier: Modifier = Modifier,
) {
  var showPasteDialog by remember { mutableStateOf(false) }
  val listState = rememberLazyListState()
  val currentMs = syncStatus.playbackPositionMs

  val activeLineIdx = remember(lyricsTrack.lines, currentMs) {
    lyricsTrack.lines.indexOfFirst { currentMs in it.startMs..it.endMs }
  }

  LaunchedEffect(activeLineIdx) {
    if (activeLineIdx >= 0) {
      listState.animateScrollToItem(activeLineIdx)
    }
  }

  LazyColumn(
    state = listState,
    modifier = modifier
      .fillMaxSize()
      .padding(horizontal = 16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Spacer(modifier = Modifier.height(4.dp))
      StudioCard {
        Text(lyricsTrack.title, style = MaterialTheme.typography.titleLarge)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = "${lyricsTrack.sourceType.label} • ${lyricsTrack.availabilityNotice}",
          style = MaterialTheme.typography.bodyMedium,
          color = if (lyricsTrack.sourceType == LyricsSourceType.UNAVAILABLE) {
            MaterialTheme.colorScheme.secondary
          } else {
            MaterialTheme.colorScheme.onSurfaceVariant
          },
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Button(
            onClick = onToggleVocalDictation,
            modifier = Modifier
              .weight(1f)
              .testTag("vocal_dictation_button"),
          ) {
            Icon(
              imageVector = if (isDictating) Icons.Filled.Stop else Icons.Filled.Mic,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (isDictating) "Stop Dictation" else "Live Dictation")
          }
          OutlinedButton(
            onClick = { showPasteDialog = true },
            modifier = Modifier
              .weight(1f)
              .testTag("paste_lyrics_button"),
          ) {
            Icon(Icons.Filled.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Enter / Paste")
          }
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
          onClick = onImportLrcFile,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("import_lrc_button"),
        ) {
          Icon(Icons.Filled.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Import Authorized .LRC / .TXT File")
        }

        if (partialVocalText.isNotBlank()) {
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text = "Hearing: \"$partialVocalText\"",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.primary,
          )
        }
      }
    }

    if (lyricsTrack.lines.isEmpty()) {
      item {
        StudioCard {
          Text("Transcription Unavailable", style = MaterialTheme.typography.titleMedium)
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = "SONORA never fabricates or pulls unverified commercial lyrics. Use Live Vocal Dictation or import/paste authorized lyrics with optional LRC timestamps.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    } else {
      items(lyricsTrack.lines, key = { it.id }) { line ->
        val isActive = currentMs in line.startMs..line.endMs
        Surface(
          shape = MaterialTheme.shapes.medium,
          color = if (isActive) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
          border = BorderStroke(
            width = if (isActive) 1.5.dp else 1.dp,
            color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
          ),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(14.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = formatTimestamp(line.startMs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
              )
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                ConfidenceBadge(confidence = line.confidence)
                OutlinedButton(onClick = { onStampLineNow(line.id) }) {
                  Icon(Icons.Filled.Timer, contentDescription = null, modifier = Modifier.size(14.dp))
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Tap Sync")
                }
              }
            }
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              if (line.words.isEmpty()) {
                Text(line.text, style = MaterialTheme.typography.titleMedium)
              } else {
                line.words.forEach { word ->
                  val wordActive = currentMs in word.startMs..word.endMs
                  Text(
                    text = word.text,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (wordActive) FontWeight.Bold else FontWeight.Normal,
                    color = when {
                      wordActive -> MaterialTheme.colorScheme.secondary
                      isActive -> MaterialTheme.colorScheme.onPrimaryContainer
                      else -> MaterialTheme.colorScheme.onSurface
                    },
                  )
                }
              }
            }
          }
        }
      }
    }
    item { Spacer(modifier = Modifier.height(16.dp)) }
  }

  if (showPasteDialog) {
    PasteLyricsDialog(
      onDismiss = { showPasteDialog = false },
      onConfirm = { title, content ->
        onImportLyricsText(title, content)
        showPasteDialog = false
      },
    )
  }
}

@Composable
private fun PasteLyricsDialog(
  onDismiss: () -> Unit,
  onConfirm: (String, String) -> Unit,
) {
  var title by remember { mutableStateOf("My Song Lyrics") }
  var body by remember { mutableStateOf("") }
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Enter Authorized Lyrics or LRC") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = title,
          onValueChange = { title = it },
          label = { Text("Title") },
          singleLine = true,
          modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
          value = body,
          onValueChange = { body = it },
          label = { Text("Paste LRC ([00:12.50] Line...) or plain lines") },
          minLines = 5,
          maxLines = 9,
          modifier = Modifier.fillMaxWidth(),
        )
      }
    },
    confirmButton = {
      Button(onClick = { onConfirm(title, body) }) { Text("Load Lyrics") }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}

private fun formatTimestamp(ms: Long): String {
  val totalSec = (ms / 1000L).coerceAtLeast(0L)
  val m = totalSec / 60L
  val s = totalSec % 60L
  val cs = (ms % 1000L) / 10L
  return "%02d:%02d.%02d".format(m, s, cs)
}
