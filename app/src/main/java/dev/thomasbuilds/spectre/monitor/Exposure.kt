package dev.thomasbuilds.spectre.monitor

import dev.thomasbuilds.spectre.bluetooth.BluetoothSignal
import dev.thomasbuilds.spectre.cellular.CellSignal
import dev.thomasbuilds.spectre.core.SourceState
import dev.thomasbuilds.spectre.core.SourceStatus
import dev.thomasbuilds.spectre.core.dbmToMw
import dev.thomasbuilds.spectre.core.mwToDbm
import dev.thomasbuilds.spectre.wifi.WifiSignal

internal const val EXPOSURE_FLOOR_DBM = -120.0

data class Exposure(
  val totalDbm: Double? = null,
  val cellularDbm: Double? = null,
  val wifiDbm: Double? = null,
  val bluetoothDbm: Double? = null
)

internal fun exposureOf(
  cellular: SourceState<CellSignal>,
  wifi: SourceState<WifiSignal>,
  bluetooth: SourceState<BluetoothSignal>
): Exposure {
  val cellularMw = cellularPowerMw(cellular.signals)
  val wifiMw = wifiPowerMw(wifi.signals)
  val bluetoothMw = bluetoothPowerMw(bluetooth.signals)
  val measured = listOf(cellular, wifi, bluetooth).all { it.status == SourceStatus.OK && it.ready }
  return Exposure(
    totalDbm = if (measured) (mwToDbm(cellularMw + wifiMw + bluetoothMw) ?: EXPOSURE_FLOOR_DBM).coerceAtLeast(EXPOSURE_FLOOR_DBM) else null,
    cellularDbm = mwToDbm(cellularMw),
    wifiDbm = mwToDbm(wifiMw),
    bluetoothDbm = mwToDbm(bluetoothMw)
  )
}

private fun cellularPowerMw(cells: List<CellSignal>): Double =
  cells
    .groupBy { it.channelKey ?: it.key }
    .values
    .sumOf { channel -> dbmToMw(channel.maxOf { it.exposureDbm }) }

private fun wifiPowerMw(accessPoints: List<WifiSignal>): Double =
  accessPoints
    .filterNot { it.isStale }
    .groupBy { it.frequencyMhz }
    .values
    .sumOf { channel -> dbmToMw(channel.maxOf { it.rssi }) }

private fun bluetoothPowerMw(devices: List<BluetoothSignal>): Double = devices.filterNot { it.isStale }.sumOf { dbmToMw(it.rssi) }
