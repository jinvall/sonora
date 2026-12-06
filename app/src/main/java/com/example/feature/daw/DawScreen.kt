package com.example.feature.daw

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.Piano
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import com.sonora.core.models.DawBridgeConfig
import com.sonora.core.models.InstrumentProfile
import com.sonora.core.models.MidiDeviceSummary
import com.sonora.core.models.MidiDirection
import com.sonora.core.models.MidiMappingConfig
import com.sonora.core.models.MidiMessageLog
import com.sonora.core.models.MusicTheory

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DawScreen(
  activeProfile: InstrumentProfile,
  midiDevices: List<MidiDeviceSummary>,
  midiLogs: List<MidiMessageLog>,
  midiConfig: MidiMappingConfig,
  dawBridgeConfig: DawBridgeConfig,
  hasTabToExport: Boolean,
  onRefreshMidi: () -> Unit,
  onConnectMidi: (Int) -> Unit,
  onDisconnectMidi: () -> Unit,
  onPlayVirtualFret: (stringIdx: Int, fret: Int) -> Unit,
  onSendTransportStart: () -> Unit,
  onSendTransportStop: () -> Unit,
  onSendProgramChange: (Int) -> Unit,
  onUpdateMidiConfig: (MidiMappingConfig) -> Unit,
  onUpdateDawBridgeConfig: (DawBridgeConfig) -> Unit,
  onSendTestOsc: () -> Unit,
  onExportMidi: () -> Unit,
  onExportMusicXml: () -> Unit,
  onExportWav: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var oscHost by remember(dawBridgeConfig.oscHost) { mutableStateOf(dawBridgeConfig.oscHost) }
  var oscPortText by remember(dawBridgeConfig.oscPort) { mutableStateOf(dawBridgeConfig.oscPort.toString()) }

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .padding(horizontal = 16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // Virtual Instrument Interactive Fretboard
    item {
      Spacer(modifier = Modifier.height(4.dp))
      StudioCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          Icon(Icons.Filled.Piano, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
          Column {
            Text("Virtual Instrument Surface", style = MaterialTheme.typography.titleLarge)
            Text(
              text = "${activeProfile.name} (${activeProfile.effectsPreset.label}) — Plays low-latency synth & sends MIDI",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          for (sIdx in activeProfile.tuningMidiNotes.lastIndex downTo 0) {
            val openMidi = activeProfile.tuningMidiNotes[sIdx]
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(4.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = MusicTheory.midiToNoteName(openMidi),
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.width(34.dp),
              )
              for (fret in 0..7) {
                Surface(
                  shape = MaterialTheme.shapes.small,
                  color = if (fret == 0) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                  onClick = { onPlayVirtualFret(sIdx, fret) },
                  modifier = Modifier.testTag("virtual_fret_${sIdx}_$fret"),
                ) {
                  Text(
                    text = MusicTheory.midiToPitchClassName(openMidi + fret),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                  )
                }
              }
            }
          }
        }
      }
    }

    // Connected USB / Bluetooth MIDI Devices
    item {
      StudioCard {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Filled.Cable, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
            Text("Android USB & Bluetooth MIDI", style = MaterialTheme.typography.titleMedium)
          }
          IconButton(onClick = onRefreshMidi) {
            Icon(Icons.Filled.Refresh, contentDescription = "Refresh MIDI devices")
          }
        }
        if (midiDevices.isEmpty()) {
          Text(
            text = "No USB or Bluetooth MIDI devices detected. Connect a USB MIDI controller/interface or pair a BLE-MIDI peripheral.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          midiDevices.forEach { dev ->
            Spacer(modifier = Modifier.height(6.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text("${dev.name} (${dev.transportType.label})", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                Text("In: ${dev.inputPortCount} • Out: ${dev.outputPortCount}", style = MaterialTheme.typography.labelSmall)
              }
              if (dev.isConnected) {
                OutlinedButton(onClick = onDisconnectMidi) { Text("Disconnect") }
              } else {
                Button(onClick = { onConnectMidi(dev.id) }) { Text("Connect") }
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(onClick = onSendTransportStart, modifier = Modifier.weight(1f)) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("MIDI Start")
          }
          OutlinedButton(onClick = onSendTransportStop, modifier = Modifier.weight(1f)) {
            Icon(Icons.Filled.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("MIDI Stop")
          }
          OutlinedButton(onClick = { onSendProgramChange(activeProfile.midiProgram) }, modifier = Modifier.weight(1f)) {
            Text("Prg #${activeProfile.midiProgram}")
          }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("Transmit MIDI Notes on Detection", style = MaterialTheme.typography.bodyMedium)
          Switch(
            checked = midiConfig.sendNotesOnDetect,
            onCheckedChange = { onUpdateMidiConfig(midiConfig.copy(sendNotesOnDetect = it)) },
          )
        }
      }
    }

    // Live MIDI Activity Monitor
    item {
      StudioCard {
        Text("MIDI Activity Monitor (In / Out)", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(6.dp))
        if (midiLogs.isEmpty()) {
          Text(
            text = "Tap the virtual fretboard or send MIDI Start/Stop to inspect live MIDI messages.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          midiLogs.takeLast(8).reversed().forEach { log ->
            val dirTag = if (log.direction == MidiDirection.IN) "IN " else "OUT"
            Text(
              text = "[$dirTag] ${log.statusDescription}  (${log.rawHex})",
              style = MaterialTheme.typography.labelSmall,
              color = if (log.direction == MidiDirection.IN) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
            )
          }
        }
      }
    }

    // DAW Export Options
    item {
      StudioCard {
        Text("DAW File Exports", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Button(onClick = onExportMidi, enabled = hasTabToExport) { Text("Standard MIDI (.mid)") }
          OutlinedButton(onClick = onExportMusicXml, enabled = hasTabToExport) { Text("MusicXML (.musicxml)") }
          OutlinedButton(onClick = onExportWav, enabled = hasTabToExport) { Text("Audio Mix (.wav)") }
        }
      }
    }

    // OSC / Desktop DAW Companion Bridge + Honest Android Platform Note
    item {
      StudioCard {
        Text("OSC / Desktop DAW Companion Bridge", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = "Note: Android does not host desktop VST/AU plugins natively. SONORA connects to desktop DAWs (Ableton, Reaper, Logic, FL Studio) via USB/BLE MIDI, MusicXML/SMF exports, or OSC over UDP.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = oscHost,
            onValueChange = { oscHost = it },
            label = { Text("Bridge Host IP") },
            singleLine = true,
            modifier = Modifier.weight(2f),
          )
          OutlinedTextField(
            value = oscPortText,
            onValueChange = { oscPortText = it },
            label = { Text("UDP Port") },
            singleLine = true,
            modifier = Modifier.weight(1f),
          )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(
            onClick = {
              onUpdateDawBridgeConfig(
                dawBridgeConfig.copy(
                  oscHost = oscHost.trim(),
                  oscPort = oscPortText.toIntOrNull() ?: 9000,
                )
              )
            },
          ) {
            Text("Save Endpoint")
          }
          Button(onClick = {
            onUpdateDawBridgeConfig(
              dawBridgeConfig.copy(
                oscHost = oscHost.trim(),
                oscPort = oscPortText.toIntOrNull() ?: 9000,
              )
            )
            onSendTestOsc()
          }) {
            Icon(Icons.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Send OSC Ping")
          }
        }
      }
      Spacer(modifier = Modifier.height(16.dp))
    }
  }
}
