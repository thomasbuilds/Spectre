package dev.thomasbuilds.spectre.overview

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.thomasbuilds.spectre.core.Source
import dev.thomasbuilds.spectre.core.SourceStatus
import dev.thomasbuilds.spectre.monitor.ExposureReading
import dev.thomasbuilds.spectre.monitor.ScanState
import dev.thomasbuilds.spectre.ui.kit.CARD_PADDING
import dev.thomasbuilds.spectre.ui.kit.LevelBar
import dev.thomasbuilds.spectre.ui.kit.SmallText
import dev.thomasbuilds.spectre.ui.kit.counted
import dev.thomasbuilds.spectre.ui.kit.formatLevel
import dev.thomasbuilds.spectre.ui.kit.icon
import dev.thomasbuilds.spectre.ui.kit.noun
import dev.thomasbuilds.spectre.ui.kit.unit
import kotlin.math.roundToInt

// Room for "100%", so that all bars are equally long.
private val WIDEST_PERCENTAGE = 34.sp

private val STATUSES_WITHOUT_ACTION = setOf(SourceStatus.NO_SIM, SourceStatus.UNSUPPORTED, SourceStatus.FAILED)

@Composable
internal fun SourceRow(source: Source, state: ScanState, shape: Shape, onClick: () -> Unit) {
  val colors = MaterialTheme.colorScheme
  val (status, isReady, signals) = state[source]
  val message = status.message

  Row(
    Modifier
      .fillMaxWidth()
      .heightIn(min = 64.dp)
      .clip(shape)
      .background(colors.surface)
      .clickable(enabled = status !in STATUSES_WITHOUT_ACTION, onClick = onClick)
      .padding(horizontal = CARD_PADDING, vertical = 6.dp),
    horizontalArrangement = Arrangement.spacedBy(14.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Icon(painterResource(source.icon), contentDescription = null, modifier = Modifier.size(24.dp))
    Column(Modifier.weight(1f)) {
      Text(source.title, style = MaterialTheme.typography.titleMedium)
      when {
        message != null -> {
          SmallText(message, color = if (status == SourceStatus.NO_PERMISSION) colors.error else colors.onSurfaceVariant)
        }

        !isReady -> {
          SkeletonBar(120.dp, 13.dp, Modifier.padding(vertical = 2.dp).semantics { text = AnnotatedString("Measuring") })
        }

        else -> {
          SmallText(signals.count { !it.isStale }.counted(source.noun) + if (source == Source.GNSS) ", not counted" else "")
          state.shareOf(source)?.let { Share(it) }
        }
      }
    }

    val level = if (source == Source.GNSS) state.gnss.signals.maxOfOrNull { it.level } else state.exposure.sources[source]?.dbm

    if (message == null && isReady && level != null) {
      Column(horizontalAlignment = Alignment.End) {
        Text(level.formatLevel(), style = MaterialTheme.typography.headlineSmall)
        SmallText(source.unit)
      }
    }
  }
}

@Composable
private fun Share(share: Float) {
  Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
    LevelBar(share, Modifier.weight(1f))
    Text(
      "${(share * 100).roundToInt()}%",
      Modifier.widthIn(min = with(LocalDensity.current) { WIDEST_PERCENTAGE.toDp() }),
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.End,
      style = MaterialTheme.typography.bodySmall
    )
  }
}

/** Without a total, there is nothing to have a share of. */
private fun ScanState.shareOf(source: Source): Float? =
  exposure.sources[source]?.share.takeIf { exposure.total is ExposureReading.Measured }

private val SourceStatus.message: String?
  get() = when (this) {
    SourceStatus.NO_PERMISSION -> "Tap to grant permission"
    SourceStatus.RADIO_OFF -> "Tap to turn on"
    SourceStatus.NO_SIM -> "No active SIM"
    SourceStatus.UNSUPPORTED -> "Not supported"
    SourceStatus.FAILED -> "Scan failed, retrying"
    SourceStatus.LOCATION_OFF -> "Location is off"
    SourceStatus.OK -> null
  }
