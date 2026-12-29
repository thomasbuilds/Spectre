package dev.thomasbuilds.spectre.cellular

import dev.thomasbuilds.spectre.core.SourceState
import dev.thomasbuilds.spectre.ui.kit.HelpText
import dev.thomasbuilds.spectre.ui.kit.formatLevel
import dev.thomasbuilds.spectre.ui.kit.joinParts
import dev.thomasbuilds.spectre.ui.list.Fact
import dev.thomasbuilds.spectre.ui.list.FactGroup
import dev.thomasbuilds.spectre.ui.list.ListNote
import dev.thomasbuilds.spectre.ui.list.SignalDetail
import dev.thomasbuilds.spectre.ui.list.SignalList
import dev.thomasbuilds.spectre.ui.list.SignalRow
import dev.thomasbuilds.spectre.ui.list.factsOf
import dev.thomasbuilds.spectre.ui.list.groupsOf
import java.util.Locale
import kotlin.math.roundToInt

private const val GSM_MAX_TIMING_ADVANCE = 63

internal fun cellularList(state: SourceState<CellSignal>): SignalList {
  val (neighbors, inUse) = state.strongestFirst().sortedByDescending { it.isConnected }.partition { it.role == CellRole.NEIGHBOR }

  return SignalList(
    count = state.signals.size,
    groups = groupsOf("In use" to inUse.map { it.row() }, "Neighbors" to neighbors.map { it.row() }),
    note = ListNote("Modem: ${state.modemLabel ?: "unknown"}", HELP)
  )
}

// Most neighbors don't say whose they are.
private val CellSignal.title: String get() = operator ?: "${reading.type.generation} cell"

private fun CellSignal.row(): SignalRow = SignalRow(
  key = key,
  title = title,
  subtitle = listOfNotNull(
    "Connected".takeIf { isConnected },
    reading.type.generation.takeIf { operator != null },
    simSlot?.let { "SIM $it" },
    reading.downlinkMhz?.takeIf { role != CellRole.SERVING }?.let { "${it.roundToInt()} MHz" },
    reading.physicalId?.takeIf { role == CellRole.NEIGHBOR }?.let { "${reading.type.physicalIdName} $it" },
    reading.distance.takeIf { role == CellRole.SERVING },
    "Strength not reported".takeIf { level == null }
  ).joinParts(),
  level = level,
  isInUse = isConnected
)

private val CellReading.distance: String?
  get() {
    val kilometers = "%.1f km".format(Locale.ROOT, (distanceMeters ?: return null) / 1000)
    return if (type == CellNetworkType.GSM && timingAdvance == GSM_MAX_TIMING_ADVANCE) "At least $kilometers" else "About $kilometers"
  }

internal fun CellSignal.detail(): SignalDetail = SignalDetail(
  title = title,
  subtitle = listOfNotNull(reading.type.generation, role.label, "Connected".takeIf { isConnected }).joinParts(),
  level = level,
  note = reading.distance ?: "Strength not reported".takeIf { level == null },
  facts = listOf(identity(), reading.channel(), reading.measurements())
)

private fun CellSignal.identity(): FactGroup = with(reading) {
  factsOf(
    "Cell",
    "SIM" to simSlot,
    "MCC" to mcc,
    "MNC" to mnc,
    type.cellIdName to cellId,
    type.physicalIdName to physicalId,
    type.areaCodeName to areaCode
  )
}

private fun CellReading.channel(): FactGroup = factsOf(
  "Channel",
  type.channelName to arfcn,
  "Frequency" to downlinkMhz?.let(::formatMhz),
  "Bandwidth" to bandwidthKhz?.let { "${(it / 1000.0).toString().removeSuffix(".0")} MHz" },
  "Bands" to bands.joinToString { if (type == CellNetworkType.NR) "n$it" else "B$it" }.ifEmpty { null }
)

/** The raw values. The strength of the whole cell is calculated from them. */
private fun CellReading.measurements(): FactGroup = FactGroup(
  "Measurements",
  metrics.map { (metric, value) -> Fact(metric.label, listOfNotNull(value.formatLevel(), metric.unit).joinToString(" ")) } +
    listOfNotNull(timingAdvance?.let { Fact("TA", "$it") })
)

private fun formatMhz(mhz: Double): String = "%.1f MHz".format(Locale.ROOT, mhz)

private val HELP = HelpText(
  "Cellular monitoring",
  """
    5G NSA networks anchor your phone to a 4G cell and add a 5G carrier on top for speed. If your phone lists the 5G carrier as a separate cell, it gets its own row. If it never does, Spectre adds it from the connection's signal strength, without its identity or channel. Some phones often don't know the strength of that carrier. Its row says so then, and the RF exposure leaves it out.

    You'll normally see only your own carrier's cells. Your phone measures the frequencies your SIM's network points it to, plus any roaming partners, so cells from other carriers rarely appear and the RF exposure leaves them out.

    The signal strength shown is an estimate. For 4G, 5G, and 3G, a phone's main reading is a smaller reference measurement rather than a cell's total power. Spectre converts it into the cell's total power. The cellular figure in the overview counts everything received on each channel, so it can read higher than the strongest cell. Both describe cells while they transmit, so averaged over time quiet cells deliver less. Open a cell to see the raw measurement (RSRP, SS-RSRP, or RSCP). 2G reports total power, but Android caps it at −51 dBm, so −51 means that or stronger.
  """.trimIndent()
)
