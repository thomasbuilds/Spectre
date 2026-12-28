![Banner](metadata/en-US/images/featureGraphic.png)

**Spectre** is an Android app for observing and interacting with the wireless environment around you. It monitors signals from Bluetooth devices, Wi-Fi access points, cellular towers, and GNSS satellites. Spectre also features a growing set of pentesting tools, constrained by Android's security model.

## Installation

**Minimum supported version: Android 12 (API 31)**

[<img src="https://raw.githubusercontent.com/machiav3lli/oandbackupx/034b226cea5c1b30eb4f6a6f313e4dadcbb0ece4/badge_github.png" alt="Get it on GitHub" height="80">](https://github.com/thomasbuilds/Spectre/releases/latest)
[<img src="https://fdroid.gitlab.io/artwork/badge/get-it-on.png" alt="Get it on F-Droid" height="80">](https://f-droid.org/packages/dev.thomasbuilds.spectre)
[<img src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png" alt="Get it on Obtainium" height="80">](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/thomasbuilds/Spectre)

It's good practice to verify the APK's signing certificate against the [CERT.sha256](CERT.sha256) fingerprint before installing. Once Spectre is installed, grant the permissions it requests - they power the scanners, the GATT inspector, the local network scan, and the monitoring notification, and nothing else. The app has no ads, trackers, or analytics.

## Features

- **RF exposure:** One live dBm figure for the combined strength of the cellular, Wi-Fi, and Bluetooth signals around you, shown on a gauge and in the monitoring notification once all three are measuring.
- **Cellular:** Serving and neighbor cells on 5G, 4G, 3G, and 2G with carrier name, identifiers, bands, reference measurements, and a rough timing-advance distance on 4G and 2G where available, across every active SIM.
- **Wi-Fi:** Access points on the 2.4, 5, and 6 GHz bands with vendor, security, cipher, channel, width, and distance: measured by FTM ranging (802.11mc, plus 802.11az on Android 15+) where the hardware supports it, estimated from signal strength otherwise.
- **Bluetooth LE:** Advertising devices with name, MAC, vendor, RSSI, a rough distance, address type (Android 15+), PHY, service UUIDs, and decoded manufacturer data, including the UUID, major, and minor of iBeacons.
- **GNSS:** Multi-constellation tracking with dual-frequency support, carrier-to-noise, elevation, azimuth, range rate, and used-in-fix status.
- **Local network scan:** Host discovery that also finds devices without open ports, via TCP-connect probes and SSDP / UPnP, with banner grabbing, service fingerprinting, and reverse DNS, plus mDNS / DNS-SD service discovery.
- **GATT inspector:** Connect to a BLE device, enumerate its services and characteristics, and read and decode their values. Inspection is read-only, though a protected value can make Android ask to pair.
- **Filter and sort:** Narrow the Wi-Fi list by band, security, WPS, or vendor and the Bluetooth list by manufacturer or address type (Android 15+). Sort both by signal strength or detection order, Wi-Fi also by name and Bluetooth by MAC address.
- **Theme:** Light, dark, or follow the system.

## Android limitations

**Signal strength is a reference measurement, not total power.** Modems report RSRP (4G), SS-RSRP (5G), or RSCP (3G), the power of a reference signal, not the power of the whole channel. Spectre rebuilds the full power from the quality reported with it, RSRQ or Ec/No: the reference signal's share of everything received on the channel. If the quality is missing, the cell counts as fully loaded. 4G and 5G also need the channel width. A 4G cell that reports none takes it from another cell on its channel, or counts as 15 MHz wide. 5G cells never report one, so Spectre assumes 90 MHz between 2.3 and 5 GHz or on an unknown channel, and 15 MHz elsewhere and on band n7. 2G readings, and 3G ones on phones that report RSSI, are already total power, but Android caps them at -51 dBm, so a -51 dBm reading means ≥ -51 dBm. The converted figure is usually within 3 dB of the modem's own full-channel reading on 4G and within 5 dB on 5G, and the modem itself can be 5 to 8 dB off. It describes a cell while it transmits: averaged over time, a quiet 4G cell delivers 5 to 10 dB less and a quiet 5G cell far less. A row shows what that cell alone delivers, while the cellular card and the gauge count everything received on each channel, so they can read higher than the strongest row. Expand a cell to see the raw RSRP, SS-RSRP, or RSCP.

**Powers cannot be added in dBm.** dBm is logarithmic, so Spectre converts each reading to linear power (milliwatts), adds them, and converts back, which means the strongest emitters dominate the total. Cellular readings are first converted to the wideband figure above. Only the strongest cell per channel, the strongest access point per Wi-Fi channel, and the strongest Bluetooth device count: a cellular reading already contains the other cells on its channel, access points on one channel take turns, and Bluetooth devices send too briefly to overlap often.

**The total is a signal level, not a dose.** It covers only what the phone can identify: your own carrier's cells, Wi-Fi access points, and Bluetooth LE devices that advertise. Other carriers' networks, nearby phones, radio and TV broadcasts, connected Bluetooth accessories, and your own phone's transmissions are left out, although your own phone is usually the largest source and transmits harder as the signal weakens. Wi-Fi and Bluetooth readings are the strength of packets while they are on the air, a few percent of the time or less for most devices, so their average power is roughly 10 to 30 dB lower. Phone antennas aren't calibrated either, so expect errors of 6 dB, a factor of four, or more.

**5G NSA depends on the modem.** In 5G NSA the phone rides on a 4G anchor cell and adds a 5G carrier on top. If the modem lists the 5G carrier as a separate cell, Spectre shows it as its own 5G cell, marked Secondary serving when the modem flags it as serving. Otherwise Spectre adds it from the strength Android reports for the connection, without its identity or channel. Android only renews that strength when the signal crosses a threshold, so on phones whose modem doesn't measure listed 5G carriers, such as the Pixel 9, it's often missing. The row then says Strength not reported, and the total leaves the carrier out. Standalone 5G (5G SA) always has a 5G serving cell. The Modem line shows the network type Android reports, which can read 5G NSA as soon as the 4G cell can add a 5G carrier.

**Only your carrier's cells normally appear.** The modem measures the frequencies your SIM's network and its roaming partners point it to, so cells from other carriers rarely show up, and the cellular figure leaves out their towers, which are often just as strong. Android's telephony APIs also report a single subscription by default, so Spectre monitors every active SIM to cover both carriers on a dual-SIM phone.

**Some modems list cells that don't exist.** Samsung modems, including those in Pixel 6 to 10, list 2G and 3G cells as 4G neighbors, and also neighbors that aren't there at all. Spectre leaves out 4G neighbors without a plausible RSRQ or channel and, on the serving cell's channel, all with an RSRQ of -17 dB or lower. That also hides a few weak cells that are real, but the total hardly changes, because only the strongest cell per channel counts.

**Wi-Fi scan throttling.** Android lets each foreground app, including one running a foreground service like Spectre's monitor, start four Wi-Fi scans every two minutes. Spectre paces itself to one scan every 31 seconds while throttling is on, and one every 5 seconds once it is disabled in Developer options. A scan that falls due while the phone sleeps starts when it wakes. Spectre also consumes the results of system-initiated scans, so the list keeps updating even when its own scans are throttled.

**Only advertising Bluetooth devices are visible.** The scan hears Bluetooth LE advertisements and nothing else. Earbuds, watches, and other accessories often stop advertising while they are connected, and Bluetooth Classic is never heard, so the devices you are using can be missing from the list and from the total.

**Distance is not handed to you.** Android gives no distance to most emitters. Spectre uses true ranging where it exists (Wi-Fi FTM, timing advance on the serving 4G or 2G cell) and a path-loss model for other Wi-Fi and Bluetooth signals. Measured Wi-Fi distances are usually within 2 m, or 4 m through walls. Modeled ones come in steps such as ~5 m and ~10 m. Indoors, the real distance to an access point is between half and double the estimate about two times in three. A Bluetooth estimate is typically off by a factor of 2 to 3 and sometimes far more, because walls, bodies, and the way a device is held shift the signal by 10 to 20 dB. It starts from the signal strength at 1 m that iBeacons send, or from -59 dBm for every other device. The TX power that many devices advertise is not used, because it does not predict what arrives. Bluetooth distances read Pending until three packets have arrived.

**Timing advance is coarse.** It counts in steps of 78 m on 4G, 150 m on phones with a Qualcomm modem, and 550 m on 2G, and reflections add to it, so 4G distances are good to about 250 m. Samsung modems, including those in Pixel 6 to 10, rarely update it while connected, so the distance can lag as you move. Some modems mix absolute 5G values with adjustments, so there is no 5G distance.

**GNSS details depend on the chip.** Range rate is the chip's Doppler measurement minus the drift of the phone's own clock, usually good to 1 or 2 m/s. Android does not require it for SBAS satellites, so those can show Not measured. Some phones never report whether they hold ephemeris or almanac data, even for satellites in the fix.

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
