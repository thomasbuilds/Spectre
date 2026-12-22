package dev.thomasbuilds.spectre.core

import kotlin.math.log10
import kotlin.math.pow

private const val RSSI_SMOOTHING = 0.3

internal fun smoothRssi(
  previous: Double?,
  sample: Int
): Double = previous?.let { it + RSSI_SMOOTHING * (sample - it) } ?: sample.toDouble()

internal fun dbmToMw(dbm: Int): Double = 10.0.pow(dbm / 10.0)

internal fun mwToDbm(mw: Double): Double = 10 * log10(mw)
