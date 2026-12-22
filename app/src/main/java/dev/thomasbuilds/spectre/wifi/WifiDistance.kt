package dev.thomasbuilds.spectre.wifi

import kotlin.math.log10
import kotlin.math.pow

private const val ASSUMED_EIRP_DBM = 20.0

// Tuned to phone readings, not physics: phones read 10 to 25 dB below what 20 dBm predicts, and the steep exponents make up for it.
private val WifiBand.pathLossExponent: Double
  get() =
    when (this) {
      WifiBand.GHZ_2_4 -> 4.0
      WifiBand.GHZ_5 -> 4.5
      WifiBand.GHZ_6 -> 5.0
    }

internal val WifiSignal.estimatedDistanceMeters: Double
  get() {
    val freeSpaceLossAtOneMeterDb = 20 * log10(frequencyMhz.toDouble()) - 27.55
    return 10.0.pow((ASSUMED_EIRP_DBM - rssi - freeSpaceLossAtOneMeterDb) / (10 * band.pathLossExponent))
  }
