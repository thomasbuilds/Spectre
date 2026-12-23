package dev.thomasbuilds.spectre.dashboard

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Grid
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.thomasbuilds.spectre.R
import dev.thomasbuilds.spectre.core.Source
import dev.thomasbuilds.spectre.core.SourceStatus
import dev.thomasbuilds.spectre.monitor.ScanState
import kotlin.math.roundToInt

private const val NO_READING = "—"

// A click can't do anything about these.
private val DEAD_ENDS = setOf(SourceStatus.NO_SIM, SourceStatus.UNSUPPORTED, SourceStatus.FAILED)

private data class SourceSummary(
  val status: SourceStatus,
  val ready: Boolean,
  val count: Int,
  val reading: String
)

private class SourceLabel(
  @DrawableRes val icon: Int,
  val unit: String
)

private fun ScanState.summary(source: Source): SourceSummary {
  val (count, reading) =
    when (source) {
      Source.CELLULAR -> cellular.signals.size to dbmReading(exposure.cellularDbm)
      Source.WIFI -> wifi.signals.count { !it.isStale } to dbmReading(exposure.wifiDbm)
      Source.BLUETOOTH -> bluetooth.signals.count { !it.isStale } to dbmReading(exposure.bluetoothDbm)
      Source.GNSS -> gnss.signals.size to (gnss.signals.maxOfOrNull { it.cn0DbHz }?.let { "${it.roundToInt()} dB-Hz" } ?: NO_READING)
    }
  val state = this[source]
  return SourceSummary(state.status, state.ready, count, reading)
}

@Composable
internal fun SourceCards(
  state: ScanState,
  openSource: Source?,
  onClick: (Source) -> Unit,
  minCardHeight: Dp,
  modifier: Modifier = Modifier
) {
  Grid(
    config = {
      // With a plain 1.fr, the longest word would make its column wider.
      repeat(2) { column(minmax(0.dp, 1.fr)) }
      gap(12.dp)
    },
    modifier = modifier
  ) {
    Source.entries.forEach { source ->
      SourceCard(
        source = source,
        summary = state.summary(source),
        isOpen = openSource == source,
        onClick = { onClick(source) },
        modifier = Modifier.fillMaxSize().heightIn(min = minCardHeight)
      )
    }
  }
}

@Composable
private fun SourceCard(
  source: Source,
  summary: SourceSummary,
  isOpen: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  val label = source.label()
  val colors = MaterialTheme.colorScheme
  Card(
    onClick = onClick,
    modifier = modifier.semantics { selected = isOpen },
    enabled = summary.status !in DEAD_ENDS,
    shape = RoundedCornerShape(14.dp),
    colors =
      CardDefaults.cardColors(
        containerColor = colors.surface,
        disabledContainerColor = colors.surface,
        disabledContentColor = colors.onSurfaceVariant
      ),
    border = BorderStroke(1.dp, if (isOpen) colors.primary else colors.outlineVariant)
  ) {
    Column(Modifier.padding(14.dp).fillMaxSize()) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(label.icon), contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Text(source.title, style = MaterialTheme.typography.titleMedium)
      }
      Spacer(Modifier.weight(1f))
      val message = summary.status.message
      when {
        message != null -> {
          Text(
            message,
            style = MaterialTheme.typography.bodySmall,
            color = if (summary.status == SourceStatus.NO_PERMISSION) colors.error else colors.onSurfaceVariant
          )
        }

        !summary.ready -> {
          Column(Modifier.semantics { text = AnnotatedString("Measuring") }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SkeletonBar(90.dp, 18.dp)
            SkeletonBar(130.dp, 12.dp)
          }
        }

        else -> {
          Text("${summary.count} ${label.unit}${if (summary.count == 1) "" else "s"}")
          Text(summary.reading, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
      }
    }
  }
}

private fun dbmReading(dbm: Int?): String = dbm?.let { "$it dBm" } ?: NO_READING

private fun Source.label(): SourceLabel =
  when (this) {
    Source.CELLULAR -> SourceLabel(R.drawable.ic_signal_cellular_alt, "cell")
    Source.WIFI -> SourceLabel(R.drawable.ic_wifi, "AP")
    Source.BLUETOOTH -> SourceLabel(R.drawable.ic_bluetooth, "device")
    Source.GNSS -> SourceLabel(R.drawable.ic_satellite_alt, "satellite")
  }

private val SourceStatus.message: String?
  get() =
    when (this) {
      SourceStatus.NO_PERMISSION -> "Tap to grant permission"
      SourceStatus.RADIO_OFF -> "Tap to turn on"
      SourceStatus.NO_SIM -> "No active SIM"
      SourceStatus.UNSUPPORTED -> "Not supported"
      SourceStatus.FAILED -> "Scan failed, retrying"
      SourceStatus.LOCATION_OFF -> "Location is off"
      SourceStatus.OK -> null
    }
