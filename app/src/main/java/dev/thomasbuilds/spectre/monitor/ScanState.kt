package dev.thomasbuilds.spectre.monitor

import dev.thomasbuilds.spectre.bluetooth.BluetoothSignal
import dev.thomasbuilds.spectre.cellular.CellSignal
import dev.thomasbuilds.spectre.core.Source
import dev.thomasbuilds.spectre.core.SourceState
import dev.thomasbuilds.spectre.core.SourceStatus
import dev.thomasbuilds.spectre.gnss.GnssSignal
import dev.thomasbuilds.spectre.wifi.WifiSignal

data class ScanState(
  val cellular: SourceState<CellSignal> = SourceState(),
  val wifi: SourceState<WifiSignal> = SourceState(),
  val bluetooth: SourceState<BluetoothSignal> = SourceState(),
  val gnss: SourceState<GnssSignal> = SourceState(),
  val exposure: Exposure = Exposure()
) {
  val isLocationOff: Boolean get() = Source.entries.any { this[it].status == SourceStatus.LOCATION_OFF }

  operator fun get(source: Source): SourceState<*> =
    when (source) {
      Source.CELLULAR -> cellular
      Source.WIFI -> wifi
      Source.BLUETOOTH -> bluetooth
      Source.GNSS -> gnss
    }
}
