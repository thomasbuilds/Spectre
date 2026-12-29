package dev.thomasbuilds.spectre.monitor

import android.icu.text.ListFormatter
import dev.thomasbuilds.spectre.bluetooth.BluetoothSignal
import dev.thomasbuilds.spectre.cellular.CellNetworkType
import dev.thomasbuilds.spectre.cellular.CellSignal
import dev.thomasbuilds.spectre.core.Source
import dev.thomasbuilds.spectre.core.SourceState
import dev.thomasbuilds.spectre.core.SourceStatus
import dev.thomasbuilds.spectre.core.Trace
import dev.thomasbuilds.spectre.core.dbmToMw
import dev.thomasbuilds.spectre.core.mwToDbm
import dev.thomasbuilds.spectre.wifi.WifiSignal
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.time.Duration

sealed interface ExposureReading {
  data object WarmingUp : ExposureReading

  data class Blocked(val by: Map<SourceStatus, List<Source>>) : ExposureReading

  data object NoSignals : ExposureReading

  data class Measured(val dbm: Int) : ExposureReading
}

data class SourceExposure(val dbm: Int, val share: Float)

data class Exposure(
  val total: ExposureReading = ExposureReading.WarmingUp,
  val sources: Map<Source, SourceExposure> = emptyMap(),
  val trace: Trace = Trace()
)

internal fun exposureOf(
  cellular: SourceState<CellSignal>,
  wifi: SourceState<WifiSignal>,
  bluetooth: SourceState<BluetoothSignal>
): Exposure {
  val states = mapOf(Source.CELLULAR to cellular, Source.WIFI to wifi, Source.BLUETOOTH to bluetooth)
  val blocked = states.filterValues { it.status != SourceStatus.OK }
  val powers = mapOf(
    Source.CELLULAR to cellularPowerMw(cellular.signals),
    Source.WIFI to wifiPowerMw(wifi.signals),
    Source.BLUETOOTH to bluetoothPowerMw(bluetooth.signals)
  ).filterValues { it > 0.0 }

  val totalMw = powers.values.sum()

  return Exposure(
    total = when {
      blocked.isNotEmpty() -> ExposureReading.Blocked(blocked.entries.groupBy({ it.value.status }, { it.key }))
      states.values.any { !it.ready } -> ExposureReading.WarmingUp
      powers.isEmpty() -> ExposureReading.NoSignals
      else -> ExposureReading.Measured(mwToDbm(totalMw).roundToInt())
    },
    sources = powers.mapValues { (_, mw) -> SourceExposure(mwToDbm(mw).roundToInt(), (mw / totalMw).toFloat()) }
  )
}

/** Without a total, the curve starts over, because a line across the gap would look like a slow change. */
internal fun Exposure.continuing(previous: Exposure, now: Duration): Exposure =
  copy(trace = if (total is ExposureReading.Measured) previous.trace.plus(total.dbm, now) else Trace())

/** A channel's power already includes every cell on it, and its strongest cell measures it best. */
private fun cellularPowerMw(cells: List<CellSignal>): Double = cells
  .groupBy({ it.channel ?: it.key }, { it.reading.power })
  .values
  .sumOf { powers -> powers.filterNotNull().maxByOrNull { it.cellDbm }?.let { dbmToMw(it.channelDbm) } ?: 0.0 }

private val CellSignal.channel: Pair<CellNetworkType, Int>? get() = reading.arfcn?.let { reading.type to it }

/** Access points on one channel take turns. */
private fun wifiPowerMw(accessPoints: List<WifiSignal>): Double = accessPoints
  .filterNot { it.isStale }
  .groupBy { it.frequencyMhz }
  .values
  .sumOf { channel -> dbmToMw(channel.maxOf { it.rssi }) }

/** Advertisements are so brief that two devices rarely send at once. Bluetooth Classic only answers Spectre's own search, so it doesn't count. */
private fun bluetoothPowerMw(devices: List<BluetoothSignal>): Double = devices
  .mapNotNull { it.currentLevel }
  .maxOfOrNull { dbmToMw(it) } ?: 0.0

internal val ExposureReading.headline: String
  get() = when (this) {
    ExposureReading.WarmingUp -> "RF exposure: measuring…"
    is ExposureReading.Blocked -> "RF exposure: unavailable"
    ExposureReading.NoSignals -> "RF exposure: no signals"
    is ExposureReading.Measured -> "RF exposure: $dbm dBm"
  }

internal val ExposureReading.reason: String?
  get() = (this as? ExposureReading.Blocked)?.by?.mapNotNull { (status, sources) -> status.reason(sources) }?.joinToString(" · ")

private fun SourceStatus.reason(sources: List<Source>): String? {
  val names = ListFormatter.getInstance(Locale.US).format(sources.map { it.title })
  val are = if (sources.size == 1) "is" else "are"

  return when (this) {
    SourceStatus.LOCATION_OFF -> "Location is off"
    SourceStatus.NO_PERMISSION -> "No permission for $names"
    SourceStatus.UNSUPPORTED -> "$names $are not supported"
    SourceStatus.RADIO_OFF -> "$names $are off"
    SourceStatus.NO_SIM -> "No active SIM"
    SourceStatus.FAILED -> "$names $are not responding"
    SourceStatus.OK -> null
  }
}
