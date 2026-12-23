package dev.thomasbuilds.spectre.help

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.thomasbuilds.spectre.ui.kit.SectionHeader

private data class GlossaryTerm(
  val term: String,
  val definition: String
)

internal fun LazyListScope.glossary() {
  GLOSSARY.forEach { (title, terms) ->
    item(key = title, contentType = "glossarySection") {
      Spacer(Modifier.height(20.dp))
      SectionHeader(title, Modifier.padding(start = 4.dp, bottom = 8.dp))
      Column(
        Modifier
          .fillMaxWidth()
          .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp))
          .padding(horizontal = 16.dp)
      ) {
        terms.forEachIndexed { index, (term, definition) ->
          if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
          // Focusable, so that a keyboard can scroll the list.
          Column(
            Modifier
              .fillMaxWidth()
              .focusable()
              .semantics(mergeDescendants = true) {}
              .padding(vertical = 12.dp)
          ) {
            Text(term, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(3.dp))
            Text(definition, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }
      }
    }
  }
}

private val GLOSSARY =
  mapOf(
    "RF exposure" to
      listOf(
        GlossaryTerm(
          "dBm",
          "Decibel-milliwatts, a logarithmic measure of power. Less negative is stronger, and every 10 dB is a factor of ten: -40 dBm is 100,000 times as strong as -90 dBm."
        ),
        GlossaryTerm(
          "RF exposure",
          "The cellular, Wi-Fi, and Bluetooth signals your phone can identify, added into one figure once all three are measuring. The strongest few dominate it. It is a signal level, not a dose or a safety reading: packets count at full strength although they are on the air a few percent of the time or less, and your own phone's transmissions, usually the largest source, aren't included."
        )
      ),
    "Cellular" to
      listOf(
        GlossaryTerm(
          "Serving / Secondary serving / Neighbor",
          "The serving cell is the one your phone is camped on. A secondary serving cell carries extra data alongside it, as with carrier aggregation or 5G NSA. Neighbor cells are others the modem can also see. Many phones don't say which cells carrier aggregation adds. Those show as Neighbor."
        ),
        GlossaryTerm("Connected", "Marks the cells that carry your data, so none has it while you're on Wi-Fi."),
        GlossaryTerm(
          "Unknown carrier",
          "A cell whose carrier the modem doesn't name, as with most neighbors. It usually belongs to your own carrier, too."
        ),
        GlossaryTerm(
          "Modem",
          "The network type Android reports, which follows your carrier's branding. 5G+ is a faster 5G, LTE-CA is 4G on several frequencies at once, and LTE-A Pro is a later version of 4G. It can say 5G NSA as soon as the 4G cell could add 5G, even while it doesn't."
        ),
        GlossaryTerm(
          "5G NSA",
          "5G Non-Standalone: a 4G anchor cell with a 5G carrier added for speed. If the phone doesn't list the 5G carrier as a cell, its row shows only the signal readings."
        ),
        GlossaryTerm("5G SA", "5G Standalone: pure 5G with no 4G anchor, so the serving cell and its reading are 5G."),
        GlossaryTerm("MCC", "Mobile Country Code: identifies the carrier's country."),
        GlossaryTerm("MNC", "Mobile Network Code: identifies the carrier within that country. MCC and MNC together name the operator."),
        GlossaryTerm(
          "CI / CID / NCI",
          "Cell Identity, the cell's unique id on the network (on 2G, unique within its LAC). CI is 4G, CID is 3G and 2G, NCI is 5G."
        ),
        GlossaryTerm(
          "PCI / PSC",
          "Physical Cell ID (4G/5G) or Primary Scrambling Code (3G): a small, locally reused code that tells apart cells on the same frequency."
        ),
        GlossaryTerm(
          "TAC / LAC",
          "Tracking Area Code (4G/5G) or Location Area Code (3G/2G): the zone a cell belongs to, used by the network to page your phone."
        ),
        GlossaryTerm(
          "ARFCN family",
          "EARFCN (4G), NR-ARFCN (5G), UARFCN (3G), and ARFCN (2G) are channel numbers that map to the center frequency of a cell's channel. On 5G almost every phone reports the synchronization signal instead, which can be tens of MHz from the center."
        ),
        GlossaryTerm("Bands", "The frequency band in use, such as n78 on 5G or B3 on 4G."),
        GlossaryTerm("RSRP", "Reference Signal Received Power: the main 4G/5G signal strength, measured per subcarrier."),
        GlossaryTerm(
          "RSRQ / SS-RSRQ",
          "Reference Signal Received Quality (SS-RSRQ on 5G): the reference signal's share of all power received on the channel, in dB. Spectre uses it to turn RSRP into the channel's full power."
        ),
        GlossaryTerm("SS-SINR", "Signal-to-Interference-plus-Noise Ratio of a 5G cell. Higher means a cleaner signal."),
        GlossaryTerm("SS-RSRP / CSI-RSRP", "5G forms of RSRP, measured on the synchronization signal or the CSI reference signal."),
        GlossaryTerm(
          "RSCP",
          "Received Signal Code Power: the 3G signal strength. Shown as RSSI when the phone reports the channel's total power instead."
        ),
        GlossaryTerm(
          "Ec/No",
          "Energy per chip over noise: the 3G pilot's share of the total channel power, in dB. Spectre uses it to turn RSCP into the channel's full power."
        ),
        GlossaryTerm("SNR", "Signal-to-Noise Ratio of a 4G cell. Higher means a cleaner signal."),
        GlossaryTerm("CQI", "Channel Quality Indicator, the phone's own rating of a 4G link, from 0 (worst) to 15 (best)."),
        GlossaryTerm("RXQUAL", "Received quality of a 2G channel, from 0 (best) to 7 (worst), each a range of bit error rates."),
        GlossaryTerm("BSIC", "Base Station Identity Code: tells apart 2G cells that share a frequency."),
        GlossaryTerm(
          "TA",
          "Timing Advance: round-trip timing to the tower, which gives a rough distance. One step is 78 m on 4G, 150 m on phones with a Qualcomm modem, and 550 m on 2G."
        )
      ),
    "Wi-Fi" to
      listOf(
        GlossaryTerm(
          "SSID",
          "The network name. Shown as Hidden when the network does not broadcast it, and on Android 13+ as hex digits when it isn't valid UTF-8 text."
        ),
        GlossaryTerm(
          "BSSID",
          "The access point radio's MAC address. One physical router often runs several, and each is listed and counted as one AP."
        ),
        GlossaryTerm(
          "Vendor",
          "The organization that registered the BSSID's address block, usually the access point's maker, from the OUI at its start. Not shown for locally administered BSSIDs, which some routers give their extra networks."
        ),
        GlossaryTerm(
          "Signal",
          "The strength of the last beacon received from the access point, in dBm, or of your current connection when marked live. Phones differ: two models in the same spot can read 10 dB apart."
        ),
        GlossaryTerm(
          "Distance",
          "Estimated from signal strength, or measured with FTM where both the access point and your phone support it. The row marks an estimate with ~ from 1 m up, and the details show the range from half to double of it. Indoors, the real distance is in that range about two times in three. A measured one is usually right to within 2 m, or 4 m through walls."
        ),
        GlossaryTerm("Band", "2.4, 5, or 6 GHz. Higher bands are faster but carry less far."),
        GlossaryTerm("Channel / Width", "Which slice of the band is used and how wide it is, from 20 up to 320 MHz. Wider is faster."),
        GlossaryTerm("Center", "The middle of a channel wider than 20 MHz. A split 80+80 MHz channel has two."),
        GlossaryTerm(
          "Security",
          "The protection in use. WPA3 is strongest, then WPA2 and the older WPA; OWE encrypts otherwise-open networks; WAPI is a Chinese standard; Open and WEP offer no real protection."
        ),
        GlossaryTerm(
          "Cipher",
          "The encryption in use: CCMP (AES) on WPA2 and WPA3, GCMP-256 on Wi-Fi 7 and WPA3 high-security, CCMP-256 and GCMP-128 (other AES modes), TKIP (deprecated), SMS4 on WAPI, WEP (broken), Unknown for a cipher Android does not name, or None on an open network."
        ),
        GlossaryTerm("PSK / EAP", "How you authenticate: a Pre-Shared Key (a password) or EAP (enterprise login)."),
        GlossaryTerm("WPS", "Wi-Fi Protected Setup, push-button or PIN pairing. Convenient but a well-known weak point."),
        GlossaryTerm(
          "MFP (802.11w)",
          "Management Frame Protection, which blocks forced-disconnect attacks. Shown as Required, Capable, or Not advertised."
        ),
        GlossaryTerm(
          "FTM responder",
          "Whether the access point supports Fine Timing Measurement (802.11mc, or 802.11az on Android 15+), which lets a phone with Wi-Fi RTT measure the distance instead of estimating it."
        ),
        GlossaryTerm("Passpoint", "Hotspot 2.0: automatic, secure roaming onto partner networks.")
      ),
    "Bluetooth" to
      listOf(
        GlossaryTerm(
          "MAC",
          "The device's Bluetooth address. Phones and wearables usually use private ones that change every 15 minutes or less, sometimes several at once, so one device can be counted more than once."
        ),
        GlossaryTerm(
          "Vendor",
          "The organization that registered the address block, usually the device or module maker, from the OUI of a public address. Not shown for random addresses on Android 15+; before that the address type is unknown, so a random address occasionally shows a coincidental maker."
        ),
        GlossaryTerm("RSSI", "Received signal strength in dBm, averaged over the packets of the last few seconds."),
        GlossaryTerm(
          "Distance",
          "Estimated from signal strength alone, so it comes in coarse steps such as ~5 m and ~10 m. Walls, bodies, and the way either device is held shift the signal by 10 to 20 dB. Expect it to be off by a factor of 2 to 3, and sometimes far more. Reads Pending until three packets have arrived."
        ),
        GlossaryTerm(
          "Adv TX power",
          "The transmit power the device claims. Makers fill it in differently, so Spectre shows it but does not use it for distance."
        ),
        GlossaryTerm(
          "Connectable",
          "Whether the device accepts connections, which Inspect GATT needs. Reads Sometimes when only some of its packets say so."
        ),
        GlossaryTerm(
          "iBeacon",
          "Apple's beacon format. The UUID names the deployment, such as a store chain, and the major and minor numbers tell its beacons apart."
        ),
        GlossaryTerm(
          "iBeacon RSSI@1m",
          "The signal strength a beacon says it produces at 1 meter. Spectre bases the distance on it, and on -59 dBm for devices that do not send one."
        ),
        GlossaryTerm(
          "Address type",
          "Public (a permanent registered address), Random (static, or a rotating private address), or Anonymous (sent without an address). Shown on Android 15+."
        ),
        GlossaryTerm(
          "PHY",
          "The LE radio mode: 1M standard, 2M faster, or Coded for long range. An advertisement starts on the primary PHY, and an extended one continues on the secondary."
        ),
        GlossaryTerm("Service UUID", "Identifies a capability the device advertises (a GATT service)."),
        GlossaryTerm(
          "Manufacturer / service data",
          "Maker- or service-specific data in the advertisement. Manufacturer is the brand from the Bluetooth SIG company ID, distinct from Vendor (from the OUI of the address)."
        ),
        GlossaryTerm(
          "Apple / Google / Microsoft type",
          "The feature an advertisement belongs to, such as AirDrop, Find My, Fast Pair, or Swift Pair."
        ),
        GlossaryTerm(
          "Adv flags",
          "The advertising flags byte: the device's discoverable mode and whether it supports classic Bluetooth, shown in hex."
        ),
        GlossaryTerm(
          "GATT",
          "Generic Attribute Profile, the tree of services and characteristics on a device. Inspecting it connects and reads the readable values without writing anything. A protected value can make Android ask to pair. Declining is safe: the value then shows Needs pairing and the inspection stops. Values Android withholds from apps show Restricted by Android."
        ),
        GlossaryTerm(
          "GATT values",
          "Decoded after an = sign where Spectre knows the format. Text in quotes is a guess. The raw bytes always follow in hex, as in 0x 4d 31."
        ),
        GlossaryTerm("Characteristic properties", "What a value supports: read, write, notify, indicate, and so on.")
      ),
    "GNSS" to
      listOf(
        GlossaryTerm(
          "Constellation",
          "The satellite system: GPS (US), GLO for GLONASS (Russia), GAL for Galileo (EU), BDS for BeiDou (China), QZS for QZSS (Japan), IRN for NavIC (India), or SBS for SBAS (accuracy augmentation)."
        ),
        GlossaryTerm(
          "SV / FCN",
          "SV stands for space vehicle and comes before the satellite's number within its constellation. A GLONASS satellite whose slot number is unknown shows FCN instead, its frequency channel from -7 to +6."
        ),
        GlossaryTerm(
          "C/N0 (dB-Hz)",
          "Carrier-to-noise density: how far a satellite's signal stands above the noise. Around 40 and above is strong. Each row shows the satellite's strongest band. Readings differ by several dB between phones."
        ),
        GlossaryTerm("Elevation", "Angle above the horizon, from 0 at the horizon to 90 directly overhead."),
        GlossaryTerm(
          "Azimuth",
          "Direction to the satellite, clockwise from true north, so 90 is east. A compass points to magnetic north and can differ by several degrees."
        ),
        GlossaryTerm(
          "Range rate",
          "How fast the distance to the satellite is changing, corrected for the phone's own clock and usually good to 1 or 2 meters per second. Most satellites approach as they rise and recede as they set; geostationary ones stay near 0. It includes your own movement. Not measured means the phone gives no usable rate, which is normal for SBAS and for weak signals."
        ),
        GlossaryTerm(
          "Ephemeris data",
          "Whether the phone reports holding the satellite's precise orbit. A satellite can be in the fix without it, because phones also use predicted orbits from the internet, and some phones never report it."
        ),
        GlossaryTerm(
          "Almanac data",
          "Whether the phone reports holding coarse, long-lived orbit data for the satellite, used to know roughly where to look for it. Some phones never report it."
        ),
        GlossaryTerm("In fix", "Marks a band the phone used in its latest position fix."),
        GlossaryTerm(
          "Bands (L1, L5, E1...)",
          "The carrier frequencies the phone receives from the satellite. Using two at once, dual-frequency, sharpens accuracy."
        )
      ),
    "Local network scan" to
      listOf(
        GlossaryTerm("Local IP / Gateway", "Your phone's own address on the network, and the router's address."),
        GlossaryTerm(
          "CIDR",
          "The subnet size, such as /24. Subnets from /22 (1,022 addresses) to /30 are scanned in full, wider ones as the /22 around your phone plus the gateway; /31 and /32 are not scanned."
        ),
        GlossaryTerm("Interface", "The network interface in use, for example wlan0."),
        GlossaryTerm(
          "Host",
          "A device found responding on the local network. One that refuses every connection counts too, unless nearly every address refuses, which points to a firewall."
        ),
        GlossaryTerm("Open port", "A TCP port accepting connections, labeled with its usual service such as SSH or HTTP."),
        GlossaryTerm("Banner", "Text a service returns when connected to, often revealing its software and version."),
        GlossaryTerm("mDNS / DNS-SD", "Multicast DNS service discovery (Bonjour): how devices announce services like AirPlay or printers."),
        GlossaryTerm(
          "SSDP / UPnP",
          "Discovery for routers, smart TVs, media servers, and similar devices. A device that answers but has none of the scanned ports open reads UPnP only, and Device XML is the link to its description."
        )
      )
  )
