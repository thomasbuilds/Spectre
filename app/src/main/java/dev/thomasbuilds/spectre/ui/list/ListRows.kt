package dev.thomasbuilds.spectre.ui.list

import dev.thomasbuilds.spectre.core.Signal

/** The [signals] a list shows, out of [detected] in all. Those in [departed] are gone and stay only while a row is open. */
data class ListRows<out T : Signal>(
  val signals: List<T>,
  val detected: Int,
  val isFiltered: Boolean = false,
  val departed: Set<String> = emptySet()
)

/** Keeps the [previous] order while a row is open, so that it doesn't move away from the finger. New signals go to the end. */
internal fun <T : Signal> ListRows<T>.heldInPlace(
  previous: ListRows<T>?,
  expandedKey: String?
): ListRows<T> {
  if (previous == null || (previous.signals + signals).none { it.key == expandedKey }) return this
  val live = signals.associateBy { it.key }
  val heldKeys = previous.signals.mapTo(LinkedHashSet()) { it.key }
  return copy(
    signals = previous.signals.map { live[it.key] ?: it } + signals.filterNot { it.key in heldKeys },
    departed = heldKeys - live.keys
  )
}
