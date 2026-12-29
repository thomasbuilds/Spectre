package dev.thomasbuilds.spectre.ui.list

import androidx.compose.runtime.Immutable
import dev.thomasbuilds.spectre.core.Trace
import dev.thomasbuilds.spectre.ui.kit.HelpText

private const val CROWDED_ABOVE = 20
private const val STAYS_CROWDED_ABOVE = 12

/** What a list shows of a signal, whatever its source. A row can stand for several [signals] and then opens the first. */
@Immutable
internal data class SignalRow(
  val key: String,
  val title: String,
  val subtitle: String,
  val level: Int?,
  val signals: List<String> = listOf(key),
  val isInUse: Boolean = false,
  val isStale: Boolean = false
)

@Immutable
internal data class SignalGroup(val title: String, val rows: List<SignalRow>) {
  val liveCount: Int get() = rows.count { !it.isStale }
}

internal data class ListNote(val text: String, val help: HelpText)

/** Everything beyond [groups] is split by distance into [ranges]. In a crowded place, only one of them is shown at a time. */
@Immutable
internal data class SignalList(
  val count: Int,
  val groups: List<SignalGroup>,
  val ranges: List<SignalGroup> = emptyList(),
  val detected: Int = count,
  val note: ListNote? = null,
  val isCrowded: Boolean = false
) {
  val isEmpty: Boolean get() = groups.isEmpty() && ranges.isEmpty()
  val nearestRange: SignalGroup get() = ranges.first { it.rows.isNotEmpty() }

  /** The limits differ, so that the list doesn't switch back and forth. */
  fun crowdedAfter(previous: SignalList?): SignalList =
    copy(isCrowded = ranges.sumOf { it.rows.size } > if (previous?.isCrowded == true) STAYS_CROWDED_ABOVE else CROWDED_ABOVE)
}

internal data class Fact(val label: String, val value: String)

internal data class FactGroup(val title: String, val facts: List<Fact>)

@Immutable
internal data class SignalDetail(
  val title: String,
  val subtitle: String = "",
  val level: Int? = null,
  val note: String? = null,
  val facts: List<FactGroup> = emptyList(),
  val related: SignalGroup? = null,
  val trace: Trace = Trace(),
  val isGone: Boolean = false
)

/** Leaves out empty groups. */
internal fun groupsOf(vararg groups: Pair<String, List<SignalRow>>): List<SignalGroup> =
  groups.filter { (_, rows) -> rows.isNotEmpty() }.map { (title, rows) -> SignalGroup(title, rows) }

/** Leaves out facts without a value. */
internal fun factsOf(title: String, vararg facts: Pair<String, Any?>): FactGroup =
  FactGroup(title, facts.mapNotNull { (label, value) -> value?.let { Fact(label, "$it") } })

/** For limits of 5 and 10: under 5 m, 5 to 10 m, and over 10 m. Empty ranges stay, so that the others keep their place. */
internal fun <T> List<T>.byDistance(limits: List<Int>, meters: (T) -> Double, row: (T) -> SignalRow): List<SignalGroup> {
  if (isEmpty()) return emptyList()
  val rows = groupBy({ signal -> limits.count { meters(signal) >= it } }, row)

  return (0..limits.size).map { range ->
    val title = when (range) {
      0 -> "Under ${limits.first()}\u00A0m"
      limits.size -> "Over ${limits.last()}\u00A0m"
      else -> "${limits[range - 1]} to ${limits[range]}\u00A0m"
    }

    SignalGroup(title, rows[range].orEmpty())
  }
}
