package com.example.feature.tuner

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.TunerUiState
import com.example.feature.components.ConfidenceBadge
import com.example.feature.components.MicPermissionCard
import com.example.feature.components.StudioCard
import com.sonora.core.models.AnalysisSnapshot
import com.sonora.core.models.InstrumentProfile
import com.sonora.core.models.MusicTheory
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TunerScreen(
  snapshot: AnalysisSnapshot,
  activeProfile: InstrumentProfile,
  tunerState: TunerUiState,
  a4ReferenceHz: Float,
  hasMicPermission: Boolean,
  onRequestMicPermission: () -> Unit,
  onToggleListening: () -> Unit,
  onSelectString: (Int?) -> Unit,
  onSetA4Calibration: (Float) -> Unit,
  onPlayReferenceTone: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val targetMidi = tunerState.selectedStringIndex?.let { idx ->
    activeProfile.tuningMidiNotes.getOrNull(idx)
  }
  val displayCents = if (targetMidi != null && snapshot.detectedFrequencyHz > 0.0) {
    val exact = MusicTheory.frequencyToExactMidi(snapshot.detectedFrequencyHz, a4ReferenceHz.toDouble())
    ((exact - targetMidi) * 100.0).coerceIn(-50.0, 50.0)
  } else {
    snapshot.centDeviation.coerceIn(-50.0, 50.0)
  }

  val isReliable = snapshot.pitchConfidence >= 0.65f && snapshot.detectedFrequencyHz > 0.0
  val isInTune = isReliable && abs(displayCents) <= 5.0
  val tuningDirection = when {
    !isReliable -> "Play a steady string"
    isInTune -> "IN TUNE"
    displayCents < -5.0 -> "FLAT (${"%.1f".format(displayCents)} ct) — Tune Up"
    else -> "SHARP (+${"%.1f".format(displayCents)} ct) — Tune Down"
  }

  LazyColumn(
    modifier = modifier
      .fillMaxSize()
      .padding(horizontal = 16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    if (!hasMicPermission) {
      item {
        Spacer(modifier = Modifier.height(4.dp))
        MicPermissionCard(onRequestPermission = onRequestMicPermission)
      }
    }

    // Main Precision Chromatic Gauge
    item {
      Spacer(modifier = Modifier.height(4.dp))
      StudioCard(
        borderColor = when {
          isInTune -> MaterialTheme.colorScheme.tertiary
          snapshot.isClipping -> MaterialTheme.colorScheme.error
          else -> MaterialTheme.colorScheme.outline
        }
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column {
            Text(activeProfile.name, style = MaterialTheme.typography.titleMedium)
            Text(activeProfile.tuningName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
          ConfidenceBadge(
            confidence = snapshot.pitchConfidence,
            label = if (snapshot.isSignalStable) "Locked" else "Signal",
          )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Analog Needle Arc Gauge
        TunerNeedleGauge(
          cents = if (isReliable) displayCents.toFloat() else 0f,
          isReliable = isReliable,
          isInTune = isInTune,
        )

        Column(
          modifier = Modifier.fillMaxWidth(),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          val noteDisplay = when {
            targetMidi != null -> "${MusicTheory.midiToNoteName(targetMidi)} (Target)"
            isReliable -> snapshot.detectedNoteName
            else -> "--"
          }
          Text(
            text = noteDisplay,
            style = MaterialTheme.typography.displayLarge,
            color = when {
              isInTune -> MaterialTheme.colorScheme.tertiary
              isReliable -> MaterialTheme.colorScheme.primary
              else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
          )
          Text(
            text = if (isReliable) {
              "${"%.2f".format(snapshot.detectedFrequencyHz)} Hz  •  ${"%+.1f".format(displayCents)} cents"
            } else {
              "0.00 Hz  •  Waiting for signal"
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            text = tuningDirection,
            style = MaterialTheme.typography.titleMedium,
            color = when {
              isInTune -> MaterialTheme.colorScheme.tertiary
              isReliable -> MaterialTheme.colorScheme.secondary
              else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
            fontWeight = FontWeight.Bold,
          )
        }

        Spacer(modifier = Modifier.height(12.dp))
        Button(
          onClick = onToggleListening,
          colors = ButtonDefaults.buttonColors(
            containerColor = if (snapshot.isListening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
          ),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("tuner_listen_button"),
        ) {
          Icon(
            imageVector = if (snapshot.isListening) Icons.Filled.Stop else Icons.Filled.Mic,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(if (snapshot.isListening) "Stop Tuner" else "Activate Mic Tuner")
        }
      }
    }

    // String Selector (Auto vs Manual String + Tap to Hear Reference Pitch)
    item {
      StudioCard {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("String Selection", style = MaterialTheme.typography.titleMedium)
          FilterChip(
            selected = tunerState.selectedStringIndex == null,
            onClick = { onSelectString(null) },
            label = { Text("Auto Chromatic") },
          )
        }
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          activeProfile.tuningMidiNotes.forEachIndexed { idx, midi ->
            val selected = tunerState.selectedStringIndex == idx
            val autoMatched = tunerState.selectedStringIndex == null &&
              isReliable && snapshot.detectedMidiNote == midi
            Surface(
              shape = MaterialTheme.shapes.small,
              color = when {
                selected -> MaterialTheme.colorScheme.primaryContainer
                autoMatched -> MaterialTheme.colorScheme.tertiaryContainer
                else -> MaterialTheme.colorScheme.surfaceContainerHigh
              },
              border = BorderStroke(
                1.dp,
                if (selected || autoMatched) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
              ),
              onClick = {
                onSelectString(if (selected) null else idx)
                onPlayReferenceTone(idx)
              },
              modifier = Modifier.testTag("tuner_string_$idx"),
            ) {
              Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
              ) {
                Text(
                  text = MusicTheory.midiToNoteName(midi),
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                )
                Text(
                  text = "${"%.1f".format(MusicTheory.midiToFrequency(midi, a4ReferenceHz.toDouble()))} Hz",
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
          text = "Tap any string chip to lock target and hear its calibrated reference tone.",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    // Input Level, Clipping & Stability History
    item {
      StudioCard {
        Text("Input Signal & Stability", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        val normLevel = ((snapshot.inputLevelDb + 60f) / 60f).coerceIn(0f, 1f)
        LinearProgressIndicator(
          progress = { normLevel },
          modifier = Modifier
            .fillMaxWidth()
            .height(10.dp),
          color = if (snapshot.isClipping) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = "Level: ${snapshot.inputLevelDb.toInt()} dB",
            style = MaterialTheme.typography.labelSmall,
          )
          Text(
            text = if (snapshot.isClipping) "SIGNAL CLIPPING — LOWER GAIN"
            else if (snapshot.isSignalStable) "Pitch Stabilized"
            else "Listening...",
            style = MaterialTheme.typography.labelSmall,
            color = if (snapshot.isClipping) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        if (tunerState.tuningHistoryCents.isNotEmpty()) {
          Spacer(modifier = Modifier.height(8.dp))
          Text("Recent Cents Stability Trail", style = MaterialTheme.typography.labelSmall)
          Spacer(modifier = Modifier.height(4.dp))
          TuningHistoryStrip(historyCents = tunerState.tuningHistoryCents)
        }
      }
    }

    // Calibration Reference Adjustment
    item {
      StudioCard {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text("A4 Calibration: ${a4ReferenceHz.toInt()} Hz", style = MaterialTheme.typography.titleMedium)
          OutlinedButton(onClick = { onSetA4Calibration(440f) }) {
            Text("Reset 440 Hz")
          }
        }
        Slider(
          value = a4ReferenceHz,
          onValueChange = onSetA4Calibration,
          valueRange = 415f..465f,
        )
      }
      Spacer(modifier = Modifier.height(16.dp))
    }
  }
}

@Composable
private fun TunerNeedleGauge(
  cents: Float,
  isReliable: Boolean,
  isInTune: Boolean,
) {
  val trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
  val greenColor = MaterialTheme.colorScheme.tertiary
  val needleColor = when {
    !isReliable -> MaterialTheme.colorScheme.onSurfaceVariant
    isInTune -> MaterialTheme.colorScheme.tertiary
    else -> MaterialTheme.colorScheme.secondary
  }

  Canvas(
    modifier = Modifier
      .fillMaxWidth()
      .height(145.dp)
  ) {
    val cx = size.width * 0.5f
    val cy = size.height * 0.88f
    val radius = minOf(size.width * 0.42f, size.height * 0.78f)

    // Background arc (-60 deg to +60 deg around vertical top -90 deg)
    drawArc(
      color = trackColor,
      startAngle = 210f,
      sweepAngle = 120f,
      useCenter = false,
      topLeft = Offset(cx - radius, cy - radius),
      size = Size(radius * 2, radius * 2),
      style = Stroke(width = 12f, cap = StrokeCap.Round),
    )

    // Center in-tune sweet spot arc (-5 to +5 cents)
    drawArc(
      color = greenColor.copy(alpha = 0.85f),
      startAngle = 264f,
      sweepAngle = 12f,
      useCenter = false,
      topLeft = Offset(cx - radius, cy - radius),
      size = Size(radius * 2, radius * 2),
      style = Stroke(width = 16f, cap = StrokeCap.Round),
    )

    // Tick marks every 10 cents
    for (c in -50..50 step 10) {
      val angleRad = ((-90.0 + (c / 50.0) * 60.0) * PI / 180.0)
      val rIn = radius - 18f
      val rOut = radius + 6f
      drawLine(
        color = if (c == 0) greenColor else trackColor,
        start = Offset(cx + (rIn * cos(angleRad)).toFloat(), cy + (rIn * sin(angleRad)).toFloat()),
        end = Offset(cx + (rOut * cos(angleRad)).toFloat(), cy + (rOut * sin(angleRad)).toFloat()),
        strokeWidth = if (c == 0) 4f else 2f,
      )
    }

    // Needle
    val clampedCents = cents.coerceIn(-50f, 50f)
    val needleRad = ((-90.0 + (clampedCents / 50.0) * 60.0) * PI / 180.0)
    val needleLen = radius - 10f
    drawLine(
      color = needleColor,
      start = Offset(cx, cy),
      end = Offset(
        cx + (needleLen * cos(needleRad)).toFloat(),
        cy + (needleLen * sin(needleRad)).toFloat(),
      ),
      strokeWidth = 6f,
      cap = StrokeCap.Round,
    )
    drawCircle(color = needleColor, radius = 9f, center = Offset(cx, cy))
  }
}

@Composable
private fun TuningHistoryStrip(historyCents: List<Float>) {
  val lineColor = MaterialTheme.colorScheme.tertiary
  val dotColor = MaterialTheme.colorScheme.primary
  Canvas(
    modifier = Modifier
      .fillMaxWidth()
      .height(36.dp)
  ) {
    val midY = size.height * 0.5f
    drawLine(lineColor.copy(alpha = 0.5f), Offset(0f, midY), Offset(size.width, midY), strokeWidth = 2f)
    val step = size.width / (historyCents.size.coerceAtLeast(2) - 1)
    historyCents.forEachIndexed { idx, c ->
      val x = idx * step
      val y = midY - (c.coerceIn(-50f, 50f) / 50f) * (size.height * 0.42f)
      drawCircle(color = if (abs(c) <= 5f) lineColor else dotColor, radius = 4f, center = Offset(x, y))
    }
  }
}
