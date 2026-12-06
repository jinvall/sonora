package com.example.feature.instruments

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.sonora.core.models.BuiltInTunings
import com.sonora.core.models.DifficultyLevel
import com.sonora.core.models.EffectsPreset
import com.sonora.core.models.InstrumentProfile
import com.sonora.core.models.InstrumentType
import com.sonora.core.models.MusicTheory
import com.sonora.core.models.NotationMode
import com.sonora.core.models.PlayingPosition
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InstrumentsScreen(
  profiles: List<InstrumentProfile>,
  activeProfile: InstrumentProfile,
  onSelectActive: (String) -> Unit,
  onSaveProfile: (InstrumentProfile) -> Unit,
  onDuplicateProfile: (InstrumentProfile) -> Unit,
  onDeleteProfile: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  var editingProfile by remember { mutableStateOf<InstrumentProfile?>(null) }

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .padding(horizontal = 16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Spacer(modifier = Modifier.height(4.dp))
      StudioCard {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("Instrument Profiles", style = MaterialTheme.typography.titleLarge)
            Text(
              text = "Active: ${activeProfile.name} (${activeProfile.tuningMidiNotes.joinToString(" ") { MusicTheory.midiToNoteName(it) }})",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.primary,
            )
          }
          Button(
            onClick = {
              editingProfile = InstrumentProfile(
                id = UUID.randomUUID().toString(),
                name = "Custom Guitar",
                instrumentType = InstrumentType.GUITAR_6,
                stringCount = 6,
                tuningMidiNotes = BuiltInTunings.STANDARD_E_GUITAR.stringMidiNotes,
                tuningName = "Custom Tuning",
              )
            },
            modifier = Modifier.testTag("create_profile_button"),
          ) {
            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("New")
          }
        }
      }
    }

    items(profiles, key = { it.id }) { profile ->
      val isActive = profile.id == activeProfile.id
      StudioCard(
        borderColor = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(profile.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
              if (isActive) {
                Icon(
                  Icons.Filled.CheckCircle,
                  contentDescription = "Active Profile",
                  tint = MaterialTheme.colorScheme.tertiary,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
            Text(
              text = "${profile.instrumentType.displayName} • ${profile.tuningName}",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = profile.tuningMidiNotes.joinToString(" - ") { MusicTheory.midiToNoteName(it) },
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.secondary,
            )
          }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = "Pos: ${profile.playingPosition.label} • Diff: ${profile.difficulty.label} • FX: ${profile.effectsPreset.label} • MIDI Ch ${profile.midiChannel}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (!isActive) {
            Button(
              onClick = { onSelectActive(profile.id) },
              modifier = Modifier.testTag("activate_profile_${profile.id}"),
            ) {
              Text("Set Active")
            }
          } else {
            OutlinedButton(onClick = { editingProfile = profile }) {
              Text("Configure Active")
            }
          }
          Row {
            IconButton(onClick = { editingProfile = profile }) {
              Icon(Icons.Filled.Edit, contentDescription = "Edit profile")
            }
            IconButton(onClick = { onDuplicateProfile(profile) }) {
              Icon(Icons.Filled.ContentCopy, contentDescription = "Duplicate profile")
            }
            IconButton(
              onClick = { onDeleteProfile(profile.id) },
              enabled = profiles.size > 1,
            ) {
              Icon(Icons.Filled.Delete, contentDescription = "Delete profile")
            }
          }
        }
      }
    }
    item { Spacer(modifier = Modifier.height(16.dp)) }
  }

  editingProfile?.let { prof ->
    ProfileEditorDialog(
      initial = prof,
      onDismiss = { editingProfile = null },
      onSave = { updated ->
        onSaveProfile(updated)
        editingProfile = null
      },
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileEditorDialog(
  initial: InstrumentProfile,
  onDismiss: () -> Unit,
  onSave: (InstrumentProfile) -> Unit,
) {
  var name by remember { mutableStateOf(initial.name) }
  var type by remember { mutableStateOf(initial.instrumentType) }
  var tuningNotes by remember { mutableStateOf(initial.tuningMidiNotes) }
  var tuningName by remember { mutableStateOf(initial.tuningName) }
  var position by remember { mutableStateOf(initial.playingPosition) }
  var difficulty by remember { mutableStateOf(initial.difficulty) }
  var notation by remember { mutableStateOf(initial.notationMode) }
  var effects by remember { mutableStateOf(initial.effectsPreset) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Instrument Profile") },
    text = {
      LazyColumn(
        modifier = Modifier.height(420.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        item {
          OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Profile Name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
          )
        }
        item {
          Text("Instrument Type", style = MaterialTheme.typography.labelLarge)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            InstrumentType.entries.forEach { t ->
              FilterChip(
                selected = type == t,
                onClick = {
                  type = t
                  val preset = BuiltInTunings.ALL.firstOrNull { it.instrumentType == t }
                  if (preset != null) {
                    tuningNotes = preset.stringMidiNotes
                    tuningName = preset.name
                  }
                },
                label = { Text(t.displayName) },
              )
            }
          }
        }
        item {
          Text("Tuning Preset", style = MaterialTheme.typography.labelLarge)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            BuiltInTunings.ALL.filter { it.instrumentType == type || type == InstrumentType.CUSTOM }.forEach { preset ->
              FilterChip(
                selected = tuningNotes == preset.stringMidiNotes,
                onClick = {
                  tuningNotes = preset.stringMidiNotes
                  tuningName = preset.name
                },
                label = { Text(preset.name) },
              )
            }
          }
        }
        item {
          Text("Fine-Tune Strings (Low -> High)", style = MaterialTheme.typography.labelLarge)
          tuningNotes.forEachIndexed { idx, midi ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text("String ${idx + 1}: ${MusicTheory.midiToNoteName(midi)}", style = MaterialTheme.typography.labelMedium)
              Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedButton(onClick = {
                  tuningNotes = tuningNotes.toMutableList().also { it[idx] = (midi - 1).coerceAtLeast(18) }
                  tuningName = "Custom (${tuningNotes.joinToString(" ") { MusicTheory.midiToPitchClassName(it) }})"
                }) { Text("-1 st") }
                OutlinedButton(onClick = {
                  tuningNotes = tuningNotes.toMutableList().also { it[idx] = (midi + 1).coerceAtMost(88) }
                  tuningName = "Custom (${tuningNotes.joinToString(" ") { MusicTheory.midiToPitchClassName(it) }})"
                }) { Text("+1 st") }
              }
            }
          }
        }
        item {
          Text("Playing Position", style = MaterialTheme.typography.labelLarge)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PlayingPosition.entries.forEach { pos ->
              FilterChip(selected = position == pos, onClick = { position = pos }, label = { Text(pos.label) })
            }
          }
        }
        item {
          Text("Difficulty & Fret Span", style = MaterialTheme.typography.labelLarge)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DifficultyLevel.entries.forEach { d ->
              FilterChip(selected = difficulty == d, onClick = { difficulty = d }, label = { Text(d.label) })
            }
          }
        }
        item {
          Text("Notation & Effects", style = MaterialTheme.typography.labelLarge)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            NotationMode.entries.forEach { m ->
              FilterChip(selected = notation == m, onClick = { notation = m }, label = { Text(m.label) })
            }
          }
          FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            EffectsPreset.entries.forEach { fx ->
              FilterChip(selected = effects == fx, onClick = { effects = fx }, label = { Text(fx.label) })
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          onSave(
            initial.copy(
              name = name.ifBlank { type.displayName },
              instrumentType = type,
              stringCount = tuningNotes.size,
              tuningMidiNotes = tuningNotes,
              tuningName = tuningName,
              playingPosition = position,
              difficulty = difficulty,
              notationMode = notation,
              effectsPreset = effects,
              maxFret = type.maxFret,
            )
          )
        }
      ) {
        Text("Save Profile")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}
