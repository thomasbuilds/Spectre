package dev.thomasbuilds.spectre.wifi

import dev.thomasbuilds.spectre.core.SourceState
import dev.thomasbuilds.spectre.ui.kit.HelpText
import dev.thomasbuilds.spectre.ui.kit.counted
import dev.thomasbuilds.spectre.ui.kit.formatAge
import dev.thomasbuilds.spectre.ui.kit.formatEstimatedRange
import dev.thomasbuilds.spectre.ui.kit.formatMeasuredDistance
import dev.thomasbuilds.spectre.ui.kit.joinParts
import dev.thomasbuilds.spectre.ui.list.ListNote
import dev.thomasbuilds.spectre.ui.list.SignalDetail
import dev.thomasbuilds.spectre.ui.list.SignalGroup
import dev.thomasbuilds.spectre.ui.list.SignalList
import dev.thomasbuilds.spectre.ui.list.SignalRow
import dev.thomasbuilds.spectre.ui.list.byDistance
import dev.thomasbuilds.spectre.ui.list.factsOf
import dev.thomasbuilds.spectre.ui.list.groupsOf
import kotlin.time.Duration

private val RANGE_LIMITS_M = listOf(5, 10)

internal fun wifiList(state: SourceState<WifiSignal>, filters: WifiFilters, query: String, showStale: Boolean): SignalList {
  val isSearch = query.isNotEmpty()
  val candidates = state.strongestFirst().filter { showStale || !it.isStale }
  val shown = filters.sorted(candidates.filter { if (isSearch) it.matches(query) else filters.accepts(it) })
  val networks = shown.groupBy { it.networkKey }.map { (key, accessPoints) -> WifiNetwork(key, accessPoints, state) }
  val (yours, others) = networks.partition { it.main.isConnected }
  val (devices, rest) = others.partition { it.device != null }
  val (open, secured) = rest.partition { it.main.isOpen }

  return SignalList(
    count = shown.count { !it.isStale },
    groups = if (isSearch) {
      groupsOf("Matches" to networks.map { it.row() })
    } else {
      groupsOf(
        "Yours" to yours.map { it.row() },
        "Devices with their own Wi-Fi" to devices.map { it.row() },
        "Open, no password" to open.map { it.row() }
      )
    },
    ranges = if (isSearch) emptyList() else secured.byDistance(RANGE_LIMITS_M, { it.distanceMeters }) { it.row() },
    detected = candidates.count { !it.isStale },
    note = if (state.isThrottled) ListNote("New values only every 31 seconds", THROTTLING_HELP) else null
  )
}

// The bands of a router can differ in security. But an impostor that asks for no password gets its own row.
private val WifiSignal.networkKey: String get() = if (ssid == null) bssid else "$ssid $isOpen"

private class WifiNetwork(private val key: String, accessPoints: List<WifiSignal>, state: SourceState<WifiSignal>) {
  // The one in use, or else the strongest, comes first.
  private val accessPoints =
    accessPoints.sortedWith(compareByDescending<WifiSignal> { it.isConnected }.thenBy { it.isStale }.thenByDescending(state::rankOf))

  val main: WifiSignal = this.accessPoints.first()
  val device: String? = main.ssid?.let(::deviceNamedBy)
  val distanceMeters: Double = main.measuredDistanceMeters ?: main.estimatedDistanceMeters(state.rankOf(main) ?: main.rssi)

  fun row(): SignalRow {
    val count = accessPoints.count { it.isStale == main.isStale }

    return SignalRow(
      key = key,
      title = main.displayName,
      subtitle = listOfNotNull(
        "Connected".takeIf { main.isConnected },
        device?.let { "Name suggests $it" },
        if (count == 1) main.band.label else count.counted("access point"),
        main.vendor.takeIf { device == null && count == 1 && !main.isConnected },
        main.measuredDistanceMeters?.let(::formatMeasuredDistance)
      ).joinParts(),
      level = main.rssi,
      signals = accessPoints.map { it.key },
      isInUse = main.isConnected,
      isStale = main.isStale
    )
  }
}

private val WifiSignal.isOpen: Boolean get() = WifiSecurity.OPEN in security

private fun WifiSignal.matches(query: String): Boolean =
  listOfNotNull(displayName, vendor, bssid).any { it.contains(query, ignoreCase = true) }

internal fun WifiSignal.detail(state: SourceState<WifiSignal>, showStale: Boolean, now: Duration): SignalDetail = SignalDetail(
  title = displayName,
  subtitle = listOfNotNull(
    "Connected".takeIf { isConnected },
    band.label,
    if (isRssiLive) "Live" else "Seen ${(now - lastSeenAt).formatAge()}"
  ).joinParts(),
  level = rssi,
  note = measuredDistanceMeters?.let { "${formatMeasuredDistance(it)}, measured" } ?: formatEstimatedRange(estimatedDistanceMeters(rssi)),
  facts = listOf(
    factsOf("Access point", "SSID" to ssid, "BSSID" to bssid, "Vendor" to vendor, "Passpoint" to "Yes".takeIf { isPasspoint }),
    factsOf(
      "Security",
      "Security" to security.joinToString(" / ") { it.label }.ifEmpty { "Unknown" },
      "Cipher" to ciphers.joinToString(" / ").ifEmpty { "None" },
      "WPS" to if (hasWps) "Yes" else "No",
      "MFP (802.11w)" to managementFrameProtection.label
    ),
    factsOf(
      "Radio",
      "Frequency" to "$frequencyMhz MHz",
      "Channel" to channel,
      "Width" to "$widthMhz MHz",
      "Center" to if (centerFrequenciesMhz.isEmpty()) null else "${centerFrequenciesMhz.joinToString(" + ")} MHz",
      "FTM responder" to if (isFtmResponder) "Yes" else "No"
    )
  ),
  related = state
    .strongestFirst()
    .filter { it.networkKey == networkKey && it.bssid != bssid && (showStale || !it.isStale) }
    .sortedBy { it.isStale }
    .ifEmpty { null }
    ?.let { others -> SignalGroup("Other access points of this network", others.map { it.accessPointRow() }) }
)

private fun WifiSignal.accessPointRow(): SignalRow = SignalRow(
  key = key,
  title = listOfNotNull(band.label, channel?.let { "channel $it" }).joinToString(),
  subtitle = bssid,
  level = rssi,
  isInUse = isConnected,
  isStale = isStale
)

private val THROTTLING_HELP = HelpText(
  "Wi-Fi scan throttling",
  """Android lets a foreground app scan Wi-Fi 4 times every 2 minutes, so Spectre scans every 31 seconds. To scan every 5 seconds, enable Developer options in your phone's settings and turn off "Wi-Fi scan throttling" under Networking."""
)
