package dev.thomasbuilds.spectre.bluetooth

import androidx.compose.runtime.Immutable
import dev.thomasbuilds.spectre.ui.list.TextFilter
import java.io.Serializable

enum class BluetoothSort(val label: String) {
  SIGNAL("Signal strength"),
  ADDRESS("MAC address"),
  DETECTION("Detection order")
}

@Immutable
data class BluetoothFilters(
  val sort: BluetoothSort = BluetoothSort.SIGNAL,
  val kinds: Set<BluetoothKind> = emptySet(),
  val addressTypes: Set<BleAddressType> = emptySet(),
  val manufacturer: TextFilter = TextFilter()
) : Serializable {
  val isActive: Boolean get() = kinds.isNotEmpty() || addressTypes.isNotEmpty() || manufacturer.isActive

  fun accepts(signal: BluetoothSignal): Boolean = (kinds.isEmpty() || signal.kinds.any { it in kinds }) &&
    (addressTypes.isEmpty() || signal.advertisement?.addressType in addressTypes) &&
    manufacturer.accepts(signal::isMadeBy)

  /** The [signals] come with the strongest first. */
  fun sorted(signals: List<BluetoothSignal>): List<BluetoothSignal> = when (sort) {
    BluetoothSort.SIGNAL -> signals
    BluetoothSort.ADDRESS -> signals.sortedBy { it.address }
    BluetoothSort.DETECTION -> signals.sortedBy { it.firstSeenAt }
  }
}
