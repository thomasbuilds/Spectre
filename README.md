![Banner](metadata/en-US/images/featureGraphic.png)

**Spectre** is an Android app for observing and interacting with the wireless environment around you. It shows the signals of Bluetooth devices, Wi-Fi access points, cell towers, and navigation satellites such as GPS: what is there, how strong it is, and often roughly how far away. Spectre also features a growing set of pentesting tools, constrained by Android's security model.

## Installation

**Minimum supported version: Android 12 (API 31)**

[<img src="https://raw.githubusercontent.com/machiav3lli/oandbackupx/034b226cea5c1b30eb4f6a6f313e4dadcbb0ece4/badge_github.png" alt="Get it on GitHub" height="80">](https://github.com/thomasbuilds/Spectre/releases/latest)
[<img src="https://fdroid.gitlab.io/artwork/badge/get-it-on.png" alt="Get it on F-Droid" height="80">](https://f-droid.org/packages/dev.thomasbuilds.spectre)
[<img src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png" alt="Get it on Obtainium" height="80">](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/thomasbuilds/Spectre)

It's good practice to verify the APK's signing certificate against the [CERT.sha256](CERT.sha256) fingerprint before installing. Once Spectre is installed, grant the permissions it requests - they power its features and nothing else. Android requires the precise location permission for reading these signals, but Spectre never stores or sends your location. The app has no ads, trackers, or analytics.

## Features

- **Radio frequency (RF) exposure:** One live number for how strong the cellular, Wi-Fi, and Bluetooth signals around you are together, in the app and in a notification, with a curve of the last minute and the share of each source. It needs all three to be measuring.
- **Cellular:** The cell your phone uses and its neighbors on 5G, 4G, 3G, and 2G, across every active SIM, with carrier, identifiers, bands, and signal measurements as far as the modem reports them, and often a rough distance to the 4G or 2G cell in use.
- **Wi-Fi:** The networks and access points around you on 2.4, 5, and 6 GHz with vendor, security, channel, width, and distance, which is measured (FTM: 802.11mc, on Android 15+ also 802.11az) where the hardware supports it. Open networks and devices with their own Wi-Fi, such as printers and cameras, have their own groups.
- **Bluetooth:** Nearby devices such as headphones, watches, and trackers, both BLE and Classic, with name, vendor, signal strength, rough distance, and what they reveal about themselves: services, manufacturer, and iBeacon IDs. Your own devices come first.
- **GNSS:** The satellites of GPS, Galileo, GLONASS, BeiDou, and others with signal strength per frequency, position in the sky, range rate, and whether your phone uses them for its position.
- **Local network scan:** The devices in your network with their names and common open ports, and the services they announce, found with TCP probes, reverse DNS, SSDP / UPnP, and mDNS.
- **GATT inspector:** Connect to a Bluetooth LE device, list its services and characteristics, and read their values, such as the battery level.
- **Search and filter:** Find a Wi-Fi or Bluetooth device by its name, maker, or address, and narrow or reorder the lists.

Tap an entry for its details and a curve of its last minute. A glossary in the app explains the technical terms.

## Android limitations

**RF exposure is a signal level, not a health reading.** It only covers what your phone can identify. Other carriers' towers and most of what nearby phones send are left out, and so is your own phone, although it's usually the strongest source. Expect errors of 6 dB, a factor of four, or more.

**Modems report a reference measurement, not total power.** On 5G, 4G, and 3G, that's mainly the power of a reference signal (SS-RSRP, RSRP, or RSCP). Spectre calculates the full power from it and the signal quality, so that cells can be compared with Wi-Fi and Bluetooth. For a whole channel, as in the total, the result is usually within 3 dB of the modem's own reading on 4G and within 5 dB on 5G. A row only counts its own cell, so it can be lower. Open it to see the raw value.

**Powers cannot be added in dBm.** dBm is logarithmic: 10 dB more is ten times the power. Spectre converts each reading to milliwatts, adds them, and converts back, so the strongest sources dominate. Only the strongest cell per channel, the strongest access point per Wi-Fi channel, and the strongest BLE device count, because the others are already included or send at other moments.

**5G NSA depends on the modem.** On most 5G networks, the phone rides on a 4G cell and adds a 5G carrier on top. Not every modem tells Android about that carrier and its strength. Without the strength, its row says so or is missing, and the total leaves the carrier out.

**Only your carrier's cells normally appear.** The modem usually measures only the frequencies of your SIM's network and its roaming partners. Samsung modems can also list cells that don't exist. Spectre leaves out what looks like one, which also hides a few weak real cells.

**Wi-Fi scan throttling.** Android allows an app in the foreground four Wi-Fi scans every two minutes. Spectre therefore scans every 31 seconds, or every 5 seconds once you disable throttling in Developer options.

**Many Bluetooth devices are silent.** BLE devices show up when they advertise. Bluetooth Classic devices only answer a search, and most of them only in pairing mode. Because a search slows down connected devices, Spectre searches every 5 minutes, only while the Bluetooth list is open, and not while audio plays over Bluetooth. The devices your phone is connected to are listed, too, but Android doesn't tell how strong they are.

**Distance is not handed to you.** Spectre measures it where that's possible: Wi-Fi FTM is usually good to 2 m, or 4 m through walls, and the timing advance of a 4G cell to about 250 m, although Samsung modems rarely update it. For all other Wi-Fi and Bluetooth devices, it's estimated from the signal strength. Indoors, an access point is between half and double that distance away about two times in three. Bluetooth estimates are typically off by a factor of 2 to 3, and sometimes far more.

## Sponsor

Spectre is free, open-source, and ad-free. Donations toward its continued development are very welcome.

### Bitcoin

```
bc1qphgd8leqsf06qlm6jjxpuw2rtq9f9hdjnhfluh
```

### Monero

```
85fzziWM1pH77HWHNhE6aAN9uaHrLL7CMFA72rVecmMDR1fUjfv9YmS6GGeiV3hDEn7e9d8v4hfMSRmmEp171fpR4nipNfZ
```

Thank you for supporting the project.
