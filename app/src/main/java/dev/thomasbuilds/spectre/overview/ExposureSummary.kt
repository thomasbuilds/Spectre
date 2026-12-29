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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import dev.thomasbuilds.spectre.monitor.Exposure
import dev.thomasbuilds.spectre.monitor.ExposureReading
import dev.thomasbuilds.spectre.monitor.headline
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
    Column(Modifier.padding(horizontal = PAGE_MARGIN + CARD_PADDING)) {
      SmallText(if (reading is ExposureReading.Measured) "RF exposure, last minute" else "RF exposure", Modifier.clearAndSetSemantics {})
      when (reading) {
        ExposureReading.WarmingUp -> {
          SkeletonBar(
            144.dp,
            64.dp,
            Modifier.padding(vertical = 12.dp).clearAndSetSemantics { contentDescription = reading.headline },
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
          Total(reading)
        }
      }
    }

    if (reading is ExposureReading.Measured) {
      Curve(exposure.trace, "dBm", exposureColor(reading.dbm), Modifier.weight(1f).heightIn(min = 96.dp).fillMaxWidth())
    }
  }
}

@Composable
private fun Total(reading: ExposureReading.Measured) {
  val shownDbm by animateIntAsState(reading.dbm, tween(ANIMATION_MS), label = "dbm")
  val color by animateColorAsState(exposureColor(reading.dbm), tween(ANIMATION_MS), label = "color")

  BigNumber(
    shownDbm.formatLevel(),
    MaterialTheme.typography.displayLarge,
    Modifier.clearAndSetSemantics { contentDescription = reading.headline },
    color
  ) {
    Text("dBm", color = MaterialTheme.colorScheme.onSurfaceVariant)
  }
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
