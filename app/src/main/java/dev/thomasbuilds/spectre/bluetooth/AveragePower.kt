package dev.thomasbuilds.spectre.bluetooth

import dev.thomasbuilds.spectre.core.dbmToMw
import dev.thomasbuilds.spectre.core.mwToDbm
import kotlin.math.exp
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

// Long enough to even out the three advertising channels, which differ by about 10 dB, and short enough to follow someone walking.
private val AVERAGING_TIME = 3.seconds

/** The mean power of the packets from the last few seconds, however many there are. */
internal class AveragePower private constructor(private val sumMw: Double, private val weight: Double) {
  val dbm: Double get() = mwToDbm(sumMw / weight)

  constructor(rssi: Int) : this(dbmToMw(rssi), weight = 1.0)

  fun plus(rssi: Int, elapsed: Duration): AveragePower {
    val fading = exp(-elapsed / AVERAGING_TIME)
    return AveragePower(sumMw * fading + dbmToMw(rssi), weight * fading + 1)
  }
}
