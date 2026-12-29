package dev.thomasbuilds.spectre.overview

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import dev.thomasbuilds.spectre.monitor.Exposure
import dev.thomasbuilds.spectre.monitor.ExposureReading
import dev.thomasbuilds.spectre.monitor.reason
import dev.thomasbuilds.spectre.ui.kit.BigNumber
import dev.thomasbuilds.spectre.ui.kit.CARD_PADDING
import dev.thomasbuilds.spectre.ui.kit.Curve
import dev.thomasbuilds.spectre.ui.kit.PAGE_MARGIN
import dev.thomasbuilds.spectre.ui.kit.SmallText
import dev.thomasbuilds.spectre.ui.kit.formatLevel
import dev.thomasbuilds.spectre.ui.theme.LocalStatusColors

private const val ANIMATION_MS = 800

@Composable
internal fun ExposureSummary(exposure: Exposure, modifier: Modifier = Modifier) {
  val reading = exposure.total

  Column(modifier) {
    Column(Modifier.semantics(mergeDescendants = true) {}.padding(horizontal = PAGE_MARGIN + CARD_PADDING)) {
      SmallText(if (reading is ExposureReading.Measured) "Radio frequency exposure, last minute" else "Radio frequency exposure")
      when (reading) {
        ExposureReading.WarmingUp -> {
          SkeletonBar(
            144.dp,
            64.dp,
            Modifier.padding(vertical = 12.dp).semantics { text = AnnotatedString("Measuring") },
            cornerRadius = 12.dp
          )
        }

        is ExposureReading.Blocked -> {
          Text("Unavailable", style = MaterialTheme.typography.headlineLarge)
          SmallText(reading.reason.orEmpty())
        }

        ExposureReading.NoSignals -> {
          Text("No signals", style = MaterialTheme.typography.headlineLarge)
        }

        is ExposureReading.Measured -> {
          Total(reading.dbm)
        }
      }
    }

    if (reading is ExposureReading.Measured) {
      Curve(exposure.trace, "dBm", exposureColor(reading.dbm), Modifier.weight(1f).heightIn(min = 96.dp).fillMaxWidth())
    }
  }
}

@Composable
private fun Total(dbm: Int) {
  val shownDbm by animateIntAsState(dbm, tween(ANIMATION_MS), label = "dbm")
  val color by animateColorAsState(exposureColor(dbm), tween(ANIMATION_MS), label = "color")
  BigNumber(shownDbm.formatLevel(), "dBm", MaterialTheme.typography.displayLarge, color = color)
}

@Composable
private fun exposureColor(dbm: Int): Color = with(LocalStatusColors.current) {
  when {
    dbm <= -90 -> green
    dbm <= -60 -> yellow
    dbm <= -30 -> orange
    else -> red
  }
}
