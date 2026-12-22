package dev.thomasbuilds.spectre.wifi

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import dev.thomasbuilds.spectre.R
import dev.thomasbuilds.spectre.ui.kit.HelpText
import dev.thomasbuilds.spectre.ui.list.Detail
import dev.thomasbuilds.spectre.ui.list.DetailTable
import dev.thomasbuilds.spectre.ui.list.ListRows
import dev.thomasbuilds.spectre.ui.list.SignalRowHeader
import dev.thomasbuilds.spectre.ui.list.Tag
import dev.thomasbuilds.spectre.ui.list.TagTone
import dev.thomasbuilds.spectre.ui.list.formatDistance
import dev.thomasbuilds.spectre.ui.list.formatEstimatedDistance
import dev.thomasbuilds.spectre.ui.list.formatEstimatedRange
import dev.thomasbuilds.spectre.ui.list.signalList

internal fun wifiRows(
  signals: List<WifiSignal>,
  filters: WifiFilters,
  showStale: Boolean
): ListRows<WifiSignal> {
  val visible = if (showStale) signals else signals.filterNot { it.isStale }
  return ListRows(filters.sorted(visible.filter(filters::accepts).sortedBy { it.bssid }), visible.size)
}

internal fun LazyListScope.wifiList(
  rows: ListRows<WifiSignal>,
  ready: Boolean,
  filters: WifiFilters,
  throttled: Boolean,
  expandedKey: String?,
  onToggle: (String) -> Unit,
  onOpenFilters: () -> Unit,
  onOpenRecon: () -> Unit,
  onShowHelp: (HelpText) -> Unit
) = signalList(
  title = "Wi-Fi Access Points",
  rows = rows,
  ready = ready,
  expandedKey = expandedKey,
  onToggle = onToggle,
  header = { WifiHeader(it) },
  details = {
    DetailTable(it.details())
    if (it.isConnected) {
      OutlinedButton(
        onClick = onOpenRecon,
        modifier = Modifier.padding(top = 4.dp, start = 4.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
      ) {
        Text("Scan local network")
      }
    }
  },
  isFiltered = filters.isActive,
  filteredEmptyText = "No APs match the current filter",
  actions = {
    if (throttled) Tag("THROTTLED", tone = TagTone.EMPHASIZED, onClick = { onShowHelp(THROTTLING_HELP) })
    IconButton(onClick = onOpenFilters, modifier = Modifier.size(32.dp)) {
      Icon(painterResource(R.drawable.ic_tune), contentDescription = "Wi-Fi view options", modifier = Modifier.size(20.dp))
    }
  }
)

@Composable
private fun WifiHeader(signal: WifiSignal) =
  SignalRowHeader(
    tag = signal.band.label,
    title = signal.ssid ?: "Hidden",
    subtitle = listOf("${signal.rssi} dBm", signal.distance)
  ) {
    if (signal.isConnected) Tag("Connected", tone = TagTone.POSITIVE)
  }

private val WifiSignal.distance: String
  get() = measuredDistanceMeters?.let(::formatDistance) ?: formatEstimatedDistance(estimatedDistanceMeters)

private fun WifiSignal.details(): List<Detail> =
  buildList {
    add(Detail("BSSID", bssid))
    if (vendor != null) add(Detail("Vendor", vendor))
    add(Detail("Signal", if (isRssiLive) "$rssi dBm (live)" else "$rssi dBm"))
    add(Detail("Distance", if (measuredDistanceMeters == null) formatEstimatedRange(estimatedDistanceMeters) else "$distance (measured)"))
    add(Detail("Frequency", "$frequencyMhz MHz"))
    if (channel != null) add(Detail("Channel", "$channel"))
    add(Detail("Width", "$widthMhz MHz"))
    if (centerFrequency0Mhz != null) add(Detail("Center 0", "$centerFrequency0Mhz MHz"))
    if (centerFrequency1Mhz != null) add(Detail("Center 1", "$centerFrequency1Mhz MHz"))
    add(Detail("Security", security.joinToString(" / ") { it.label }.ifEmpty { "—" }))
    add(Detail("Cipher", ciphers.joinToString(" / ").ifEmpty { "None" }))
    add(Detail("WPS", "$hasWps"))
    add(Detail("MFP (802.11w)", managementFrameProtection.label))
    add(Detail("FTM responder", "$isFtmResponder"))
    if (isPasspoint) add(Detail("Passpoint", "true"))
  }

private val THROTTLING_HELP =
  HelpText(
    "Wi-Fi scan throttling",
    """Android lets a foreground app scan Wi-Fi 4 times every 2 minutes, so Spectre scans every 31 seconds. To scan every 5 seconds, enable Developer options in your phone's settings and turn off "Wi-Fi scan throttling" under Networking."""
  )
