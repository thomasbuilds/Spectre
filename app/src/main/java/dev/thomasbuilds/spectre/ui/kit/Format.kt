package dev.thomasbuilds.spectre.ui.kit

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

private val SPACE_AT_NUMBER = Regex("(?<=\\d) | (?=\\d)")
private val ESTIMATE_STEPS_M = listOf(1, 2, 5, 10, 20, 50, 100, 200)

internal fun Int.counted(noun: String, plural: String = "${noun}s"): String = "$this ${if (this == 1) noun else plural}"

/** With a minus sign instead of a hyphen. */
internal fun Int.formatLevel(): String = if (this < 0) "\u2212${-this}" else "$this"

internal fun formatMeasuredDistance(meters: Double): String = if (meters < 0.5) "Under 1 m" else "${meters.roundToInt()} m"

/** Estimates are easily off by a factor of two. */
internal fun formatEstimatedRange(meters: Double): String {
  val step = ESTIMATE_STEPS_M.minBy { abs(ln(it / meters)) }
  return if (step == 1) "Under 2 m" else "About ${step / 2} to ${step * 2} m"
}

internal fun Duration.formatAge(): String = when {
  this < 1.minutes -> "$inWholeSeconds s\u00A0ago"
  this < 1.hours -> "$inWholeMinutes min\u00A0ago"
  else -> "$inWholeHours h\u00A0ago"
}

/** Keeps a number and its unit on one line. */
internal fun List<String>.joinParts(): String = joinToString(" · ") { it.replace(SPACE_AT_NUMBER, "\u00A0") }
