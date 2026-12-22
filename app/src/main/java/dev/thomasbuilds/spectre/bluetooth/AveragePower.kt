package dev.thomasbuilds.spectre.bluetooth

import dev.thomasbuilds.spectre.core.dbmToMw
import dev.thomasbuilds.spectre.core.mwToDbm
import kotlin.math.exp

// Long enough to even out the three advertising channels, which differ by about 10 dB, and short enough to follow someone walking.
private const val AVERAGING_MS = 3_000.0

/** The mean power of the packets from the last few seconds, however many there are. */
internal class AveragePower private constructor(
  private val sumMw: Double,
  private val weight: Double
) {
  constructor(rssi: Int) : this(dbmToMw(rssi), weight = 1.0)

  val dbm: Double get() = mwToDbm(sumMw / weight)

  fun plus(
    rssi: Int,
    elapsedMs: Long
  ): AveragePower {
    val fading = exp(-elapsedMs / AVERAGING_MS)
    return AveragePower(sumMw * fading + dbmToMw(rssi), weight * fading + 1)
  }
}
