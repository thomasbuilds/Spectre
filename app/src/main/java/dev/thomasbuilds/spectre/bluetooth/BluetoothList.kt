package dev.thomasbuilds.spectre.bluetooth

import dev.thomasbuilds.spectre.core.SourceState
import dev.thomasbuilds.spectre.ui.kit.counted
import dev.thomasbuilds.spectre.ui.kit.formatAge
import dev.thomasbuilds.spectre.ui.kit.formatEstimatedRange
import dev.thomasbuilds.spectre.ui.kit.formatLevel
import dev.thomasbuilds.spectre.ui.kit.joinParts
import dev.thomasbuilds.spectre.ui.list.FactGroup
import dev.thomasbuilds.spectre.ui.list.SignalDetail
import dev.thomasbuilds.spectre.ui.list.SignalList
import dev.thomasbuilds.spectre.ui.list.SignalRow
import dev.thomasbuilds.spectre.ui.list.byDistance
import dev.thomasbuilds.spectre.ui.list.factsOf
import dev.thomasbuilds.spectre.ui.list.groupsOf
import kotlin.time.Duration

private val RANGE_LIMITS_M = listOf(2, 5, 10)

internal fun bluetoothList(
  state: SourceState<BluetoothSignal>,
  filters: BluetoothFilters,
  query: String,
  showStale: Boolean,
  now: Duration
): SignalList {
  val isSearch = query.isNotEmpty()
  val candidates = state.strongestFirst().filter { showStale || !it.isStale }
  val shown = filters.sorted(candidates.filter { if (isSearch) it.matches(query) else filters.accepts(it) })
  val (yours, others) = shown.partition { it.isConnected || it.isBonded }

  fun List<BluetoothSignal>.rows(): List<SignalRow> = map { it.row(now) }

  fun BluetoothSignal.roughDistanceMeters(): Double =
    state.rankOf(this)?.let { estimatedDistanceMeters(it.toDouble(), advertisement?.ibeacon?.rssiAtOneMeterDbm) } ?: Double.MAX_VALUE

  return SignalList(
    count = shown.count { !it.isStale },
    groups = if (isSearch) groupsOf("Matches" to shown.rows()) else groupsOf("Yours" to yours.sortedByDescending { it.isConnected }.rows()),
    ranges = if (isSearch) emptyList() else others.byDistance(RANGE_LIMITS_M, { it.roughDistanceMeters() }) { it.row(now) },
    detected = candidates.count { !it.isStale }
  )
}

private fun BluetoothSignal.matches(query: String): Boolean =
  listOfNotNull(displayName, type, address).any { it.contains(query, ignoreCase = true) } || isMadeBy(query)

private val BluetoothSignal.link: String?
  get() = when {
    isConnected -> "Connected"
    isBonded -> "Paired"
    else -> null
  }

private fun BluetoothSignal.row(now: Duration): SignalRow {
  val known = listOfNotNull(
    link,
    (type ?: maker).takeIf { name != null },
    advertisement?.sharedFormat.takeIf { name != null },
    BluetoothKind.CLASSIC.label.takeIf { BluetoothKind.LOW_ENERGY !in kinds && !isConnected },
    lastSeenAt?.takeUnless { isAdvertising || isConnected }?.let { (now - it).formatAge() }
  )

  val unknown = when {
    name != null -> null
    type == null && maker == null && advertisement?.sharedFormat == null -> "Maker unknown"
    else -> "No name"
  }

  return SignalRow(
    key = key,
    title = displayName,
    subtitle = (known + listOfNotNull(unknown, address.takeLast(5).takeIf { name == null || known.isEmpty() })).joinParts(),
    level = rssi,
    isInUse = isConnected,
    isStale = isStale
  )
}

internal fun BluetoothSignal.detail(now: Duration): SignalDetail = SignalDetail(
  title = displayName,
  subtitle = listOfNotNull(
    type.takeIf { it != displayName },
    link,
    lastSeenAt?.takeIf { isAdvertising || !isConnected }?.let { "Seen ${(now - it).formatAge()}" }
  ).joinParts(),
  level = rssi,
  note = when {
    distanceMeters != null -> formatEstimatedRange(distanceMeters)
    rssi == null && isConnected -> "Android doesn't tell how strong a connected device is."
    else -> null
  },
  facts = listOfNotNull(
    factsOf(
      "Device",
      "Name" to name,
      "Kind" to kinds.sorted().joinToString(" and ") { it.label },
      "MAC" to address,
      "Address type" to advertisement?.addressType?.description,
      "Vendor" to vendor,
      "Device type" to type
    ),
    advertisement?.facts(),
    advertisement?.ibeacon?.facts()
  )
)

private fun Advertisement.facts(): FactGroup = factsOf(
  "Advertisement",
  "Connectable" to when {
    !seenConnectable -> "No"
    seenNonConnectable -> "Sometimes"
    else -> "Yes"
  },
  "Manufacturer" to manufacturers.joinToString { it.name ?: it.idHex }.ifEmpty { null },
  "Apple type" to appleTypes.joinToString().ifEmpty { null },
  "Google type" to googleType,
  "Microsoft type" to microsoftType,
  "Service UUIDs" to serviceUuids.joinToString().ifEmpty { null },
  "Service data" to if (serviceDataCount > 0) serviceDataCount.counted("entry", "entries") else null,
  "Adv TX power" to txPowerDbm?.let { "${it.formatLevel()} dBm" },
  "Primary PHY" to primaryPhy?.label,
  "Secondary PHY" to secondaryPhy?.label,
  "Adv flags" to flags?.toByte()?.toPrefixedHex()
)

private fun IBeacon.facts(): FactGroup =
  factsOf("iBeacon", "UUID" to uuid, "Major" to major, "Minor" to minor, "RSSI@1m" to rssiAtOneMeterDbm?.let { "${it.formatLevel()} dBm" })
