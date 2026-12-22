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

/** What a cell alone delivers, and everything received on its channel. */
data class CellPower(
  val cellDbm: Int,
  val channelDbm: Int
)

internal fun ltePower(
  rsrp: Int,
  rsrq: Int?,
  bandwidthKhz: Int?
): CellPower = ofdmPower(rsrp, rsrq, lteResourceBlocks(bandwidthKhz))

internal fun nrPower(
  ssRsrp: Int,
  ssRsrq: Int?,
  downlinkMhz: Double?,
  bands: List<Int>
): CellPower = ofdmPower(ssRsrp, ssRsrq, nrResourceBlocks(downlinkMhz, bands))

internal fun wcdmaPower(
  rscp: Int,
  ecNo: Int?
): CellPower = cellPower(rscp.toDouble(), ecNo, FULL_LOAD_EC_NO_DB)

internal fun rssiPower(rssi: Int): CellPower = CellPower(cellDbm = rssi, channelDbm = rssi)

private fun ofdmPower(
  rsrp: Int,
  rsrq: Int?,
  resourceBlocks: Int
): CellPower = cellPower(rsrp + 10 * log10(resourceBlocks.toDouble()), rsrq, FULL_LOAD_RSRQ_DB)

/**
 * RSRQ and Ec/No are the reference signal's share of everything received on the channel, other cells included.
 * One cell alone delivers at most what it does at full load.
 */
private fun cellPower(
  referenceDbm: Double,
  shareDb: Int?,
  fullLoadShareDb: Double
): CellPower {
  val share = shareDb?.toDouble() ?: fullLoadShareDb
  return CellPower(
    cellDbm = (referenceDbm - maxOf(share, fullLoadShareDb)).roundToInt(),
    channelDbm = (referenceDbm - share).roundToInt()
  )
}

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
