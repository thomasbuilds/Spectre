package dev.thomasbuilds.spectre.bluetooth

import android.bluetooth.BluetoothDevice
import androidx.compose.runtime.Immutable
import dev.thomasbuilds.spectre.bluetooth.gatt.hexCode
import dev.thomasbuilds.spectre.core.Signal
import java.util.UUID
import kotlin.time.Duration

enum class BleAddressType(val label: String, val description: String) {
  PUBLIC("Public", "Public, stays the same"),
  RANDOM("Random", "Random, can change"),
  ANONYMOUS("Anonymous", "Anonymous")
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

enum class BluetoothKind(val label: String) {
  LOW_ENERGY("BLE"),
  CLASSIC("Classic")
}

data class Manufacturer(private val id: Int, val name: String?) {
  val idHex: String get() = "0x${hexCode(id)}"

  fun matches(token: String): Boolean = (name ?: idHex).contains(token, ignoreCase = true) || idHex.equals(token, ignoreCase = true)
}

data class IBeacon(val uuid: UUID, val major: Int, val minor: Int, val rssiAtOneMeterDbm: Int?)

/** What a BLE device says about itself. Bluetooth Classic devices don't advertise. */
@Immutable
data class Advertisement(
  val addressType: BleAddressType?,
  val seenConnectable: Boolean,
  val seenNonConnectable: Boolean,
  val txPowerDbm: Int?,
  val ibeacon: IBeacon?,
  val primaryPhy: BlePhy?,
  val secondaryPhy: BlePhy?,
  val serviceUuids: List<String>,
  val serviceDataCount: Int,
  val manufacturers: List<Manufacturer>,
  val appleTypes: Set<String>,
  val googleType: String?,
  val microsoftType: String?,
  val flags: Int?,
  val hex: String?
)

@Immutable
data class BluetoothSignal(
  val device: BluetoothDevice,
  val name: String?,
  val type: String?,
  val vendor: String?,
  val rssi: Int?,
  val distanceMeters: Double?,
  val kinds: Set<BluetoothKind>,
  val isAdvertising: Boolean,
  val isBonded: Boolean,
  val isConnected: Boolean,
  val advertisement: Advertisement?,
  val firstSeenAt: Duration,
  val lastSeenAt: Duration?,
  override val isStale: Boolean
) : Signal {
  val address: String get() = device.address
  override val key: String get() = address
  override val level: Int? get() = rssi
  override val currentLevel: Int? get() = if (isAdvertising) rssi else null

  // Who made the device, or at least its Bluetooth chip.
  val maker: String?
    get() = advertisement?.takeIf { it.sharedFormat == null }?.manufacturers?.firstNotNullOfOrNull { it.name } ?: vendor

  val displayName: String
    get() = name ?: type ?: (advertisement?.sharedFormat ?: maker)?.let { "$it device" } ?: "No name"

  fun isMadeBy(token: String): Boolean =
    vendor?.contains(token, ignoreCase = true) == true || advertisement?.manufacturers.orEmpty().any { it.matches(token) }
}
