package dev.thomasbuilds.spectre.help

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.thomasbuilds.spectre.ui.kit.CARD_PADDING
import dev.thomasbuilds.spectre.ui.kit.GroupTitle
import dev.thomasbuilds.spectre.ui.kit.ROW_SPACING
import dev.thomasbuilds.spectre.ui.kit.SmallText
import dev.thomasbuilds.spectre.ui.kit.rowShape

private data class GlossaryTerm(val term: String, val definition: String)

internal fun LazyListScope.glossary() {
  GLOSSARY.forEach { (title, terms) ->
    item(key = title, contentType = "title") { GroupTitle(title) }
    itemsIndexed(terms, key = { _, (term) -> "$title $term" }, contentType = { _, _ -> "term" }) { index, (term, definition) ->
      // Focusable, so that a keyboard can scroll the list.
      Column(
        Modifier
          .padding(bottom = ROW_SPACING)
          .fillMaxWidth()
          .background(MaterialTheme.colorScheme.surface, rowShape(index, terms.size))
          .focusable()
          .semantics(mergeDescendants = true) {}
          .padding(horizontal = CARD_PADDING, vertical = 12.dp)
      ) {
        Text(term, style = MaterialTheme.typography.titleSmall)
        SmallText(definition, Modifier.padding(top = 3.dp))
      }
    }
  }
}

