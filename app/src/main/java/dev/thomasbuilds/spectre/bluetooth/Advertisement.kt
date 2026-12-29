package dev.thomasbuilds.spectre.bluetooth

import android.bluetooth.le.ScanRecord
import android.os.Build
import android.os.ParcelUuid
import androidx.core.util.forEach
import dev.thomasbuilds.spectre.bluetooth.gatt.decodeGattValue
import dev.thomasbuilds.spectre.bluetooth.gatt.hexCode
import dev.thomasbuilds.spectre.bluetooth.gatt.shortUuid
import dev.thomasbuilds.spectre.bluetooth.gatt.toSpacedHex
import dev.thomasbuilds.spectre.bluetooth.gatt.uuid16
import java.nio.ByteBuffer
import java.util.UUID

private const val IBEACON = "iBeacon"
private const val HOME_KIT = "HomeKit"
private const val FIND_MY = "Find My"
private const val FIND_HUB = "Find Hub network"
private const val SWIFT_PAIR = "Swift Pair"
private const val APPLE_COMPANY_ID = 0x004C
private const val MICROSOFT_COMPANY_ID = 0x0006
private const val IBEACON_TYPE = 0x02
private const val IBEACON_LENGTH = 0x15
private const val IBEACON_SIZE = 23
private const val BACKGROUND_SERVICES_TYPE = 0x01
private const val BACKGROUND_SERVICES_SIZE = 17
private val PLAUSIBLE_RSSI_AT_ONE_METER_DBM = -100..-20
private val FAST_PAIR_UUID = ParcelUuid(uuid16(0xFE2C))
private val EDDYSTONE_UUID = ParcelUuid(uuid16(0xFEAA))
private val FIND_HUB_FRAME_TYPES = 0x40..0x41
private val APPEARANCE_UUID = uuid16(0x2A01)

// Devices of any maker send in these formats, mostly with the company ID of Apple or Microsoft.
internal val Advertisement.sharedFormat: String?
  get() = when {
    ibeacon != null || IBEACON in appleTypes -> IBEACON
    HOME_KIT in appleTypes -> HOME_KIT
    FIND_MY in appleTypes -> FIND_MY
    googleType == FIND_HUB -> "Find Hub"
    microsoftType == SWIFT_PAIR -> SWIFT_PAIR
    else -> null
  }

internal fun Byte.toPrefixedHex(): String = "0x${toHexString(HexFormat.UpperCase)}"

internal fun ScanRecord.ibeacon(): IBeacon? {
  val data = getManufacturerSpecificData(APPLE_COMPANY_ID) ?: return null
  if (data.size < IBEACON_SIZE || data[0].toInt() != IBEACON_TYPE || data[1].toInt() != IBEACON_LENGTH) return null
  val content = ByteBuffer.wrap(data, 2, IBEACON_LENGTH)

  return IBeacon(
    uuid = UUID(content.getLong(), content.getLong()),
    major = content.getShort().toInt() and 0xFFFF,
    minor = content.getShort().toInt() and 0xFFFF,
    rssiAtOneMeterDbm = content.get().toInt().takeIf { it in PLAUSIBLE_RSSI_AT_ONE_METER_DBM }
  )
}

/** The GAP appearance. All zeros mean unknown. */
internal fun ScanRecord.deviceType(): String? {
  if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
  val appearance = advertisingDataMap[ScanRecord.DATA_TYPE_APPEARANCE] ?: return null
  return if (appearance.all { it.toInt() == 0 }) null else decodeGattValue(APPEARANCE_UUID, appearance)
}

internal fun ScanRecord.manufacturers(companies: Map<String, String>): List<Manufacturer> =
  buildList { manufacturerSpecificData?.forEach { id, _ -> add(Manufacturer(id, companies[hexCode(id)])) } }

internal fun ScanRecord.appleTypes(): Set<String> {
  val data = getManufacturerSpecificData(APPLE_COMPANY_ID) ?: return emptySet()

  return buildSet {
    var index = 0

    while (index + 1 < data.size) {
      val type = data[index]
      add(APPLE_TYPES[type.toInt() and 0xFF] ?: "Continuity ${type.toPrefixedHex()}")

      // The one type without a length byte.
      index += if (type.toInt() == BACKGROUND_SERVICES_TYPE) BACKGROUND_SERVICES_SIZE else 2 + (data[index + 1].toInt() and 0xFF)
    }
  }
}

internal fun ScanRecord.microsoftType(): String? = getManufacturerSpecificData(MICROSOFT_COMPANY_ID)?.firstOrNull()?.let { scenario ->
  when (scenario.toInt() and 0xFF) {
    0x01 -> "Connected Devices Platform"
    0x03 -> SWIFT_PAIR
    else -> "Microsoft ${scenario.toPrefixedHex()}"
  }
}

internal fun ScanRecord.googleType(): String? {
  val eddystoneFrame = getServiceData(EDDYSTONE_UUID)?.firstOrNull()?.let { it.toInt() and 0xFF }

  return when {
    eddystoneFrame in FIND_HUB_FRAME_TYPES -> FIND_HUB
    eddystoneFrame != null -> "Eddystone"
    getServiceData(FAST_PAIR_UUID) != null -> "Fast Pair"
    else -> null
  }
}

internal fun ScanRecord.advertisementHex(companies: Map<String, String>): String? = buildList {
  manufacturerSpecificData?.forEach { id, bytes ->
    if (bytes.isNotEmpty()) {
      val code = hexCode(id)
      add("Manufacturer 0x$code (${companies[code] ?: "Unknown"}): ${bytes.toSpacedHex()}")
    }
  }

  serviceData?.forEach { (uuid, bytes) ->
    if (bytes.isNotEmpty()) add("Service ${shortUuid(uuid.uuid)}: ${bytes.toSpacedHex()}")
  }
}.joinToString("\n").ifEmpty { null }

private val APPLE_TYPES = mapOf(
  0x01 to "Background services",
  0x02 to IBEACON,
  0x03 to "AirPrint",
  0x05 to "AirDrop",
  0x06 to HOME_KIT,
  0x07 to "Proximity pairing",
  0x08 to "Hey Siri",
  0x09 to "AirPlay target",
  0x0A to "AirPlay source",
  0x0B to "Magic Switch",
  0x0C to "Handoff",
  0x0D to "Instant Hotspot request",
  0x0E to "Instant Hotspot",
  0x0F to "Nearby action",
  0x10 to "Nearby info",
  0x12 to FIND_MY
)
