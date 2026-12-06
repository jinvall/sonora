package com.example.feature.library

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.feature.components.StudioCard
import com.sonora.core.models.FavoriteSnippet
import com.sonora.core.models.TranscriptionSession

private enum class LibraryFilter(val label: String) {
  ALL("All"),
  FAVORITES("Favorites"),
  SNIPPETS("Riffs & Chords"),
}

private enum class LibrarySort(val label: String) {
  RECENT("Recent"),
  TITLE("Title"),
  BPM("Tempo"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LibraryScreen(
  sessions: List<TranscriptionSession>,
  snippets: List<FavoriteSnippet>,
  onOpenSession: (TranscriptionSession) -> Unit,
  onToggleFavorite: (TranscriptionSession) -> Unit,
  onDeleteSession: (TranscriptionSession) -> Unit,
  onDeleteSnippet: (String) -> Unit,
  onExportBackup: () -> Unit,
  onRestoreBackup: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var query by remember { mutableStateOf("") }
  var filter by remember { mutableStateOf(LibraryFilter.ALL) }
  var sort by remember { mutableStateOf(LibrarySort.RECENT) }

  val filteredSessions = remember(sessions, query, filter, sort) {
    sessions
      .filter { session ->
        val matchesFilter = when (filter) {
          LibraryFilter.ALL -> true
          LibraryFilter.FAVORITES -> session.isFavorite
          LibraryFilter.SNIPPETS -> false
        }
        val matchesQuery = query.isBlank() ||
          session.title.contains(query, ignoreCase = true) ||
          session.instrumentName.contains(query, ignoreCase = true) ||
          session.tags.any { it.contains(query, ignoreCase = true) }
        matchesFilter && matchesQuery
      }
      .let { list ->
        when (sort) {
          LibrarySort.RECENT -> list.sortedByDescending { it.updatedAtMs }
          LibrarySort.TITLE -> list.sortedBy { it.title.lowercase() }
          LibrarySort.BPM -> list.sortedByDescending { it.tabDocument.tempoBpm }
        }
      }
  }

  val filteredSnippets = remember(snippets, query, filter) {
    if (filter == LibraryFilter.FAVORITES) emptyList()
    else snippets.filter {
      query.isBlank() || it.title.contains(query, ignoreCase = true) || it.summary.contains(query, ignoreCase = true)
    }
  }

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .padding(horizontal = 16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Spacer(modifier = Modifier.height(4.dp))
      StudioCard {
        Text("Offline Music Library", style = MaterialTheme.typography.titleLarge)
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
          value = query,
          onValueChange = { query = it },
          placeholder = { Text("Search sessions, tags, chords, instruments...") },
          leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("library_search_input"),
        )
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          LibraryFilter.entries.forEach { f ->
            FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f.label) })
          }
          LibrarySort.entries.forEach { s ->
            FilterChip(selected = sort == s, onClick = { sort = s }, label = { Text("Sort: ${s.label}") })
          }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(onClick = onExportBackup, modifier = Modifier.weight(1f)) {
            Icon(Icons.Filled.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Backup JSON")
          }
          OutlinedButton(onClick = onRestoreBackup, modifier = Modifier.weight(1f)) {
            Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Restore JSON")
          }
        }
      }
    }

    if (filteredSessions.isEmpty() && filteredSnippets.isEmpty()) {
      item {
        StudioCard {
          Text("No Saved Sessions Yet", style = MaterialTheme.typography.titleMedium)
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = "Transcribe live audio, import an audio file, or create a tab and tap Save Session to store it offline here.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    if (filteredSessions.isNotEmpty()) {
      items(filteredSessions, key = { it.id }) { session ->
        StudioCard {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(session.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
              Text(
                text = "${session.instrumentName} • ${session.tabDocument.tempoBpm.toInt()} BPM • ${session.tabDocument.keySignature}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              if (session.tags.isNotEmpty()) {
                Text(
                  text = session.tags.joinToString("  •  ") { "#$it" },
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.secondary,
                )
              }
            }
            IconButton(onClick = { onToggleFavorite(session) }) {
              Icon(
                imageVector = if (session.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                contentDescription = "Toggle Favorite",
                tint = if (session.isFavorite) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          Spacer(modifier = Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Button(onClick = { onOpenSession(session) }) {
              Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
              Spacer(modifier = Modifier.width(4.dp))
              Text("Open in Tabs")
            }
            IconButton(onClick = { onDeleteSession(session) }) {
              Icon(Icons.Filled.Delete, contentDescription = "Delete session and local audio")
            }
          }
        }
      }
    }

    if (filteredSnippets.isNotEmpty()) {
      items(filteredSnippets, key = { it.id }) { snippet ->
        StudioCard {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(snippet.title, style = MaterialTheme.typography.titleMedium)
              Text(snippet.summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary)
            }
            IconButton(onClick = { onDeleteSnippet(snippet.id) }) {
              Icon(Icons.Filled.Delete, contentDescription = "Delete snippet")
            }
          }
        }
      }
    }
    item { Spacer(modifier = Modifier.height(16.dp)) }
  }
}