private val GLOSSARY = mapOf(
  "Radio frequency exposure" to listOf(
    GlossaryTerm(
      "dBm",
      "Decibel-milliwatts: the unit for signal strength. Closer to zero is stronger, and every 10 dB is a factor of ten."
    ),
    GlossaryTerm(
      "Radio frequency (RF) exposure",
      "The strength of the cellular, Wi-Fi, and Bluetooth signals your phone can identify, added into one figure. The strongest few dominate it. It isn't a health reading, and it leaves out your own phone, usually the strongest source."
    ),
    GlossaryTerm(
      "Colors",
      "The figure is green up to −90 dBm, yellow up to −60 dBm, orange up to −30 dBm, and red above. The colors say nothing about health."
    ),
    GlossaryTerm(
      "Percentage",
      "How much of the total power a source adds. Often one source has nearly all of it. The dBm value next to it is the source's own total."
    )
  ),
  "Cellular" to listOf(
    GlossaryTerm(
      "Serving / Secondary serving / Neighbor",
      "The serving cell is the one your phone uses. Secondary serving cells can add speed to it and come and go with your data traffic. Both are in use. Neighbors are other cells in range. Many phones list the cells that add speed as neighbors, too."
    ),
    GlossaryTerm(
      "Connected",
      "This cell carries your data. While you're on Wi-Fi, no cell does. Some modems also mark cells that aren't in use."
    ),
    GlossaryTerm("5G cell / 4G cell", "The modem doesn't say whose cell this is, as with most neighbors. It's usually your own carrier's."),
    GlossaryTerm(
      "Modem",
      "The type of network Android reports. 5G+ is a faster 5G, LTE-CA is 4G on several frequencies at once, and LTE-A Pro is a later 4G. It can say 5G NSA even while no 5G is in use."
    ),
    GlossaryTerm(
      "5G NSA",
      "5G Non-Standalone: your phone uses a 4G cell, the anchor, and adds a 5G carrier for speed. Many phones know only part of that carrier, so its row can lack the identity or say Strength not reported."
    ),
    GlossaryTerm("5G SA", "5G Standalone: your phone uses a 5G cell without any 4G."),
    GlossaryTerm("MCC / MNC", "Mobile Country Code and Mobile Network Code: two numbers that together identify the carrier."),
    GlossaryTerm(
      "CI / CID / NCI",
      "Cell Identity: the cell's number in the network. It's called CI on 4G, CID on 3G and 2G, and NCI on 5G. On 2G, it's only unique within its LAC."
    ),
    GlossaryTerm(
      "PCI / PSC",
      "Physical Cell ID (4G and 5G) or Primary Scrambling Code (3G): a short number that tells apart cells on the same frequency. Distant cells reuse it."
    ),
    GlossaryTerm(
      "TAC / LAC",
      "Tracking Area Code (4G and 5G) or Location Area Code (3G and 2G): the area the cell belongs to. The network uses it to find your phone for a call."
    ),
    GlossaryTerm(
      "EARFCN / NR-ARFCN / UARFCN / ARFCN",
      "The channel number on 4G, 5G, 3G, and 2G. It stands for the frequency at the channel's center, or on most 5G phones for that of the synchronization signal."
    ),
    GlossaryTerm("Bands", "The frequency band, such as B3 on 4G or n78 on 5G."),
    GlossaryTerm(
      "Bandwidth",
      "How wide a 4G cell's channel is. Wider is faster. 5G cells don't report theirs, so Spectre assumes 90 or 15 MHz, depending on the band."
    ),
    GlossaryTerm(
      "RSRP / SS-RSRP",
      "Reference Signal Received Power: the main signal strength on 4G and 5G. About −80 dBm is strong and −120 dBm is weak. The big number shows the power of the whole cell instead, which is much higher."
    ),
    GlossaryTerm("CSI-RSRP", "An RSRP on 5G that is measured on another reference signal, the CSI-RS."),
    GlossaryTerm(
      "RSRQ / SS-RSRQ",
      "Reference Signal Received Quality: how clean the 4G or 5G signal is. About −10 dB is good and −18 dB is poor. Spectre uses it to calculate the power of the cell."
    ),
    GlossaryTerm(
      "SNR / SS-SINR",
      "Signal-to-noise ratio: how far a 4G or 5G signal stands above noise and interference. About 15 dB is good and 0 dB is poor."
    ),
    GlossaryTerm("CQI", "Channel Quality Indicator: how your phone rates the 4G link, from 0 (worst) to 15 (best)."),
    GlossaryTerm(
      "RSCP / RSSI",
      "Received Signal Code Power: the main signal strength on 3G. About −80 dBm is strong and −110 dBm is weak. Some phones report RSSI instead, the power of the whole channel."
    ),
    GlossaryTerm(
      "Ec/No",
      "Energy per chip over noise: how clean the 3G signal is. About −6 dB is good and −16 dB is poor. Spectre uses it to calculate the power of the cell."
    ),
    GlossaryTerm("RXQUAL", "The quality of a 2G signal, from 0 (best) to 7 (worst)."),
    GlossaryTerm("BSIC", "Base Station Identity Code: tells apart 2G cells on the same frequency."),
    GlossaryTerm(
      "TA",
      "Timing Advance: how long the signal takes to the tower and back, which gives a rough distance. One step is 78 m on 4G, 150 m with a Qualcomm modem, and 550 m on 2G. Some modems rarely update it."
    )
  ),
  "Wi-Fi" to listOf(
    GlossaryTerm(
      "SSID",
      "The name of the network. It says Hidden network if the access point doesn't send it. On Android 13+, a name that isn't valid text is shown in hex."
    ),
    GlossaryTerm(
      "BSSID",
      "The MAC address of the access point's radio. One router often has several, and each counts as one access point."
    ),
    GlossaryTerm(
      "Access points",
      "A network can have many, such as one for each band of a router. They share a row in the list, and the details show the others."
    ),
    GlossaryTerm(
      "Name suggests…",
      "Some devices have their own Wi-Fi, and its name often tells what they are, such as a printer or a camera. It's no proof, because anyone can choose such a name."
    ),
    GlossaryTerm(
      "Vendor",
      "Usually the maker of the access point, from the start of the BSSID (the OUI). Addresses that a router gives itself have none."
    ),
    GlossaryTerm(
      "Signal",
      "The strength of the last beacon received, or of your own connection if it says Live. About −50 dBm is strong and −80 dBm is weak. Two phone models in the same spot can differ by 10 dB. The list only changes its order after clear changes."
    ),
    GlossaryTerm(
      "Distance",
      "Estimated from the signal strength, or measured with FTM if both sides support it. Indoors, the real distance is in the range shown about two times in three. A measured one is usually right to within 2 m, or 4 m through walls."
    ),
    GlossaryTerm("Band", "2.4, 5, or 6 GHz. Higher bands are faster but don't reach as far."),
    GlossaryTerm("Channel / Width", "The part of the band in use and how wide it is, from 20 to 320 MHz. Wider is faster."),
    GlossaryTerm("Center", "The middle of a channel wider than 20 MHz. A split 80+80 MHz channel has two."),
    GlossaryTerm(
      "Security",
      "How the network is protected. WPA3 is the strongest, then WPA2 and WPA. OWE encrypts networks without a password. WAPI is a Chinese standard. WEP and Open offer no real protection."
    ),
    GlossaryTerm(
      "Cipher",
      "How the data is encrypted: CCMP and GCMP (both AES, secure), TKIP (outdated), WEP (broken), SMS4 (on WAPI), None on an open network, or Unknown if Android doesn't name it."
    ),
    GlossaryTerm(
      "PSK / EAP",
      "How you log in: with a shared password (Pre-Shared Key), or with your own account or certificate (Extensible Authentication Protocol)."
    ),
    GlossaryTerm("WPS", "Wi-Fi Protected Setup: connecting with a button or a PIN. It's convenient but a known weak point."),
    GlossaryTerm(
      "MFP (802.11w)",
      "Management Frame Protection: keeps attackers from disconnecting devices. It's Required, Capable, or Not advertised."
    ),
    GlossaryTerm(
      "FTM responder",
      "Whether the access point supports Fine Timing Measurement (802.11mc, on Android 15+ also 802.11az), which lets a phone measure the distance."
    ),
    GlossaryTerm("Passpoint", "Logs you in to partner hotspots automatically, also known as Hotspot 2.0.")
  ),
  "Bluetooth" to listOf(
    GlossaryTerm(
      "Kind (BLE / Classic)",
      "Bluetooth Low Energy devices, such as watches and trackers, keep sending. Classic devices, such as many speakers and car kits, only answer when someone searches, and most of them only in pairing mode. While the list is open, Spectre searches every 5 minutes."
    ),
    GlossaryTerm(
      "MAC",
      "The device's Bluetooth address. Phones and wearables change theirs every 15 minutes or less for privacy, so one device can be counted more than once."
    ),
    GlossaryTerm(
      "Vendor",
      "Usually the maker of the device or of its Bluetooth module, from the start of the address (the OUI). Random addresses have none, but before Android 15, one can show a wrong maker."
    ),
    GlossaryTerm(
      "Device type",
      "What the device says it is, such as Watch or Keyboard. Many devices don't say. BLE devices show it on Android 13+."
    ),
    GlossaryTerm(
      "Signal",
      "The strength in dBm. For BLE devices, it's an average of the last few seconds. Classic devices have one value per search. The list only changes its order after clear changes."
    ),
    GlossaryTerm(
      "Distance",
      "Estimated from the signal strength. It's typically off by a factor of 2 to 3, and sometimes far more. The details show it after three packets."
    ),
    GlossaryTerm(
      "Adv TX power",
      "The transmit power the device claims. Makers fill it in differently, so Spectre doesn't use it for the distance."
    ),
    GlossaryTerm(
      "Connectable",
      "The device accepts connections, which Inspect GATT needs. The details say Sometimes if only some of its packets say so."
    ),
    GlossaryTerm("Paired", "The device is paired with your phone."),
    GlossaryTerm(
      "Connected",
      "Your phone uses the device right now. Android doesn't tell how strong it is, and many devices go silent meanwhile."
    ),
    GlossaryTerm(
      "Find My / Find Hub",
      "The device can be found through Apple's or Google's network. It can be a tracker, but also headphones, or a phone that is off."
    ),
    GlossaryTerm(
      "iBeacon",
      "Apple's format for beacons. The UUID names the owner, such as a store chain, and major and minor tell its beacons apart."
    ),
    GlossaryTerm(
      "iBeacon RSSI@1m",
      "How strong the beacon says it is at 1 m. Spectre bases the distance on it, and on −59 dBm for all other devices."
    ),
    GlossaryTerm(
      "Address type",
      "Public is a permanent, registered address, Random is one that can change, and Anonymous means that none was sent. Shown on Android 15+."
    ),
    GlossaryTerm(
      "PHY",
      "The radio mode: LE 1M is the standard, LE 2M is faster, and LE Coded reaches farther. Longer advertisements continue on the secondary PHY."
    ),
    GlossaryTerm("Service UUIDs", "Numbers for what the device offers, such as 0x180F for its battery level."),
    GlossaryTerm(
      "Manufacturer / Service data",
      "Extra data in an advertisement. Manufacturer comes from the company ID in it, while Vendor comes from the address."
    ),
    GlossaryTerm("Apple / Google / Microsoft type", "What the advertisement is for, such as AirDrop, Find My, Fast Pair, or Swift Pair."),
    GlossaryTerm(
      "Adv flags",
      "A byte, shown in hex, that says whether the device can be discovered and whether it supports classic Bluetooth."
    ),
    GlossaryTerm(
      "GATT",
      "Generic Attribute Profile: the services and values on a device. Inspecting it connects and reads the values, and never writes. A protected value can make Android ask to pair. If you decline, it says Needs pairing and the inspection stops."
    ),
    GlossaryTerm(
      "GATT values",
      "Decoded after an = sign if Spectre knows the format. Text in quotes is a guess. The raw bytes follow in hex."
    ),
    GlossaryTerm("Characteristic properties", "What a value supports: read, write, notify, indicate, and so on.")
  ),
  "GNSS" to listOf(
    GlossaryTerm(
      "GNSS",
      "Global navigation satellite systems, such as GPS. Your phone only receives their signals, which are far too weak to count toward the RF exposure."
    ),
    GlossaryTerm(
      "Constellation",
      "The satellite system: GPS (US), GLONASS (Russia), Galileo (EU), BeiDou (China), QZSS (Japan), NavIC (India), or SBAS, which makes the others more accurate."
    ),
    GlossaryTerm(
      "Number / FCN",
      "The satellite's number in its constellation. A GLONASS satellite without a known number shows its frequency channel (FCN) instead."
    ),
    GlossaryTerm(
      "C/N0 (dB-Hz)",
      "Carrier-to-noise density: how far the satellite's signal stands above the noise, on its strongest band. About 40 is strong and 20 is weak."
    ),
    GlossaryTerm("Elevation", "How high the satellite is, from 0° at the horizon to 90° overhead."),
    GlossaryTerm("Azimuth", "The direction to the satellite, clockwise from true north, so 90° is east."),
    GlossaryTerm(
      "Range rate",
      "How fast the satellite moves toward or away from you, including your own movement, usually good to 1 or 2 m/s. Geostationary satellites stay near 0. Not measured means that the phone gives no usable value, as with weak signals."
    ),
    GlossaryTerm(
      "Ephemeris data",
      "Whether the phone reports having the satellite's exact orbit. Some phones never report it, and predicted orbits from the internet can replace it."
    ),
    GlossaryTerm(
      "Almanac data",
      "Whether the phone reports having the satellite's rough orbit, which tells it where to look. Some phones never report it."
    ),
    GlossaryTerm("Used for your position / In fix", "The phone used this satellite or this band for its latest position."),
    GlossaryTerm(
      "Bands (L1, L5, E1…)",
      "The frequencies your phone receives from the satellite. Using two at once makes the position more accurate."
    )
  ),
  "Local network scan" to listOf(
    GlossaryTerm("Local IP / Gateway", "Your phone's address in the network, and the router's."),
    GlossaryTerm(
      "CIDR",
      "The size of the network, such as /24 for 254 addresses. Networks with up to 1,022 addresses (/22) are scanned in full, larger ones only around your phone."
    ),
    GlossaryTerm("Interface", "The network interface in use, such as wlan0 for Wi-Fi."),
    GlossaryTerm(
      "Host",
      "A device in the network. It also counts without open ports, unless nearly every address looks like that, which points to a router or firewall."
    ),
    GlossaryTerm(
      "Open port",
      "A port that accepts connections. The name next to it is the service that usually runs there, such as SSH or HTTP."
    ),
    GlossaryTerm("Banner", "The text a service sends back. It often reveals its software and version."),
    GlossaryTerm("mDNS / DNS-SD", "How devices announce services such as AirPlay or printing, also known as Bonjour."),
    GlossaryTerm(
      "SSDP / UPnP",
      "How routers, TVs, and media servers announce themselves. UPnP only means that none of the scanned ports is open. Device XML links to the device's description."
    )
  )
)
