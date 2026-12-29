package dev.thomasbuilds.spectre.gnss

import androidx.compose.runtime.Immutable
import dev.thomasbuilds.spectre.core.Signal
import kotlin.math.roundToInt

enum class Constellation(val label: String) {
  GPS("GPS"),
  GLONASS("GLONASS"),
  GALILEO("Galileo"),
  BEIDOU("BeiDou"),
  QZSS("QZSS"),
  IRNSS("NavIC"),
  SBAS("SBAS"),
  UNKNOWN("Unknown")
}

data class GnssBandReading(val name: String?, val carrierMhz: Float?, val cn0DbHz: Float, val usedInFix: Boolean)

@Immutable
data class GnssSignal(
  val constellation: Constellation,
  val svid: Int,
  val cn0DbHz: Float,
  val elevationDeg: Float?,
  val azimuthDeg: Float?,
  val rangeRateMps: Float?,
  val hasEphemeris: Boolean,
  val hasAlmanac: Boolean,
  val bands: List<GnssBandReading>
) : Signal {
  override val key: String get() = "${constellation.name}-$svid"
  override val level: Int get() = cn0DbHz.roundToInt()
}
