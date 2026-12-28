![Banner](metadata/en-US/images/featureGraphic.png)

Spectre is an Android app that shows the radio signals around you: cell towers, Wi-Fi networks, Bluetooth devices, and satellites such as GPS. You see how strong each one is, and often also who made or runs it and roughly how far away it is.

It's free and open source, without ads, trackers, or an account.

## What you can do with it

- See how strong the signals around you are. One number adds up the cell towers, Wi-Fi networks, and Bluetooth devices that your phone can identify, and a notification keeps it in view while you walk around.
- Find the best spot for your router or for a call by comparing the signal in different rooms.
- Find out who made a Wi-Fi access point, how it's secured, and which channel it uses.
- Discover Bluetooth devices such as headphones, watches, TVs, and trackers, and see what they reveal to everyone nearby.
- See which satellites your phone receives, where they are in the sky, and which ones it uses to find your position.
- Check which devices are in your own network, and which services they offer.

Tap anything in a list to see its details. A glossary in the app explains the technical terms.

## Installation

Spectre needs Android 12 or newer.

[<img src="https://raw.githubusercontent.com/machiav3lli/oandbackupx/034b226cea5c1b30eb4f6a6f313e4dadcbb0ece4/badge_github.png" alt="Get it on GitHub" height="80">](https://github.com/thomasbuilds/Spectre/releases/latest)
[<img src="https://fdroid.gitlab.io/artwork/badge/get-it-on.png" alt="Get it on F-Droid" height="80">](https://f-droid.org/packages/dev.thomasbuilds.spectre)
[<img src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png" alt="Get it on Obtainium" height="80">](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/thomasbuilds/Spectre)

All three give you the same file, so you can switch between them. F-Droid and Obtainium also keep it up to date. Every release is signed with the same certificate. Its fingerprint is in [CERT.sha256](CERT.sha256), in case you want to check a download.

## Permissions and privacy

Android only shows cells, Wi-Fi networks, Bluetooth devices, and satellites to apps that may know your location, because these signals can reveal where you are. That's why Spectre asks for it. When you first start the app, it explains every permission.

Spectre has no server, and it saves nothing but your settings. Only the local network scan uses the network: it contacts the devices in your network and asks your phone's DNS server for their names. That server can be on the internet.

## What the numbers mean

**dBm** is the unit for signal strength. The numbers are negative, and closer to zero is stronger: -50 dBm is a strong signal, -90 dBm a weak one. 10 dB more is ten times the power.

**RF exposure** is the big number on the start screen. It's a signal level, not a health reading, so it can't tell you whether something is safe. It also leaves out what your own phone sends, which is usually the strongest signal near you.

**Distances are rough.** Most are estimated from the signal strength, and every wall, body, or hand in between changes it. Read "~5 m" as "somewhere between 2 and 10 m".

**Not everything shows up.** Phones normally only see the cells of your own carrier. Bluetooth devices are visible while they announce themselves, and many headphones and watches stop doing that once they're connected.

[How Spectre measures, and how accurate it is](docs/accuracy.md) explains the values in detail.

## For technical readers

| Part | What it shows |
|---|---|
| **Cellular** | 5G, 4G, 3G, and 2G on every active SIM: serving and neighbor cells with reference measurements such as RSRP, RSRQ, and SNR, identifiers, channels, and bands, and a rough timing-advance distance on 4G and 2G |
| **Wi-Fi** | 2.4, 5, and 6 GHz: security, ciphers, WPS, channel, width, vendor, and FTM ranging where the hardware supports it (802.11mc, on Android 15+ also 802.11az) |
| **Bluetooth LE** | Vendor, address type (Android 15+), PHY, service UUIDs, and decoded manufacturer data, including the UUID, major, and minor of iBeacons |
| **GNSS** | GPS, GLONASS, Galileo, BeiDou, QZSS, NavIC, and SBAS, also on two frequencies: C/N0, elevation, azimuth, range rate, and use in the position fix |
| **Local network scan** | Devices with or without open ports, 22 TCP ports with banners, reverse DNS, SSDP/UPnP, and mDNS/DNS-SD |
| **GATT inspector** | Connects to a Bluetooth LE device and decodes its services and values. It only reads, but a protected value can make Android ask to pair |

The last two also help with security tests.

## Contributing

Every modem behaves a little differently, so reports from other phones and carriers are especially useful. If something looks wrong, please [open an issue](https://github.com/thomasbuilds/Spectre/issues). To work on the code, read [CONTRIBUTING.md](.github/CONTRIBUTING.md).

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

## License

[GPL-3.0](LICENSE)
