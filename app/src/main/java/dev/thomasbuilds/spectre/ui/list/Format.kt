package dev.thomasbuilds.spectre.ui.list

import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt

private const val CLOSEST_ESTIMATE_M = 0.7
private val ESTIMATE_STEPS_M = listOf(1, 2, 5, 10, 20, 50, 100, 200)

internal fun Int.counted(
  noun: String,
  plural: String = "${noun}s"
): String = "$this ${if (this == 1) noun else plural}"

/** For a measured distance. */
internal fun formatDistance(meters: Double): String =
  when {
    meters < 0.5 -> "<1 m"
    meters < 100 -> "${meters.roundToInt()} m"
    meters < 995 -> "${(meters / 10).roundToInt() * 10} m"
    else -> "%.1f km".format(Locale.ROOT, meters / 1000)
  }

/** For a distance modeled from signal strength, which is easily off by a factor of two. */
internal fun formatEstimatedDistance(meters: Double): String =
  if (meters < CLOSEST_ESTIMATE_M) "<1 m" else "~${nearestEstimateStep(meters)} m"

/** From half to double an estimated distance. */
internal fun formatEstimatedRange(meters: Double): String {
  val step = nearestEstimateStep(meters)
  return "${step / 2} to ${step * 2} m"
}

private fun nearestEstimateStep(meters: Double): Int = ESTIMATE_STEPS_M.minBy { abs(ln(it / meters)) }
