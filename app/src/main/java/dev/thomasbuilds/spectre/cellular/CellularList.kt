package dev.thomasbuilds.spectre.cellular

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import dev.thomasbuilds.spectre.ui.kit.HelpText
import dev.thomasbuilds.spectre.ui.list.Detail
import dev.thomasbuilds.spectre.ui.list.DetailTable
import dev.thomasbuilds.spectre.ui.list.ListRows
import dev.thomasbuilds.spectre.ui.list.SignalRowHeader
import dev.thomasbuilds.spectre.ui.list.Tag
import dev.thomasbuilds.spectre.ui.list.TagTone
import dev.thomasbuilds.spectre.ui.list.signalList
import java.util.Locale

private const val GSM_MAX_TIMING_ADVANCE = 63

internal fun cellularRows(signals: List<CellSignal>): ListRows<CellSignal> =
  ListRows(signals.sortedWith(compareByDescending<CellSignal> { it.reading.power.cellDbm }.thenBy { it.key }), signals.size)

internal fun LazyListScope.cellularList(
  rows: ListRows<CellSignal>,
  ready: Boolean,
  expandedKey: String?,
  onToggle: (String) -> Unit,
  modemLabel: String?,
  onShowHelp: (HelpText) -> Unit
) = signalList(
  title = "Cells",
  rows = rows,
  ready = ready,
  expandedKey = expandedKey,
  onToggle = onToggle,
  header = { CellHeader(it) },
  details = { DetailTable(it.details()) },
  onHelp = { onShowHelp(HELP) },
  helpTitle = HELP.title,
  subtitle = modemLabel?.let { "Modem: $it" }
)

@Composable
private fun CellHeader(cell: CellSignal) {
  SignalRowHeader(
    tag = cell.reading.type.generation,
    title = cell.operator ?: "Unknown carrier",
    subtitle = cell.subtitle()
  ) {
    if (cell.isConnected) Tag("Connected", tone = TagTone.POSITIVE)
  }
}

private fun CellSignal.subtitle(): List<String> {
  val strength = "${reading.power.cellDbm} dBm"
  val frequency = reading.downlinkMhz?.let(::formatMhz)
  return when (role) {
    CellRole.SERVING -> listOfNotNull(strength, reading.distance)

    CellRole.SECONDARY_SERVING -> listOfNotNull(strength, frequency)

    // Several neighbors can share a channel, and few come with a carrier name.
    CellRole.NEIGHBOR -> listOfNotNull(strength, frequency, reading.physicalId?.let { "${reading.type.physicalIdName} $it" })
  }
}

private val CellReading.distance: String?
  get() {
    val kilometers = "%.1f km".format(Locale.ROOT, (distanceMeters ?: return null) / 1000)
    return if (type == CellNetworkType.GSM && timingAdvance == GSM_MAX_TIMING_ADVANCE) "≥ $kilometers" else "~$kilometers"
  }

private fun CellSignal.details(): List<Detail> =
  listOfNotNull(Detail("Status", role.label), simSlot?.let { Detail("SIM", "$it") }) + reading.details()

private fun CellReading.details(): List<Detail> {
  val frequency = "Frequency" to downlinkMhz?.let(::formatMhz)
  val physical = type.physicalIdName to physicalId
  val identity =
    when (type) {
      CellNetworkType.NR -> listOf("NCI" to cellId, physical, "TAC" to areaCode, "NR-ARFCN" to arfcn, frequency)
      CellNetworkType.LTE -> listOf("CI" to cellId, physical, "TAC" to areaCode, "EARFCN" to arfcn, frequency)
      CellNetworkType.WCDMA -> listOf("CID" to cellId, physical, "LAC" to areaCode, "UARFCN" to arfcn, frequency)
      CellNetworkType.GSM -> listOf("CID" to cellId, "LAC" to areaCode, "ARFCN" to arfcn, frequency, physical)
    }
  val carrier =
    listOf(
      "Bandwidth" to bandwidthKhz?.let { "${(it / 1000.0).toString().removeSuffix(".0")} MHz" },
      "Bands" to bands.takeIf { it.isNotEmpty() }?.joinToString { if (type == CellNetworkType.NR) "n$it" else "B$it" }
    )
  val rows = listOf("MCC" to mcc, "MNC" to mnc) + identity + carrier
  return rows.mapNotNull { (label, value) -> value?.let { Detail(label, "$it") } } +
    metrics.map { (metric, value) -> metric.detail(value) } +
    listOfNotNull(timingAdvance?.let { Detail("TA", "$it") })
}

private val CellRole.label: String
  get() =
    when (this) {
      CellRole.SERVING -> "Serving"
      CellRole.SECONDARY_SERVING -> "Secondary serving"
      CellRole.NEIGHBOR -> "Neighbor"
    }

private fun CellMetric.detail(value: Int): Detail =
  when (this) {
    CellMetric.RSRP -> Detail("RSRP", "$value dBm")
    CellMetric.RSRQ -> Detail("RSRQ", "$value dB")
    CellMetric.SNR -> Detail("SNR", "$value dB")
    CellMetric.CQI -> Detail("CQI", "$value")
    CellMetric.SS_RSRP -> Detail("SS-RSRP", "$value dBm")
    CellMetric.SS_RSRQ -> Detail("SS-RSRQ", "$value dB")
    CellMetric.SS_SINR -> Detail("SS-SINR", "$value dB")
    CellMetric.CSI_RSRP -> Detail("CSI-RSRP", "$value dBm")
    CellMetric.RSCP -> Detail("RSCP", "$value dBm")
    CellMetric.RSSI -> Detail("RSSI", "$value dBm")
    CellMetric.EC_NO -> Detail("Ec/No", "$value dB")
    CellMetric.RX_QUAL -> Detail("RXQUAL", "$value")
  }

private fun formatMhz(mhz: Double): String = "%.1f MHz".format(Locale.ROOT, mhz)

private val HELP =
  HelpText(
    "Cellular monitoring",
    """5G NSA networks anchor your phone to a 4G cell and add a 5G carrier on top for speed. If your phone lists the 5G carrier as a separate cell, it gets its own row. Otherwise Spectre adds it from the connection's signal strength, without its identity or channel.

You'll normally see only your own carrier's cells. Your phone measures the frequencies your SIM's network points it to, plus any roaming partners, so cells from other carriers rarely appear and the cellular figure leaves them out.

The signal strength shown is an estimate. For 4G, 5G, and 3G, a phone's main reading is a smaller reference measurement rather than a cell's total power. Spectre converts it into the cell's total power. The cellular card counts everything received on each channel, so it can read higher than the strongest cell. Both describe cells while they transmit, so averaged over time quiet cells deliver less. Expand a cell to see the raw measurement (RSRP, SS-RSRP, or RSCP). 2G reports total power, but Android caps it at -51 dBm, so -51 means that or stronger."""
  )
