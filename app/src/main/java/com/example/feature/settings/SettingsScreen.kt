package com.example.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.feature.components.StudioCard
import com.sonora.core.models.AppSettingsSnapshot

@Composable
fun SettingsScreen(
  settings: AppSettingsSnapshot,
  onUpdateSettings: ((AppSettingsSnapshot) -> AppSettingsSnapshot) -> Unit,
  modifier: Modifier = Modifier,
) {
  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .padding(horizontal = 16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item {
      Spacer(modifier = Modifier.height(4.dp))
      StudioCard {
        Text("Audio & DSP Calibration", style = MaterialTheme.typography.titleLarge)
        Spacer(modifier = Modifier.height(8.dp))
        Text("A4 Reference Pitch: ${settings.a4ReferenceHz.toInt()} Hz", style = MaterialTheme.typography.labelLarge)
        Slider(
          value = settings.a4ReferenceHz,
          onValueChange = { hz -> onUpdateSettings { it.copy(a4ReferenceHz = hz) } },
          valueRange = 415f..465f,
        )
        Text("Noise Gate Threshold: ${settings.noiseGateDb.toInt()} dB", style = MaterialTheme.typography.labelLarge)
        Slider(
          value = settings.noiseGateDb,
          onValueChange = { db -> onUpdateSettings { it.copy(noiseGateDb = db) } },
          valueRange = -72f..-28f,
        )
        Text("Sample Rate", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          listOf(44100, 48000).forEach { sr ->
            FilterChip(
              selected = settings.sampleRateHz == sr,
              onClick = { onUpdateSettings { it.copy(sampleRateHz = sr) } },
              label = { Text("${sr / 1000.0} kHz") },
            )
          }
        }
      }
    }

    item {
      StudioCard {
        Text("Display & Notation Preferences", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(6.dp))
        SettingToggleRow(
          title = "Show Confidence Indicators",
          subtitle = "Display certainty badges for pitch, chords, BPM, and AI guesses",
          checked = settings.showConfidenceBadges,
          onCheckedChange = { v -> onUpdateSettings { it.copy(showConfidenceBadges = v) } },
        )
        SettingToggleRow(
          title = "Auto-Scroll Live Tabs",
          subtitle = "Keep playback cursor and active measure centered during music sync",
          checked = settings.autoScrollTabs,
          onCheckedChange = { v -> onUpdateSettings { it.copy(autoScrollTabs = v) } },
        )
        SettingToggleRow(
          title = "Prefer Flat Note Names (Bb, Eb)",
          subtitle = "Use flat enharmonic spelling instead of sharps",
          checked = settings.preferredFlatNotation,
          onCheckedChange = { v -> onUpdateSettings { it.copy(preferredFlatNotation = v) } },
        )
      }
    }

    item {
      StudioCard(borderColor = MaterialTheme.colorScheme.secondary) {
        Text("Privacy, Offline Mode & Cloud AI Consent", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = "Core tuning, DSP transcription, tab generation, MIDI I/O, and library storage run 100% offline on-device. Microphone audio is never uploaded.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
        SettingToggleRow(
          title = "Optional Cloud AI Arrangement Assistant",
          subtitle = "Allow sending transcribed note metadata (not raw audio) to Gemini via Firebase AI Logic when you tap Analyze",
          checked = settings.cloudAiConsentGranted,
          onCheckedChange = { v -> onUpdateSettings { it.copy(cloudAiConsentGranted = v) } },
          testTag = "cloud_ai_consent_switch",
        )
      }
      Spacer(modifier = Modifier.height(16.dp))
    }
  }
}

@Composable
private fun SettingToggleRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  testTag: String? = null,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 6.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
      Text(title, style = MaterialTheme.typography.bodyLarge)
      Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Switch(
      checked = checked,
      onCheckedChange = onCheckedChange,
      modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier,
    )
  }
}
