package dev.thomasbuilds.spectre.cellular

import kotlin.math.log10
import kotlin.math.roundToInt

// The reference signal's share of a fully loaded cell: one of 12 equal subcarriers on 4G and 5G, usually a tenth on 3G.
private const val FULL_LOAD_RSRQ_DB = -10.8
private const val FULL_LOAD_EC_NO_DB = -10.0
private const val RESOURCE_BLOCKS_15_MHZ = 75
private const val RESOURCE_BLOCKS_90_MHZ = 245
private const val NR_FDD_BAND_IN_TDD_RANGE = 7
private val NR_TDD_RANGE_MHZ = 2300.0..5000.0

internal fun ltePowerDbm(
  rsrp: Int,
  rsrq: Int?,
  bandwidthKhz: Int?
): Int = ofdmPowerDbm(rsrp, rsrq, lteResourceBlocks(bandwidthKhz))

internal fun nrPowerDbm(
  ssRsrp: Int,
  ssRsrq: Int?,
  downlinkMhz: Double?,
  bands: List<Int>
): Int = ofdmPowerDbm(ssRsrp, ssRsrq, nrResourceBlocks(downlinkMhz, bands))

internal fun wcdmaPowerDbm(
  rscp: Int,
  ecNo: Int?
): Int = powerDbm(rscp.toDouble(), ecNo, FULL_LOAD_EC_NO_DB)

private fun ofdmPowerDbm(
  rsrp: Int,
  rsrq: Int?,
  resourceBlocks: Int
): Int = powerDbm(rsrp + 10 * log10(resourceBlocks.toDouble()), rsrq, FULL_LOAD_RSRQ_DB)

/** RSRQ and Ec/No are the reference signal's share of everything received on the channel, other cells included. */
private fun powerDbm(
  referenceDbm: Double,
  shareDb: Int?,
  fullLoadShareDb: Double
): Int = (referenceDbm - (shareDb?.toDouble() ?: fullLoadShareDb)).roundToInt()

private fun lteResourceBlocks(bandwidthKhz: Int?): Int =
  when (bandwidthKhz) {
    1_400 -> 6
    3_000 -> 15
    5_000 -> 25
    10_000 -> 50
    20_000 -> 100
    else -> RESOURCE_BLOCKS_15_MHZ
  }

// TDD carriers are the wide ones, and a carrier on an unknown channel is most likely one of them.
private fun nrResourceBlocks(
  downlinkMhz: Double?,
  bands: List<Int>
): Int {
  val isTdd = (downlinkMhz == null || downlinkMhz in NR_TDD_RANGE_MHZ) && NR_FDD_BAND_IN_TDD_RANGE !in bands
  return if (isTdd) RESOURCE_BLOCKS_90_MHZ else RESOURCE_BLOCKS_15_MHZ
}
