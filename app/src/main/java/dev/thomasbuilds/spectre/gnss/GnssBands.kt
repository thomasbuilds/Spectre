package dev.thomasbuilds.spectre.gnss

import kotlin.math.abs

private const val TOLERANCE_MHZ = 10.0
private val BEIDOU_2_SVIDS = 1..18
private val BEIDOU_3_SVIDS = 19..63

private class Band(
  val name: String,
  val carrierMhz: Double,
  val svids: IntRange? = null
)

private val BANDS =
  mapOf(
    Constellation.GPS to listOf(Band("L1", 1575.42), Band("L2", 1227.6), Band("L5", 1176.45)),
    Constellation.GALILEO to
      listOf(Band("E1", 1575.42), Band("E6", 1278.75), Band("E5b", 1207.14), Band("E5", 1191.795), Band("E5a", 1176.45)),
    Constellation.GLONASS to listOf(Band("L1", 1602.0), Band("L2", 1246.0), Band("L3", 1202.025)),
    Constellation.BEIDOU to
      listOf(
        Band("B1I", 1561.098),
        Band("B1C", 1575.42),
        Band("B3", 1268.52),
        Band("B2I", 1207.14, BEIDOU_2_SVIDS),
        Band("B2b", 1207.14, BEIDOU_3_SVIDS),
        Band("B2a+b", 1191.795),
        Band("B2a", 1176.45)
      ),
    Constellation.QZSS to listOf(Band("L1", 1575.42), Band("L2", 1227.6), Band("L6", 1278.75), Band("L5", 1176.45)),
    Constellation.IRNSS to listOf(Band("L1", 1575.42), Band("L5", 1176.45), Band("S", 2492.028)),
    Constellation.SBAS to listOf(Band("L1", 1575.42), Band("L5", 1176.45))
  )

internal fun bandName(
  constellation: Constellation,
  svid: Int,
  carrierMhz: Double
): String? =
  BANDS[constellation]
    ?.filter { it.svids == null || svid in it.svids }
    ?.minByOrNull { abs(carrierMhz - it.carrierMhz) }
    ?.takeIf { abs(carrierMhz - it.carrierMhz) < TOLERANCE_MHZ }
    ?.name
