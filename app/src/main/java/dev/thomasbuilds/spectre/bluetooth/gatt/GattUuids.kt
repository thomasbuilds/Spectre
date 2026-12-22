package dev.thomasbuilds.spectre.bluetooth.gatt

import android.content.Context
import java.util.UUID

private const val ASSET = "gatt.txt"
private const val BASE_UUID_SUFFIX = "-0000-1000-8000-00805f9b34fb"

internal fun uuid16(value: Int): UUID = UUID.fromString("0000${value.toShort().toHexString()}$BASE_UUID_SUFFIX")

internal fun shortUuidCode(uuid: String): String? =
  uuid.lowercase().takeIf { it.startsWith("0000") && it.endsWith(BASE_UUID_SUFFIX) }?.substring(4, 8)

internal fun shortUuid(uuid: String): String = shortUuidCode(uuid)?.let { "0x$it" } ?: uuid.lowercase()

/** Reads a table made by vendor-lists.py with a hex number, a tab and a name on each line. */
internal fun Context.namesByCode(asset: String): Map<Int, String> =
  assets.open(asset).bufferedReader().useLines { lines ->
    lines.associate { it.substringBefore('\t').toInt(16) to it.substringAfter('\t') }
  }

internal class GattUuidLookup(
  context: Context
) {
  private val standardNames by lazy { context.namesByCode(ASSET) }

  fun name(uuid: String): String? = VENDOR_NAMES[shortUuid(uuid)] ?: standardNames[shortUuidCode(uuid)?.toInt(16)]
}

private val VENDOR_NAMES =
  mapOf(
    "0xfd6f" to "Exposure Notification",
    "0xfe2c" to "Google Fast Pair / Find My Device",
    "0xfeaa" to "Eddystone",
    "0xfef5" to "Dialog Semiconductor",
    "7905f431-b5ce-4e99-a40f-4b1e122d00d0" to "Apple Notification Center (ANCS)",
    "9fbf120d-6301-42d9-8c58-25e699a21dbd" to "ANCS Notification Source",
    "69d1d8f3-45e1-49a8-9821-9bbdfdaad9d9" to "ANCS Control Point",
    "22eac6e9-24d6-4bb5-be44-b36ace7c7bfb" to "ANCS Data Source",
    "89d3502b-0f36-433a-8ef4-c502ad55f8dc" to "Apple Media Service (AMS)",
    "9b3c81d8-57b1-4a8a-b8df-0e56f7ca51c2" to "AMS Remote Command",
    "2f7cabce-808d-411f-9a0c-bb92ba96c102" to "AMS Entity Update",
    "c6b2f38c-23ab-46d8-a6ab-a3a870bbd5d7" to "AMS Entity Attribute",
    "d0611e78-bbb4-4591-a5f8-487910ae4366" to "Apple Continuity",
    "8667556c-9a37-4c91-84ed-54ee27d90049" to "Continuity Message",
    "9fa480e0-4967-4542-9390-d343dc5d04ae" to "Apple Nearby",
    "af0badb1-5b99-43cd-917a-a77bc549e3cc" to "Nearby Sync"
  )
