package com.example.feature.listening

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.feature.components.ConfidenceBadge
import com.example.feature.components.HeroStudioBanner
import com.example.feature.components.MicPermissionCard
import com.example.feature.components.SpectrumWaveformCanvas
import com.example.feature.components.StudioCard
import com.sonora.core.models.AnalysisSnapshot
import com.sonora.core.models.AudioComponentType
import com.sonora.core.models.AudioDeviceInfoModel
import com.sonora.core.models.InstrumentProfile

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ListenScreen(
  snapshot: AnalysisSnapshot,
  activeProfile: InstrumentProfile,
  inputDevices: List<AudioDeviceInfoModel>,
  selectedDeviceId: Int?,
  hasMicPermission: Boolean,
  isRecordingWav: Boolean,
  showConfidenceBadges: Boolean,
  onRequestMicPermission: () -> Unit,
  onToggleListening: () -> Unit,
  onToggleRecording: () -> Unit,
  onSelectDevice: (Int) -> Unit,
  onSelectIsolation: (AudioComponentType) -> Unit,
  onImportAudioFile: () -> Unit,
  onRunCalibrationRiff: () -> Unit,
  onOpenLiveTabs: () -> Unit,
  onSaveSession: () -> Unit,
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
      HeroStudioBanner(
        title = if (snapshot.isListening) "Listening Live" else "SONORA Studio Ready",
        subtitle = "Active Profile: ${activeProfile.name} (${activeProfile.tuningName})",
        isLive = snapshot.isListening,
      )
    }

    if (!hasMicPermission) {
      item {
        MicPermissionCard(onRequestPermission = onRequestMicPermission)
      }
    }

    // Primary Listening & Capture Controls
    item {
      StudioCard {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column {
            Text(
              text = "Input: ${snapshot.inputSourceName}",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text = "${snapshot.sampleRateHz} Hz • Latency ~${snapshot.latencyEstimateMs.toInt()} ms • Level ${snapshot.inputLevelDb.toInt()} dB",
              style = MaterialTheme.typography.labelSmall,
              color = if (snapshot.isClipping) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          if (snapshot.isClipping) {
            Text(
              text = "CLIPPING",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.error,
              fontWeight = FontWeight.Bold,
            )
          }
        }

        Spacer(modifier = Modifier.height(12.dp))
        SpectrumWaveformCanvas(
          spectrum = snapshot.spectrumMagnitudes,
          waveform = snapshot.waveformSamples,
          isClipping = snapshot.isClipping,
        )
        Spacer(modifier = Modifier.height(12.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Button(
            onClick = onToggleListening,
            colors = ButtonDefaults.buttonColors(
              containerColor = if (snapshot.isListening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            ),
            modifier = Modifier
              .weight(1f)
              .testTag("listen_toggle_button"),
          ) {
            Icon(
              imageVector = if (snapshot.isListening) Icons.Filled.Stop else Icons.Filled.Mic,
              contentDescription = null,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(if (snapshot.isListening) "Stop Listening" else "Listen Live")
          }

          OutlinedButton(
            onClick = onToggleRecording,
            modifier = Modifier.testTag("record_wav_button"),
          ) {
            Icon(
              imageVector = if (isRecordingWav) Icons.Filled.Stop else Icons.Filled.FiberManualRecord,
              contentDescription = "Record local WAV",
              tint = if (isRecordingWav) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
              modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(if (isRecordingWav) "Stop Rec" else "Record")
          }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = onImportAudioFile,
            modifier = Modifier
              .weight(1f)
              .testTag("import_audio_button"),
          ) {
            Icon(Icons.Filled.AudioFile, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Import Audio")
          }
          OutlinedButton(
            onClick = onRunCalibrationRiff,
            modifier = Modifier
              .weight(1f)
              .testTag("calibration_riff_button"),
          ) {
            Icon(Icons.Filled.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Calibration Riff")
          }
        }
      }
    }

    // Real-time Musical Telemetry (BPM, Key, Chord, Note)
    item {
      StudioCard {
        Text(
          text = "Real-Time Musical Analysis",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          MetricTile(
            label = "NOTE / PITCH",
            value = snapshot.detectedNoteName,
            sub = if (snapshot.detectedFrequencyHz > 0.0) "${"%.1f".format(snapshot.detectedFrequencyHz)} Hz" else "Waiting",
            confidence = snapshot.pitchConfidence,
            showConfidence = showConfidenceBadges,
            modifier = Modifier.weight(1f),
          )
          MetricTile(
            label = "TEMPO",
            value = "${snapshot.detectedBpm.toInt()} BPM",
            sub = "Bar ${snapshot.currentMeasure} • Beat ${snapshot.currentBeatInMeasure}",
            confidence = snapshot.bpmConfidence,
            showConfidence = showConfidenceBadges,
            modifier = Modifier.weight(1f),
          )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          MetricTile(
            label = "CHORD",
            value = snapshot.activeChord?.symbol ?: "--",
            sub = snapshot.activeChord?.quality ?: "Listening for harmony",
            confidence = snapshot.activeChord?.confidence ?: 0f,
            showConfidence = showConfidenceBadges,
            modifier = Modifier.weight(1f),
          )
          MetricTile(
            label = "KEY / SCALE",
            value = snapshot.detectedKey,
            sub = if (snapshot.keyConfidence > 0.35f) "Krumhansl profile" else "Accumulating chroma",
            confidence = snapshot.keyConfidence,
            showConfidence = showConfidenceBadges,
            modifier = Modifier.weight(1f),
          )
        }
      }
    }

    // Audio Input Device Selection
    if (inputDevices.isNotEmpty()) {
      item {
        StudioCard {
          Text(
            text = "Audio Input Source",
            style = MaterialTheme.typography.titleMedium,
          )
          Spacer(modifier = Modifier.height(8.dp))
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            inputDevices.forEach { dev ->
              val selected = (selectedDeviceId == dev.id) || (selectedDeviceId == null && dev.isDefault)
              FilterChip(
                selected = selected,
                onClick = { onSelectDevice(dev.id) },
                label = { Text(dev.name) },
              )
            }
          }
        }
      }
    }

    // Instrument Focus / Isolation Selector
    item {
      StudioCard {
        Text(
          text = "Isolate Instrument Component",
          style = MaterialTheme.typography.titleMedium,
        )
        Text(
          text = "Select an instrument frequency band to focus transcription and tab generation.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          AudioComponentType.entries.filter { it != AudioComponentType.OTHER }.forEach { comp ->
            FilterChip(
              selected = snapshot.isolatedInstrument == comp,
              onClick = { onSelectIsolation(comp) },
              label = { Text(comp.displayName) },
            )
          }
        }
      }
    }

    // Detected Instruments Confidence Meter
    item {
      StudioCard {
        Text(
          text = "Detected Musical Components",
          style = MaterialTheme.typography.titleMedium,
        )
        Spacer(modifier = Modifier.height(8.dp))
        if (snapshot.detectedInstruments.isEmpty()) {
          Text(
            text = "Start listening or import an audio file to inspect instrument spectral confidence.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          snapshot.detectedInstruments.take(6).forEach { inst ->
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = inst.component.displayName,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.widthIn(min = 132.dp),
              )
              LinearProgressIndicator(
                progress = { inst.confidence },
                modifier = Modifier
                  .weight(1f)
                  .height(8.dp),
                color = if (inst.isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "${(inst.confidence * 100).toInt()}%",
                style = MaterialTheme.typography.labelSmall,
              )
            }
          }
        }
      }
    }

    // Quick Session Actions
    item {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Button(
          onClick = onOpenLiveTabs,
          modifier = Modifier
            .weight(1f)
            .testTag("open_live_tabs_button"),
        ) {
          Icon(Icons.Filled.MusicNote, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Open Live Tabs")
        }
        OutlinedButton(
          onClick = onSaveSession,
          modifier = Modifier
            .weight(1f)
            .testTag("save_session_button"),
        ) {
          Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(modifier = Modifier.width(6.dp))
          Text("Save Session")
        }
      }
    }
  }
}

@Composable
private fun MetricTile(
  label: String,
  value: String,
  sub: String,
  confidence: Float,
  showConfidence: Boolean,
  modifier: Modifier = Modifier,
) {
  StudioCard(
    modifier = modifier,
    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.height(4.dp))
    Text(
      text = value,
      style = MaterialTheme.typography.titleLarge,
      color = MaterialTheme.colorScheme.primary,
      fontWeight = FontWeight.Bold,
    )
    Text(
      text = sub,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (showConfidence) {
      Spacer(modifier = Modifier.height(6.dp))
      ConfidenceBadge(confidence = confidence, label = "Conf")
    }
  }
}
