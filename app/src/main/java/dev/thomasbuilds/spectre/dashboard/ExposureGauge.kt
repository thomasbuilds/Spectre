package dev.thomasbuilds.spectre.dashboard

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.thomasbuilds.spectre.monitor.ExposureReading
import dev.thomasbuilds.spectre.monitor.headline
import dev.thomasbuilds.spectre.monitor.reason
import dev.thomasbuilds.spectre.ui.theme.LocalStatusColors
import dev.thomasbuilds.spectre.ui.theme.StatusColors
import kotlin.math.roundToInt

private const val SCALE_START_DBM = -120f
private const val SCALE_END_DBM = 0f
private const val ANIMATION_MS = 800
private const val START_ANGLE_DEGREES = 135f
private const val SWEEP_DEGREES = 270f

@Composable
internal fun ExposureGauge(reading: ExposureReading, modifier: Modifier = Modifier) {
  val dbm = (reading as? ExposureReading.Measured)?.dbm
  val animatedDbm = animateFloatAsState(dbm?.toFloat() ?: SCALE_START_DBM, tween(ANIMATION_MS), label = "dbm")
  val shownDbm by remember { derivedStateOf { animatedDbm.value.roundToInt() } }
  val statusColors = LocalStatusColors.current
  val band by remember(statusColors) { derivedStateOf { statusColors.band(animatedDbm.value) } }
  val colors = MaterialTheme.colorScheme
  val color by animateColorAsState(if (dbm != null) band else colors.onSurfaceVariant, tween(ANIMATION_MS), label = "color")

  Column(
    modifier.clearAndSetSemantics { contentDescription = listOfNotNull(reading.headline, reading.reason).joinToString(", ") },
    horizontalAlignment = Alignment.CenterHorizontally
  ) {
    Box(Modifier.size(240.dp), contentAlignment = Alignment.Center) {
      Arc(color, fraction = { if (dbm != null) scaleFraction(animatedDbm.value) else null })
      when (reading) {
        ExposureReading.WarmingUp -> {
          Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SkeletonBar(96.dp, 56.dp, cornerRadius = 8.dp)
            SkeletonBar(48.dp, 18.dp)
          }
        }

        is ExposureReading.Blocked -> {
          Text("Unavailable", style = MaterialTheme.typography.titleLarge, color = colors.onSurfaceVariant)
        }

        ExposureReading.NoSignals -> {
          Text("No signals", style = MaterialTheme.typography.titleLarge)
        }

        is ExposureReading.Measured -> {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$shownDbm", style = MaterialTheme.typography.displayLarge, color = color)

            // On a light background this color is too faint for small text.
            Text("dBm", style = MaterialTheme.typography.titleMedium, color = if (isSystemInDarkTheme()) color else Color.Unspecified)
          }
        }
      }

      if (reading != ExposureReading.WarmingUp) {
        val style = MaterialTheme.typography.bodyMedium

        // Shrinks at large font sizes, so that it doesn't run into the arc.
        Text(
          "RF exposure",
          Modifier.offset(y = 84.dp).widthIn(max = 120.dp),
          color = colors.onSurfaceVariant,
          autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = style.fontSize),
          softWrap = false,
          maxLines = 1,
          style = style
        )
      }
    }

    // Takes up its line even when empty, so that the cards below don't move.
    Text(
      reading.reason.orEmpty(),
      style = MaterialTheme.typography.bodySmall,
      color = colors.onSurfaceVariant,
      textAlign = TextAlign.Center
    )
  }
}

@Composable
private fun Arc(color: Color, fraction: () -> Float?) {
  val track = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)

  Canvas(Modifier.fillMaxSize()) {
    val stroke = Stroke(18.dp.toPx(), cap = StrokeCap.Round)
    val inset = stroke.width / 2

    fun arc(color: Color, sweep: Float) = drawArc(
      color,
      START_ANGLE_DEGREES,
      sweep,
      useCenter = false,
      topLeft = Offset(inset, inset),
      size = Size(size.width - stroke.width, size.height - stroke.width),
      style = stroke
    )

    arc(track, SWEEP_DEGREES)
    fraction()?.let { arc(color, SWEEP_DEGREES * it) }
  }
}

private fun scaleFraction(dbm: Float): Float = ((dbm - SCALE_START_DBM) / (SCALE_END_DBM - SCALE_START_DBM)).coerceIn(0f, 1f)

private fun StatusColors.band(dbm: Float): Color = when {
  dbm <= -90f -> green
  dbm <= -60f -> yellow
  dbm <= -30f -> orange
  else -> red
}
