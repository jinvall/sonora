package com.example.feature.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R

@Composable
fun StudioCard(
  modifier: Modifier = Modifier,
  borderColor: Color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f),
  containerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
  content: @Composable ColumnScope.() -> Unit,
) {
  Card(
    modifier = modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.medium,
    colors = CardDefaults.cardColors(containerColor = containerColor),
    border = BorderStroke(1.dp, borderColor),
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
  ) {
    Column(modifier = Modifier.padding(16.dp), content = content)
  }
}

@Composable
fun ConfidenceBadge(
  confidence: Float,
  label: String? = null,
  modifier: Modifier = Modifier,
) {
  val pct = (confidence.coerceIn(0f, 1f) * 100).toInt()
  val (bg, fg) = when {
    confidence >= 0.75f -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.tertiary
    confidence >= 0.45f -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.secondary
    else -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.error
  }
  Surface(
    modifier = modifier,
    shape = MaterialTheme.shapes.small,
    color = bg,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Icon(
        imageVector = if (confidence >= 0.45f) Icons.Filled.Verified else Icons.Filled.WarningAmber,
        contentDescription = null,
        tint = fg,
        modifier = Modifier.size(13.dp),
      )
      Text(
        text = if (label != null) "$label $pct%" else "$pct%",
        style = MaterialTheme.typography.labelSmall,
        color = fg,
      )
    }
  }
}

@Composable
fun HeroStudioBanner(
  title: String,
  subtitle: String,
  isLive: Boolean,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier = modifier
      .fillMaxWidth()
      .height(116.dp)
      .clip(MaterialTheme.shapes.medium)
  ) {
    Image(
      painter = painterResource(id = R.drawable.img_studio_hero),
      contentDescription = "SONORA Studio waveform artwork",
      contentScale = ContentScale.Crop,
      modifier = Modifier.fillMaxSize(),
    )
    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(
          Brush.horizontalGradient(
            colors = listOf(
              MaterialTheme.colorScheme.background.copy(alpha = 0.92f),
              MaterialTheme.colorScheme.background.copy(alpha = 0.55f),
            )
          )
        )
    )
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(16.dp),
      verticalArrangement = Arrangement.Center,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Box(
          modifier = Modifier
            .size(10.dp)
            .clip(CircleShape)
            .background(
              if (isLive) MaterialTheme.colorScheme.tertiary
              else MaterialTheme.colorScheme.secondary
            )
        )
        Text(
          text = title,
          style = MaterialTheme.typography.titleLarge,
          color = MaterialTheme.colorScheme.onBackground,
          fontWeight = FontWeight.Bold,
        )
      }
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
fun SpectrumWaveformCanvas(
  spectrum: List<Float>,
  waveform: List<Float>,
  isClipping: Boolean,
  modifier: Modifier = Modifier,
) {
  val barColor = MaterialTheme.colorScheme.primary
  val peakColor = MaterialTheme.colorScheme.secondary
  val waveColor = if (isClipping) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary
  val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)

  Canvas(
    modifier = modifier
      .fillMaxWidth()
      .height(132.dp)
      .clip(MaterialTheme.shapes.small)
      .background(MaterialTheme.colorScheme.background.copy(alpha = 0.7f))
  ) {
    val w = size.width
    val h = size.height
    drawLine(gridColor, Offset(0f, h * 0.5f), Offset(w, h * 0.5f), strokeWidth = 1f)
    drawLine(gridColor, Offset(0f, h * 0.25f), Offset(w, h * 0.25f), strokeWidth = 1f)
    drawLine(gridColor, Offset(0f, h * 0.75f), Offset(w, h * 0.75f), strokeWidth = 1f)

    if (spectrum.isNotEmpty()) {
      val barCount = spectrum.size
      val slotW = w / barCount
      val barW = (slotW * 0.65f).coerceAtLeast(2f)
      spectrum.forEachIndexed { idx, mag ->
        val clamped = mag.coerceIn(0f, 1f)
        val barH = clamped * h * 0.85f
        val x = idx * slotW + (slotW - barW) * 0.5f
        drawRoundRect(
          brush = Brush.verticalGradient(
            colors = listOf(if (clamped > 0.75f) peakColor else barColor, barColor.copy(alpha = 0.25f)),
            startY = h - barH,
            endY = h,
          ),
          topLeft = Offset(x, h - barH),
          size = Size(barW, barH),
          cornerRadius = CornerRadius(3f, 3f),
        )
      }
    }

    if (waveform.size >= 2) {
      val path = Path()
      val stepX = w / (waveform.size - 1)
      waveform.forEachIndexed { idx, sample ->
        val x = idx * stepX
        val y = h * 0.5f - (sample.coerceIn(-1f, 1f) * h * 0.36f)
        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
      }
      drawPath(path = path, color = waveColor.copy(alpha = 0.9f), style = Stroke(width = 2.5f))
    }
  }
}

@Composable
fun MicPermissionCard(
  onRequestPermission: () -> Unit,
  modifier: Modifier = Modifier,
) {
  StudioCard(
    modifier = modifier,
    borderColor = MaterialTheme.colorScheme.secondary,
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Icon(
        imageVector = Icons.Filled.Mic,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.secondary,
        modifier = Modifier.size(28.dp),
      )
      Spacer(modifier = Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "Microphone Access Needed",
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = stringResource(id = R.string.mic_permission_rationale),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    Spacer(modifier = Modifier.height(12.dp))
    Button(
      onClick = onRequestPermission,
      modifier = Modifier.testTag("grant_mic_permission_button"),
    ) {
      Text(stringResource(id = R.string.grant_mic_permission))
    }
  }
}
