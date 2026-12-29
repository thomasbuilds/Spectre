package dev.thomasbuilds.spectre.wifi

// Only names that a maker documents or that are widely reported. A wrong "camera" in a hotel would frighten people for nothing.
private val DEVICE_NAMES = listOf(
  Regex("DIRECT-roku-.*") to "a TV or streaming stick",
  Regex("DIRECT-..-HP .*|HP-Print-..-.*") to "a printer",
  Regex("DIRECT-.{4}-(TS|TR|G|GX|MG|MX)\\d{3,4}series.*") to "a printer",
  Regex("DIRECT-.*_BR[0-9A-Za-z]{4}") to "a printer",
  Regex("MV\\d{8,9}|(HAP|EZVIZ)_(?=.*\\d)[0-9A-Z]{6,}") to "a camera",
  Regex("70mai_.*|VIOFO_.*|(vYou_)?DDPAI_.*") to "a dash cam",
  Regex("GP\\d{8}") to "an action camera",
  Regex("TELLO-.*") to "a drone",
  Regex("(?i)tasmota[-_].*|shelly[a-z0-9]*-[0-9a-f]{6,12}|ITEAD-[0-9a-f]{8,10}") to "a smart home device",
  Regex("Audi_MMI_.*|(?i:myChevrolet).*|My VW .*|MB (Hotspot|WLAN).*") to "a car",
  Regex("AndroidAP([-_]?[0-9A-Fa-f]{4})?|.*iPhone.*") to "a phone",
  Regex("DIRECT-.*") to "a device with Wi-Fi Direct"
)

/** What a network's name says about the device that opens it. */
internal fun deviceNamedBy(ssid: String): String? = DEVICE_NAMES.firstOrNull { (name, _) -> name.matches(ssid) }?.second
