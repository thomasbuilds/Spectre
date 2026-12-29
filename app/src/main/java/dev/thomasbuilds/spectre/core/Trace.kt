package dev.thomasbuilds.spectre.core

import androidx.compose.runtime.Immutable
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

// Just below a second, so that a value every second always counts.
private val SPACING = 900.milliseconds

/** The levels of the last minute, for a curve. */
@Immutable
class Trace(val points: List<Point> = emptyList()) {
  data class Point(val time: Duration, val level: Int)

  fun isOver(now: Duration): Boolean = since(now - SPAN).isEmpty()

  fun plus(level: Int, now: Duration): Trace {
    val last = points.lastOrNull()
    if (last != null && now - last.time < SPACING) return this
    return Trace(since(now - SPAN) + Point(now, level))
  }

  fun averageSince(start: Duration): Double = since(start).map { it.level }.average()

  private fun since(start: Duration): List<Point> = points.filter { it.time >= start }

  companion object {
    val SPAN = 1.minutes
  }
}
