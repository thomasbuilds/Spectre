package dev.thomasbuilds.spectre.bluetooth

import android.bluetooth.le.ScanRecord
import android.os.ParcelUuid
import androidx.core.util.forEach
import dev.thomasbuilds.spectre.bluetooth.gatt.hexCode
import dev.thomasbuilds.spectre.bluetooth.gatt.shortUuid
import dev.thomasbuilds.spectre.bluetooth.gatt.toSpacedHex
import dev.thomasbuilds.spectre.bluetooth.gatt.uuid16
import java.nio.ByteBuffer
import java.util.UUID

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

internal fun Byte.toPrefixedHex(): String = "0x${toHexString(HexFormat.UpperCase)}"

internal fun ibeacon(record: ScanRecord): IBeacon? {
  val data = record.getManufacturerSpecificData(APPLE_COMPANY_ID) ?: return null
  if (data.size < IBEACON_SIZE || data[0].toInt() != IBEACON_TYPE || data[1].toInt() != IBEACON_LENGTH) return null
  val content = ByteBuffer.wrap(data, 2, IBEACON_LENGTH)

  return IBeacon(
    uuid = UUID(content.getLong(), content.getLong()),
    major = content.getShort().toInt() and 0xFFFF,
    minor = content.getShort().toInt() and 0xFFFF,
    rssiAtOneMeterDbm = content.get().toInt().takeIf { it in PLAUSIBLE_RSSI_AT_ONE_METER_DBM }
  )
}

internal fun manufacturers(record: ScanRecord, companies: Map<String, String>): List<Manufacturer> =
  buildList { record.manufacturerSpecificData?.forEach { id, _ -> add(Manufacturer(id, companies[hexCode(id)])) } }

internal fun appleTypes(record: ScanRecord): List<String> {
  val data = record.getManufacturerSpecificData(APPLE_COMPANY_ID) ?: return emptyList()

  return buildList {
    var index = 0

    while (index + 1 < data.size) {
      val type = data[index]
      add(APPLE_TYPES[type.toInt() and 0xFF] ?: "Continuity ${type.toPrefixedHex()}")

      // The one type without a length byte: a 16-byte mask follows it.
      index += if (type.toInt() == BACKGROUND_SERVICES_TYPE) BACKGROUND_SERVICES_SIZE else 2 + (data[index + 1].toInt() and 0xFF)
    }
  }
}

internal fun microsoftType(record: ScanRecord): String? =
  record.getManufacturerSpecificData(MICROSOFT_COMPANY_ID)?.firstOrNull()?.let { scenario ->
    when (scenario.toInt() and 0xFF) {
      0x01 -> "Connected Devices Platform"
      0x03 -> "Swift Pair"
      else -> "Microsoft ${scenario.toPrefixedHex()}"
    }
  }

internal fun googleType(record: ScanRecord): String? {
  val eddystoneFrame = record.getServiceData(EDDYSTONE_UUID)?.firstOrNull()?.let { it.toInt() and 0xFF }

  return when {
    eddystoneFrame in FIND_HUB_FRAME_TYPES -> "Find Hub network"
    eddystoneFrame != null -> "Eddystone"
    record.getServiceData(FAST_PAIR_UUID) != null -> "Fast Pair"
    else -> null
  }
}

internal fun advertisementHex(record: ScanRecord, companies: Map<String, String>): String? = buildList {
  record.manufacturerSpecificData?.forEach { id, bytes ->
    if (bytes.isNotEmpty()) {
      val code = hexCode(id)
      add("Manufacturer 0x$code (${companies[code] ?: "Unknown"}): ${bytes.toSpacedHex()}")
    }
  }

  record.serviceData?.forEach { (uuid, bytes) ->
    if (bytes.isNotEmpty()) add("Service ${shortUuid(uuid.uuid)}: ${bytes.toSpacedHex()}")
  }
}.joinToString("\n").ifEmpty { null }

private val APPLE_TYPES = mapOf(
  0x01 to "Background services",
  0x02 to "iBeacon",
  0x03 to "AirPrint",
  0x05 to "AirDrop",
  0x06 to "HomeKit",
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
  0x12 to "Find My"
)
