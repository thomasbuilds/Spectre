package dev.thomasbuilds.spectre.gnss

import dev.thomasbuilds.spectre.core.SourceState
import dev.thomasbuilds.spectre.ui.kit.formatLevel
import dev.thomasbuilds.spectre.ui.kit.joinParts
import dev.thomasbuilds.spectre.ui.list.Fact
import dev.thomasbuilds.spectre.ui.list.FactGroup
import dev.thomasbuilds.spectre.ui.list.SignalDetail
import dev.thomasbuilds.spectre.ui.list.SignalList
import dev.thomasbuilds.spectre.ui.list.SignalRow
import dev.thomasbuilds.spectre.ui.list.factsOf
import dev.thomasbuilds.spectre.ui.list.groupsOf
import kotlin.math.roundToInt

private const val GLONASS_FCN_SVID_OFFSET = 100
private val GLONASS_FCN_SVIDS = 93..106

internal fun gnssList(state: SourceState<GnssSignal>): SignalList {
  val (used, others) = state.strongestFirst().partition { it.isUsed }

  return SignalList(
    count = state.signals.size,
    groups = groupsOf("Used for your position" to used.map { it.row() }, "Also in view" to others.map { it.row() })
  )
}

private val GnssSignal.isUsed: Boolean get() = bands.any { it.usedInFix }

private val GnssSignal.title: String
  get() = if (constellation == Constellation.GLONASS && svid in GLONASS_FCN_SVIDS) {
    "GLONASS FCN ${(svid - GLONASS_FCN_SVID_OFFSET).formatLevel()}"
  } else {
    "${constellation.label} $svid"
  }

private fun GnssSignal.row(): SignalRow = SignalRow(
  key = key,
  title = title,
  subtitle = listOfNotNull(
    bands.mapNotNull { it.name }.joinToString(" + ").ifEmpty { null },
    elevationDeg?.roundToIntOrNull()?.let { "$it° high" }
  ).joinParts(),
  level = level
)

internal fun GnssSignal.detail(): SignalDetail = SignalDetail(
  title = title,
  subtitle = if (isUsed) "Used for your position" else "In view",
  level = level,
  facts = listOf(
    factsOf(
      "In the sky",
      "Elevation" to elevationDeg.formatAngle(),
      "Azimuth" to azimuthDeg.formatAngle(),
      "Range rate" to rangeRateMps.formatRangeRate()
    ),
    FactGroup("Bands", bands.map { it.toFact() }),
    factsOf("Orbit data", "Ephemeris data" to hasEphemeris.formatReported(), "Almanac data" to hasAlmanac.formatReported())
  )
)

private fun GnssBandReading.toFact(): Fact {
  val label = name ?: carrierMhz?.roundToIntOrNull()?.let { "$it MHz" } ?: "Unknown band"
  val fix = if (usedInFix) " · in fix" else ""
  return Fact(label, "${cn0DbHz.roundToInt()} dB-Hz$fix")
}

private fun Float?.formatAngle(): String = this?.roundToIntOrNull()?.let { "${it % 360}°" } ?: "Unknown"

private fun Float?.formatRangeRate(): String {
  val metersPerSecond = this?.roundToIntOrNull() ?: return "Not measured"

  return when {
    metersPerSecond < 0 -> "${-metersPerSecond} m/s (approaching)"
    metersPerSecond > 0 -> "$metersPerSecond m/s (receding)"
    else -> "0 m/s"
  }
}

private fun Boolean.formatReported(): String = if (this) "Yes" else "Not reported"

private fun Float.roundToIntOrNull(): Int? = if (isFinite()) roundToInt() else null
