package dev.thomasbuilds.spectre.bluetooth

import kotlin.math.pow

// The advertised TX power can't replace this default, because what arrives at 1 m is anywhere from 56 to 78 dB below it.
private const val DEFAULT_RSSI_AT_ONE_METER_DBM = -59
private const val PATH_LOSS_EXPONENT = 2.5

internal fun estimatedDistanceMeters(
  rssi: Double,
  rssiAtOneMeterDbm: Int?
): Double = 10.0.pow(((rssiAtOneMeterDbm ?: DEFAULT_RSSI_AT_ONE_METER_DBM) - rssi) / (10 * PATH_LOSS_EXPONENT))
