package dev.thomasbuilds.spectre.bluetooth

import android.bluetooth.BluetoothDevice
import androidx.compose.runtime.Immutable
import dev.thomasbuilds.spectre.bluetooth.gatt.hexCode
import dev.thomasbuilds.spectre.core.Signal
import java.util.UUID
import kotlin.time.Duration

enum class BleAddressType(val label: String) {
  PUBLIC("Public"),
  RANDOM("Random"),
  ANONYMOUS("Anonymous")
}

@JvmInline
value class BlePhy(private val value: Int) {
  val label: String
    get() = when (value) {
      BluetoothDevice.PHY_LE_1M -> "LE 1M"
      BluetoothDevice.PHY_LE_2M -> "LE 2M"
      BluetoothDevice.PHY_LE_CODED -> "LE Coded"
      else -> "Unknown ($value)"
    }
}

data class Manufacturer(private val id: Int, val name: String?) {
  val idHex: String get() = "0x${hexCode(id)}"

  fun matches(token: String): Boolean = (name ?: idHex).contains(token, ignoreCase = true) || idHex.equals(token, ignoreCase = true)
}

data class IBeacon(val uuid: UUID, val major: Int, val minor: Int, val rssiAtOneMeterDbm: Int?)

@Immutable
data class BluetoothSignal(
  val device: BluetoothDevice,
  val name: String?,
  val rssi: Int,
  val distanceMeters: Double?,
  val vendor: String?,
  val addressType: BleAddressType?,
  val seenConnectable: Boolean,
  val seenNonConnectable: Boolean,
  val isBonded: Boolean,
  val txPowerDbm: Int?,
  val ibeacon: IBeacon?,
  val primaryPhy: BlePhy?,
  val secondaryPhy: BlePhy?,
  val serviceUuids: List<String>,
  val serviceDataCount: Int,
  val deviceType: String?,
  val manufacturers: List<Manufacturer>,
  val appleTypes: Set<String>,
  val googleType: String?,
  val microsoftType: String?,
  val advertiseFlags: Int?,
  val advertisementHex: String?,
  val firstSeenAt: Duration,
  override val isStale: Boolean
) : Signal {
  val address: String get() = device.address
  override val key: String get() = address
  val displayName: String get() = name ?: "Unknown"
}
