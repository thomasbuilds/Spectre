package dev.thomasbuilds.spectre.bluetooth

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.le.ScanResult
import android.content.Context
import android.os.Build
import dev.thomasbuilds.spectre.bluetooth.gatt.shortUuid
import dev.thomasbuilds.spectre.core.OuiLookup
import dev.thomasbuilds.spectre.core.elapsedRealtime
import dev.thomasbuilds.spectre.core.hasPermission
import dev.thomasbuilds.spectre.core.nameTable
import kotlin.math.roundToInt
import kotlin.time.Duration

private const val MAX_TRACKED_DEVICES = 10_000
private const val MIN_SAMPLES_FOR_DISTANCE = 3

internal val PLAUSIBLE_RSSI_DBM = -127..-1

/** From when on a device counts as still there. Searches for Bluetooth Classic are rare, so their answers count for longer. */
internal class FreshSince(val heard: Duration, val answered: Duration)

/** What the scan and the searches found out about each device. Not thread-safe. */
internal class BluetoothHistory(private val context: Context, private val oui: OuiLookup) {
  // When the latest search that ran to its end began. Who didn't answer it is gone.
  var lastSearchAt: Duration = -Duration.INFINITE

  private val devices = LinkedHashMap<String, Device>()
  private val companies by lazy { context.nameTable("cid.txt") }
  private val canReadNames: Boolean get() = context.hasPermission(Manifest.permission.BLUETOOTH_CONNECT)

  private class Heard(
    val result: ScanResult,
    val name: String?,
    val type: String?,
    val averagePower: AveragePower,
    val ibeacon: IBeacon?,
    val manufacturers: List<Manufacturer>,
    val samples: Int,
    val at: Duration,
    val seenConnectable: Boolean,
    val seenNonConnectable: Boolean
  )

  private class Answered(val name: String?, val type: String?, val rssi: Int?, val at: Duration)

  private data class Presence(val isBonded: Boolean, val connections: Set<BluetoothKind>, val isHeard: Boolean, val isAnswering: Boolean) {
    val isConnected: Boolean get() = connections.isNotEmpty()
  }

  private class Device(val device: BluetoothDevice, val firstSeenAt: Duration, val heard: Heard?, val answered: Answered?) {
    var built: Pair<Presence, BluetoothSignal>? = null
  }

  fun record(result: ScanResult, freshSince: FreshSince): Boolean {
    if (result.rssi !in PLAUSIBLE_RSSI_DBM) return false
    val now = elapsedRealtime()
    val previous = devices[result.device.address]
    put(Device(result.device, previous?.firstSeenAt ?: now, result.toHeard(previous?.heard, now), previous?.answered))
    return previous?.heard == null || previous.heard.at < freshSince.heard
  }

  fun record(answer: ClassicAnswer) {
    val now = elapsedRealtime()
    val previous = devices[answer.device.address]
    val last = previous?.answered

    // It can also be the name of a BLE device.
    if (last == null && answer.isOnlyName) return
    val answered = Answered(answer.name ?: last?.name, answer.type ?: last?.type, answer.rssi ?: last?.rssi, now)
    put(Device(answer.device, previous?.firstSeenAt ?: now, previous?.heard, answered))
  }

  private fun put(device: Device) {
    devices.remove(device.device.address)
    devices[device.device.address] = device
    while (devices.size > MAX_TRACKED_DEVICES) devices.remove(devices.keys.first())
  }

  /** A connected device can be silent from the start. */
  fun signals(bonded: Set<String>, connections: List<Connection>, freshSince: FreshSince): List<BluetoothSignal> {
    val connectedOver = connections.groupBy({ it.device.address }, { it.kind })
    devices.values.removeAll { it.heard == null && it.answered == null && it.device.address !in connectedOver }
    connections.map { it.device }.filterNot { it.address in devices }.forEach {
      put(Device(it, elapsedRealtime(), heard = null, answered = null))
    }

    return devices.map { (address, device) ->
      val presence = Presence(
        isBonded = address in bonded,
        connections = connectedOver[address].orEmpty().toSet(),
        isHeard = device.heard != null && device.heard.at >= freshSince.heard,
        isAnswering = device.answered != null && device.answered.at >= freshSince.answered
      )

      device.built?.takeIf { it.first == presence }?.second ?: device.toSignal(presence).also { device.built = presence to it }
    }
  }

