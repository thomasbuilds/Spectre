# How Spectre measures, and how accurate it is

Android and the chips in your phone decide what an app can measure. This page says where Spectre's values come from and how far you can trust them.

| Value | Usually accurate to |
|---|---|
| Strength of a cell | 3 dB on 4G and 5 dB on 5G, compared with the modem's own reading of the whole channel |
| RF exposure | 6 dB, a factor of four, or worse |
| Wi-Fi distance, measured | 2 m, or 4 m through walls |
| Wi-Fi distance, estimated | between half and double, two times in three |
| Bluetooth distance | a factor of 2 to 3, sometimes far more |
| Distance to a 4G cell | about 250 m |
| Range rate of a satellite | 1 or 2 m/s |

## Signal strength of cells

Modems don't report the power of a whole channel, only that of a reference signal in it: RSRP on 4G, SS-RSRP on 5G, and RSCP on 3G. Spectre calculates the full power from it, so that cells can be compared with Wi-Fi and Bluetooth. That takes two more values:

- **The quality** reported with it, RSRQ or Ec/No. It's the reference signal's share of everything received on the channel. Without it, the cell counts as fully loaded.
- **The width of the channel,** on 4G and 5G. A 4G cell that doesn't report it takes it from another cell on its channel, or counts as 15 MHz wide. 5G cells never report it, so Spectre assumes 90 MHz between 2.3 and 5 GHz or on an unknown channel, and 15 MHz elsewhere and on band n7.

2G readings are already total power, and so are 3G readings on phones that report RSSI. Android caps them at -51 dBm, so -51 dBm means "-51 dBm or more".

The result is usually within 3 dB of the modem's own full-channel reading on 4G and within 5 dB on 5G, and the modem itself can be 5 to 8 dB off. It describes a cell while it transmits. Averaged over time, a quiet 4G cell delivers 5 to 10 dB less, and a quiet 5G cell far less.

A row in the list shows what that cell alone delivers. The cellular card and the gauge count everything received on each channel, so they can read higher than the strongest row. Expand a cell to see the raw RSRP, SS-RSRP, or RSCP.

## RF exposure

dBm is logarithmic, so powers can't be added in dBm. Spectre converts each reading to milliwatts, adds them, and converts the sum back. The strongest sources therefore dominate the total. It only counts:

- **the strongest cell on each channel,** because its reading already contains the other cells there
- **the strongest access point on each Wi-Fi channel,** because access points on one channel take turns
- **the strongest Bluetooth device,** because Bluetooth devices send too briefly to overlap often

There's only a total while cellular, Wi-Fi, and Bluetooth are all measuring.

It's a signal level, not a dose. It covers only what the phone can identify: your own carrier's cells, Wi-Fi access points, and Bluetooth LE devices that advertise. Other carriers' networks, nearby phones, radio and TV broadcasts, connected Bluetooth accessories, and your own phone's transmissions are left out. Your own phone is usually the largest source, and it transmits harder as the signal weakens.

Wi-Fi and Bluetooth readings are the strength of packets while they are on the air. For most devices, that's a few percent of the time or less, so their average power is roughly 10 to 30 dB lower. Phone antennas aren't calibrated either.

## Cells

**Only your carrier's cells normally appear.** The modem measures the frequencies that your SIM's network and its roaming partners point it to. Cells from other carriers rarely show up, and the cellular figure leaves out their towers, which are often just as strong. Android's telephony APIs also report a single subscription by default, so Spectre monitors every active SIM to cover both carriers on a dual-SIM phone.

**5G NSA depends on the modem.** In 5G NSA, the phone rides on a 4G anchor cell and adds a 5G carrier on top.

- If the modem lists that carrier as a cell, it gets its own row, marked "Secondary serving" when the modem flags it as serving.
- If the modem never lists it, Spectre adds a row from the strength Android reports for the connection, without identity or channel, while Android shows the 5G icon.
- Android only renews that strength when the signal crosses a threshold. On phones whose modem lists the carrier without measuring it, such as the Pixel 9, the strength is often missing. The row then says "Strength not reported", and the total leaves the carrier out.

Standalone 5G (5G SA) always has a 5G serving cell. The "Modem" line shows the network type Android reports. It can say 5G NSA as soon as the 4G cell can add a 5G carrier.

**Some modems list cells that don't exist.** Samsung modems, including those in Pixel 6 to 10, list 2G and 3G cells as 4G neighbors, and also neighbors that aren't there at all. Spectre leaves out 4G neighbors without a plausible RSRQ or channel and, on the serving cell's channel, all with an RSRQ of -17 dB or lower. That also hides a few weak cells that are real, but the total hardly changes, because only the strongest cell on each channel counts.

## Wi-Fi scans

Android lets each foreground app start four Wi-Fi scans every two minutes, including apps with a foreground service like Spectre's monitor. Spectre therefore scans every 31 seconds, or every 5 seconds if you turn the throttling off in the developer options. A scan that falls due while the phone sleeps starts when it wakes. Spectre also uses the results of scans that the system starts, so the list keeps changing even when its own scans are throttled.

## Bluetooth devices

Spectre hears Bluetooth LE advertisements and nothing else. Earbuds, watches, and other accessories often stop advertising while they are connected, and Bluetooth Classic is never heard. The devices you are using can therefore be missing from the list and from the total.

## Distance

Android gives no distance to most emitters. Spectre measures it where that's possible, and estimates it from the signal strength otherwise.

**Measured Wi-Fi distances** need an access point and a phone that support ranging (Wi-Fi FTM). They're usually within 2 m, or 4 m through walls.

**Estimated distances** come in steps such as ~5 m and ~10 m. Indoors, the real distance to an access point is between half and double the estimate about two times in three. A Bluetooth estimate is typically off by a factor of 2 to 3 and sometimes far more, because walls, bodies, and the way a device is held shift the signal by 10 to 20 dB. It starts from the signal strength at 1 m that iBeacons send, or from -59 dBm for every other device. The TX power that many devices advertise isn't used, because it doesn't predict what arrives. Bluetooth distances read "Pending" until three packets have arrived.

**The distance to a cell** comes from the timing advance of the serving 4G or 2G cell. It counts in steps of 78 m on 4G, 150 m on phones with a Qualcomm modem, and 550 m on 2G. Reflections add to it, so 4G distances are good to about 250 m. Samsung modems, including those in Pixel 6 to 10, rarely update it while connected, so it can lag as you move. There is no 5G distance, because some modems mix absolute values with adjustments.

## Satellites

The range rate is the chip's Doppler measurement minus the drift of the phone's own clock, usually good to 1 or 2 m/s. Android doesn't require it for SBAS satellites, so those can show "Not measured". Some phones never report whether they hold ephemeris or almanac data, even for satellites in the fix.
