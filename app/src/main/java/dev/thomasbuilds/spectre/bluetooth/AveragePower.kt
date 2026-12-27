package dev.thomasbuilds.spectre.bluetooth

import dev.thomasbuilds.spectre.core.dbmToMw
import dev.thomasbuilds.spectre.core.mwToDbm
import kotlin.math.exp
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private val AVERAGING_TIME = 3.seconds

internal class AveragePower private constructor(private val sumMw: Double, private val weight: Double) {
  val dbm: Double get() = mwToDbm(sumMw / weight)

  constructor(rssi: Int) : this(dbmToMw(rssi), weight = 1.0)

  fun plus(rssi: Int, elapsed: Duration): AveragePower {
    val fading = exp(-elapsed / AVERAGING_TIME)
    return AveragePower(sumMw * fading + dbmToMw(rssi), weight * fading + 1)
  }
}
