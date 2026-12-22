package dev.thomasbuilds.spectre.gnss

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import dev.thomasbuilds.spectre.ui.list.Detail
import dev.thomasbuilds.spectre.ui.list.DetailTable
import dev.thomasbuilds.spectre.ui.list.ListRows
import dev.thomasbuilds.spectre.ui.list.SignalRowHeader
import dev.thomasbuilds.spectre.ui.list.signalList
import kotlin.math.roundToInt

private const val GLONASS_FCN_SVID_OFFSET = 100
private val GLONASS_FCN_SVIDS = 93..106

internal fun gnssRows(signals: List<GnssSignal>): ListRows<GnssSignal> = ListRows(signals.sortedByDescending { it.cn0DbHz }, signals.size)

internal fun LazyListScope.gnssList(
  rows: ListRows<GnssSignal>,
  ready: Boolean,
  expandedKey: String?,
  onToggle: (String) -> Unit
) = signalList(
  title = "GNSS Satellites",
  rows = rows,
  ready = ready,
  expandedKey = expandedKey,
  onToggle = onToggle,
  header = { GnssHeader(it) },
  details = { DetailTable(it.details()) }
)

@Composable
private fun GnssHeader(signal: GnssSignal) {
  val title =
    if (signal.constellation == Constellation.GLONASS && signal.svid in GLONASS_FCN_SVIDS) {
      "FCN ${signal.svid - GLONASS_FCN_SVID_OFFSET}"
    } else {
      "SV ${signal.svid}"
    }
  SignalRowHeader(signal.constellation.shortLabel, title, listOf("${signal.cn0DbHz.roundToInt()} dB-Hz"))
}

private fun GnssSignal.details(): List<Detail> =
  listOf(
    Detail("Constellation", constellation.label),
    Detail("Elevation", elevationDeg.formatAngle()),
    Detail("Azimuth", azimuthDeg.formatAngle()),
    Detail("Range rate", rangeRateMps.formatRangeRate()),
    Detail("Ephemeris data", hasEphemeris.formatReported()),
    Detail("Almanac data", hasAlmanac.formatReported())
  ) + bands.mapIndexed { index, band -> band.toDetail(index) }

private fun GnssBandReading.toDetail(index: Int): Detail {
  val label = name ?: carrierMhz?.roundToIntOrNull()?.let { "$it MHz" } ?: "Band ${index + 1}"
  val fix = if (usedInFix) " · in fix" else ""
  return Detail(label, "${cn0DbHz.roundToInt()} dB-Hz$fix")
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

// Android passes the chip's values on unchecked, and roundToInt() throws on NaN.
private fun Float.roundToIntOrNull(): Int? = if (isFinite()) roundToInt() else null
