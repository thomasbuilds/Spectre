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
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.thomasbuilds.spectre.R
import dev.thomasbuilds.spectre.core.Source
import dev.thomasbuilds.spectre.core.SourceState
import dev.thomasbuilds.spectre.core.SourceStatus
import dev.thomasbuilds.spectre.monitor.ScanState
import dev.thomasbuilds.spectre.ui.kit.SmallText
import dev.thomasbuilds.spectre.ui.list.counted
import kotlin.math.roundToInt

private val STATUSES_WITHOUT_ACTION = setOf(SourceStatus.NO_SIM, SourceStatus.UNSUPPORTED, SourceStatus.FAILED)

private data class SourceSummary(
  @DrawableRes val icon: Int,
  val status: SourceStatus,
  val ready: Boolean,
  val count: String,
  val reading: String
)

@Composable
internal fun SourceCards(
  state: ScanState,
  openSource: Source?,
  onClick: (Source) -> Unit,
  minCardHeight: Dp,
  modifier: Modifier = Modifier
) {
  val textMeasurer = rememberTextMeasurer()
  val titleStyle = MaterialTheme.typography.titleMedium

  Grid(
    config = {
      // At large font sizes, the longest title may not fit into half the width. Its icon and the padding take 54 dp, plus 1 for rounding.
      val titleWidth = Source.entries.maxOf { textMeasurer.measure(it.title, titleStyle).size.width }.toDp()
      val columns = if ((titleWidth + 55.dp) * 2 + 12.dp > constraints.maxWidth.toDp()) 1 else 2

      // With a plain 1.fr, the longest word would make its column wider.
      repeat(columns) { column(minmax(0.dp, 1.fr)) }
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
private fun SourceCard(source: Source, summary: SourceSummary, isOpen: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
  val colors = MaterialTheme.colorScheme

  Card(
    onClick = onClick,
    modifier = modifier.semantics { selected = isOpen },
    enabled = summary.status !in STATUSES_WITHOUT_ACTION,
    shape = RoundedCornerShape(14.dp),
    colors = CardDefaults.cardColors(
      containerColor = colors.surface,
      disabledContainerColor = colors.surface,
      disabledContentColor = colors.onSurfaceVariant
    ),
    border = BorderStroke(1.dp, if (isOpen) colors.primary else colors.outlineVariant)
  ) {
    Column(Modifier.padding(14.dp).fillMaxSize()) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(summary.icon), contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(6.dp))
        Text(source.title, style = MaterialTheme.typography.titleMedium)
      }

      Spacer(Modifier.weight(1f))
      val message = summary.status.message

      when {
        message != null -> {
          SmallText(
            message,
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
          Text(summary.count)
          SmallText(summary.reading)
        }
      }
    }
  }
}

private fun ScanState.summary(source: Source): SourceSummary = when (source) {
  Source.CELLULAR -> summaryOf(R.drawable.ic_signal_cellular_alt, cellular, "cell", exposure.cellularDbm, "dBm")
  Source.WIFI -> summaryOf(R.drawable.ic_wifi, wifi, "AP", exposure.wifiDbm, "dBm")
  Source.BLUETOOTH -> summaryOf(R.drawable.ic_bluetooth, bluetooth, "device", exposure.bluetoothDbm, "dBm")
  Source.GNSS -> summaryOf(R.drawable.ic_satellite_alt, gnss, "satellite", gnss.signals.maxOfOrNull { it.cn0DbHz }?.roundToInt(), "dB-Hz")
}

private fun summaryOf(@DrawableRes icon: Int, state: SourceState<*>, noun: String, level: Int?, unit: String): SourceSummary {
  val count = state.signals.count { !it.isStale }.counted(noun)
  return SourceSummary(icon, state.status, state.ready, count, reading = if (level == null) "—" else "$level $unit")
}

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