  @SuppressLint("MissingPermission")
  private fun Device.toSignal(presence: Presence): BluetoothSignal {
    val addressType = heard?.result?.device?.bleAddressType()
    val isAddressPublic = addressType == null || addressType == BleAddressType.PUBLIC

    // Once a device is connected, an old strength says nothing about it.
    val lastHeard = heard?.takeIf { presence.isHeard || (!presence.isAnswering && !presence.isConnected) }
    val lastAnswer = answered?.takeUnless { presence.isConnected }

    return BluetoothSignal(
      device = device,
      name = device.savedName(presence.isBonded) ?: heard?.name ?: answered?.name ?: if (heard == null) device.cachedName() else null,
      type = heard?.type ?: answered?.type ?: if (presence.isBonded && canReadNames) device.bluetoothClass?.label else null,
      vendor = if (isAddressPublic) oui.vendor(device.address) else null,
      rssi = lastHeard?.averagePower?.dbm?.roundToInt() ?: lastAnswer?.rssi,
      distanceMeters = lastHeard?.takeIf { it.samples >= MIN_SAMPLES_FOR_DISTANCE }?.let {
        estimatedDistanceMeters(it.averagePower.dbm, it.ibeacon?.rssiAtOneMeterDbm)
      },
      kinds = presence.connections + setOfNotNull(
        BluetoothKind.LOW_ENERGY.takeIf { heard != null },
        BluetoothKind.CLASSIC.takeIf { answered != null }
      ),
      isAdvertising = presence.isHeard,
      isBonded = presence.isBonded,
      isConnected = presence.isConnected,
      advertisement = heard?.toAdvertisement(addressType),
      firstSeenAt = firstSeenAt,
      lastSeenAt = listOfNotNull(heard?.at, answered?.at).maxOrNull(),
      isStale = !presence.isConnected && !presence.isHeard && !presence.isAnswering
    )
  }

  private fun Heard.toAdvertisement(addressType: BleAddressType?): Advertisement {
    val record = result.scanRecord

    return Advertisement(
      addressType = addressType,
      seenConnectable = seenConnectable,
      seenNonConnectable = seenNonConnectable,
      txPowerDbm = record?.txPowerLevel?.takeIf { it != Int.MIN_VALUE },
      ibeacon = ibeacon,
      primaryPhy = result.primaryPhy.toBlePhy(),
      secondaryPhy = result.secondaryPhy.toBlePhy(),
      serviceUuids = record?.serviceUuids.orEmpty().map { shortUuid(it.uuid) },
      serviceDataCount = record?.serviceData?.size ?: 0,
      manufacturers = manufacturers,
      appleTypes = record?.appleTypes().orEmpty(),
      googleType = record?.googleType(),
      microsoftType = record?.microsoftType(),
      flags = record?.advertiseFlags?.takeIf { it >= 0 },
      hex = record?.advertisementHex(companies)
    )
  }

  private fun ScanResult.toHeard(previous: Heard?, now: Duration): Heard = Heard(
    result = this,
    name = scanRecord?.deviceName?.cleanName() ?: if (previous != null) previous.name else device.cachedName(),
    type = scanRecord?.deviceType() ?: previous?.type,
    averagePower = previous?.let { it.averagePower.plus(rssi, now - it.at) } ?: AveragePower(rssi),
    ibeacon = scanRecord?.ibeacon() ?: previous?.ibeacon,
    manufacturers = scanRecord?.manufacturers(companies).orEmpty().ifEmpty { previous?.manufacturers.orEmpty() },
    samples = (previous?.samples ?: 0) + 1,
    at = now,
    seenConnectable = previous?.seenConnectable == true || isConnectable,
    seenNonConnectable = previous?.seenNonConnectable == true || !isConnectable
  )

  /** The name the user gave a paired device, or its own. */
  @SuppressLint("MissingPermission")
  private fun BluetoothDevice.savedName(isBonded: Boolean): String? = if (isBonded && canReadNames) alias?.cleanName() else null

  @SuppressLint("MissingPermission")
  private fun BluetoothDevice.cachedName(): String? = if (canReadNames) name?.cleanName() else null
}

internal fun String.cleanName(): String? = filterNot(Char::isISOControl).takeIf { it.isNotBlank() }

private fun BluetoothDevice.bleAddressType(): BleAddressType? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
  when (addressType) {
    BluetoothDevice.ADDRESS_TYPE_PUBLIC -> BleAddressType.PUBLIC
    BluetoothDevice.ADDRESS_TYPE_RANDOM -> BleAddressType.RANDOM
    BluetoothDevice.ADDRESS_TYPE_ANONYMOUS -> BleAddressType.ANONYMOUS
    else -> null
  }
} else {
  null
}

private fun Int.toBlePhy(): BlePhy? = takeIf { it != ScanResult.PHY_UNUSED }?.let(::BlePhy)
