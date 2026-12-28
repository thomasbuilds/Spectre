package dev.thomasbuilds.spectre.bluetooth.gatt

import java.math.BigDecimal
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.ZoneOffset
import java.util.UUID

private const val UNKNOWN = "Unknown"
private const val UINT16_UNKNOWN = 0xFFFF
private const val NO_PREFERENCE = 0xFFFF
private const val MINUTES_PER_QUARTER_HOUR = 15
private val TIME_ZONES_QUARTER_HOURS = -48..56
private val SPACED_HEX = HexFormat { bytes { byteSeparator = " " } }
private val STANDARD_CHARACTERISTICS = 0x2A00..0x2FFF

// Kept by hand, because gatt.txt only has the names.
private val TEXT_CHARACTERISTICS = buildSet {
  add(0x2A00) // Device Name
  addAll(0x2A24..0x2A29) // Device Information
  add(0x2A3D) // String, withdrawn but still used
  addAll(listOf(0x2A87, 0x2A8A, 0x2A90, 0x2AA2, 0x2B48)) // User Data
  add(0x2AB5) // Location Name
  addAll(listOf(0x2AB6, 0x2AB7, 0x2AB9)) // HTTP Proxy
  add(0x2ABE) // Object Name
  addAll((0x2AF5..0x2AF8) + 0x2BDE) // Fixed String
  add(0x2B2E) // Emergency Text
  addAll(listOf(0x2B7C, 0x2B83)) // Audio Input Description, Audio Output Description
  addAll(listOf(0x2B93, 0x2B95, 0x2B97)) // Media Control
  addAll(listOf(0x2BB3, 0x2BB4, 0x2BB6)) // Telephone Bearer
  add(0x2C1A) // Coordinated Set Name
  addAll(listOf(0x2C31, 0x2C34, 0x2C37)) // Voice Assistant
}

/** Null if only the bytes are certain. Text in quotes is a guess. */
internal fun decodeGattValue(uuid: UUID, bytes: ByteArray): String? {
  if (bytes.isEmpty()) return "(empty)"
  val value = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)

  return when (uuid.shortCode) {
    0x2A01 if bytes.size >= 2 -> appearance(value.uint16(0))
    0x2A04 if bytes.size >= 8 -> connectionParameters(value)
    0x2A07 -> "${bytes[0]} dBm"
    0x2A0E -> timeZone(bytes[0])
    0x2A0F if bytes.size >= 2 -> "${timeZone(bytes[0])}, ${daylightSaving(bytes[1])}"
    0x2A19 -> if (bytes[0] in 0..100) "${bytes[0]}%" else UNKNOWN
    0x2A38 -> BODY_SENSOR_LOCATIONS.getOrNull(bytes[0].toInt())
    0x2A6D if bytes.size >= 4 -> "${fixed(value.getInt(0).toLong() and 0xFFFFFFFFL, 1)} Pa"
    0x2A6E if bytes.size >= 2 -> value.getShort(0).let { if (it == Short.MIN_VALUE) UNKNOWN else "${fixed(it, 2)} °C" }
    0x2A6F if bytes.size >= 2 -> value.uint16(0).let { if (it == UINT16_UNKNOWN) UNKNOWN else "${fixed(it, 2)} %RH" }
    0x2A70 if bytes.size >= 2 -> "${fixed(value.uint16(0), 2)} m/s"
    0x2A71 if bytes.size >= 2 -> "${fixed(value.uint16(0), 2)}°"
    0x2A76 -> bytes[0].toUByte().toString()
    0x2A77 if bytes.size >= 2 -> "${fixed(value.uint16(0), 1)} W/m²"
    0x2A78 if bytes.size >= 2 -> "${value.uint16(0)} mm"
    0x2A7B -> "${bytes[0]} °C"
    0x2AA6 -> if (bytes[0].toInt() == 0) "Not supported" else "Supported"
    0x2AF9 if bytes.size >= 2 -> value.uint16(0).toString()
    in TEXT_CHARACTERISTICS -> bytes.textOrNull()
    in STANDARD_CHARACTERISTICS -> null
    else -> bytes.textOrNull()?.let { "\"$it\"" }
  }
}

internal fun ByteArray.toSpacedHex(): String = toHexString(SPACED_HEX)

private fun ByteBuffer.uint16(index: Int): Int = getShort(index).toInt() and 0xFFFF

private fun fixed(unscaled: Number, scale: Int): String = BigDecimal.valueOf(unscaled.toLong(), scale).toPlainString()

