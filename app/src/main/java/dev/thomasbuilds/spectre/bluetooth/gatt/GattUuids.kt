package dev.thomasbuilds.spectre.bluetooth.gatt

import android.content.Context
import java.util.UUID

private const val ASSET = "gatt.txt"
private val BASE_UUID = UUID.fromString("00000000-0000-1000-8000-00805f9b34fb")

internal fun uuid16(code: Int): UUID =
  UUID(BASE_UUID.mostSignificantBits or (code.toLong() shl Int.SIZE_BITS), BASE_UUID.leastSignificantBits)

/** The code of a 16-bit UUID, null for any other. */
internal val UUID.shortCode: Int?
  get() = ((mostSignificantBits ushr Int.SIZE_BITS).toInt() and 0xFFFF).takeIf { this == uuid16(it) }

internal fun shortUuid(uuid: UUID): String = uuid.shortCode?.let { "0x${it.toShort().toHexString()}" } ?: uuid.toString()

/** Reads a table made by vendor-lists.py with a hex number, a tab and a name on each line. */
internal fun Context.namesByCode(asset: String): Map<Int, String> =
  assets.open(asset).bufferedReader().useLines { lines ->
    lines.associate { it.substringBefore('\t').toInt(16) to it.substringAfter('\t') }
  }

internal class GattUuidLookup(
  context: Context
) {
  private val standardNames by lazy { context.namesByCode(ASSET) }

  fun name(uuid: UUID): String? = VENDOR_NAMES[uuid] ?: standardNames[uuid.shortCode]
}

private val VENDOR_NAMES =
  mapOf(
    uuid16(0xFD6F) to "Exposure Notification",
    uuid16(0xFE2C) to "Google Fast Pair / Find My Device",
    uuid16(0xFEAA) to "Eddystone",
    uuid16(0xFEF5) to "Dialog Semiconductor",
    UUID.fromString("7905f431-b5ce-4e99-a40f-4b1e122d00d0") to "Apple Notification Center (ANCS)",
    UUID.fromString("9fbf120d-6301-42d9-8c58-25e699a21dbd") to "ANCS Notification Source",
    UUID.fromString("69d1d8f3-45e1-49a8-9821-9bbdfdaad9d9") to "ANCS Control Point",
    UUID.fromString("22eac6e9-24d6-4bb5-be44-b36ace7c7bfb") to "ANCS Data Source",
    UUID.fromString("89d3502b-0f36-433a-8ef4-c502ad55f8dc") to "Apple Media Service (AMS)",
    UUID.fromString("9b3c81d8-57b1-4a8a-b8df-0e56f7ca51c2") to "AMS Remote Command",
    UUID.fromString("2f7cabce-808d-411f-9a0c-bb92ba96c102") to "AMS Entity Update",
    UUID.fromString("c6b2f38c-23ab-46d8-a6ab-a3a870bbd5d7") to "AMS Entity Attribute",
    UUID.fromString("d0611e78-bbb4-4591-a5f8-487910ae4366") to "Apple Continuity",
    UUID.fromString("8667556c-9a37-4c91-84ed-54ee27d90049") to "Continuity Message",
    UUID.fromString("9fa480e0-4967-4542-9390-d343dc5d04ae") to "Apple Nearby",
    UUID.fromString("af0badb1-5b99-43cd-917a-a77bc549e3cc") to "Nearby Sync"
  )