private fun ByteArray.textOrNull(): String? {
  val text = try {
    decodeToString(throwOnInvalidSequence = true)
  } catch (_: CharacterCodingException) {
    return null
  }

  return text.trim { it.isWhitespace() || it == '\u0000' }.takeIf { it.isNotEmpty() && it.none(Char::isISOControl) }
}

private fun appearance(code: Int): String? {
  val category = code shr 6
  val subcategory = code and 0x3F
  return APPEARANCE_SUBCATEGORIES[category]?.getOrNull(subcategory - 1) ?: APPEARANCE_CATEGORIES[category]
}

private fun connectionParameters(value: ByteBuffer): String {
  val shortest = value.uint16(0)
  val longest = value.uint16(2)
  val timeout = value.uint16(6)
  val range = if (shortest == NO_PREFERENCE && longest == NO_PREFERENCE) "any" else "${interval(shortest)}–${interval(longest)} ms"
  return "interval $range, latency ${value.uint16(4)}, timeout ${if (timeout == NO_PREFERENCE) "any" else "${timeout * 10} ms"}"
}

private fun interval(raw: Int): String = if (raw == NO_PREFERENCE) "any" else fixed(raw * 125, 2)

private fun timeZone(quarterHours: Byte): String = if (quarterHours in TIME_ZONES_QUARTER_HOURS) {
  "UTC${ZoneOffset.ofTotalSeconds(quarterHours * MINUTES_PER_QUARTER_HOUR * 60).id.removePrefix("Z")}"
} else {
  UNKNOWN
}

private fun daylightSaving(quarterHours: Byte): String = when (quarterHours.toInt()) {
  0 -> "standard time"
  2, 4, 8 -> "daylight saving +${quarterHours * MINUTES_PER_QUARTER_HOUR} min"
  else -> "daylight saving unknown"
}

private val BODY_SENSOR_LOCATIONS = listOf("Other", "Chest", "Wrist", "Finger", "Hand", "Ear lobe", "Foot")

private val APPEARANCE_CATEGORIES = mapOf(
  0x00 to "Unknown",
  0x01 to "Phone",
  0x02 to "Computer",
  0x03 to "Watch",
  0x04 to "Clock",
  0x05 to "Display",
  0x06 to "Remote control",
  0x07 to "Eyeglasses",
  0x08 to "Tag",
  0x09 to "Keyring",
  0x0A to "Media player",
  0x0B to "Barcode scanner",
  0x0C to "Thermometer",
  0x0D to "Heart-rate sensor",
  0x0E to "Blood pressure",
  0x0F to "Input device",
  0x10 to "Glucose meter",
  0x11 to "Running / walking sensor",
  0x12 to "Cycling",
  0x13 to "Control device",
  0x14 to "Network device",
  0x15 to "Sensor",
  0x16 to "Light fixtures",
  0x17 to "Fan",
  0x18 to "HVAC",
  0x19 to "Air conditioning",
  0x1A to "Humidifier",
  0x1B to "Heating",
  0x1C to "Access control",
  0x1D to "Motorized device",
  0x1E to "Power device",
  0x1F to "Light source",
  0x20 to "Window covering",
  0x21 to "Audio sink",
  0x22 to "Audio source",
  0x23 to "Motorized vehicle",
  0x24 to "Domestic appliance",
  0x25 to "Wearable audio device",
  0x26 to "Aircraft",
  0x27 to "AV equipment",
  0x28 to "Display equipment",
  0x29 to "Hearing aid",
  0x2A to "Gaming",
  0x2B to "Signage",
  0x31 to "Pulse oximeter",
  0x32 to "Weight scale",
  0x33 to "Personal mobility device",
  0x34 to "Continuous glucose monitor",
  0x35 to "Insulin pump",
  0x36 to "Medication delivery",
  0x37 to "Spirometer",
  0x51 to "Outdoor sports activity",
  0x52 to "Industrial measurement device",
  0x53 to "Industrial tools",
  0x54 to "Cookware device"
)

private val APPEARANCE_SUBCATEGORIES = mapOf(
  0x03 to listOf("Sports watch", "Smartwatch"),
  0x0F to listOf(
    "Keyboard",
    "Mouse",
    "Joystick",
    "Gamepad",
    "Digitizer tablet",
    "Card reader",
    "Digital pen",
    "Barcode scanner",
    "Touchpad",
    "Presentation remote"
  ),
  0x25 to listOf("Earbud", "Headset", "Headphones", "Neckband", "Left earbud", "Right earbud")
)
