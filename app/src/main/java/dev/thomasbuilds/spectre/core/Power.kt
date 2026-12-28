package dev.thomasbuilds.spectre.core

import kotlin.math.log10
import kotlin.math.pow

internal fun dbmToMw(dbm: Int): Double = 10.0.pow(dbm / 10.0)

internal fun mwToDbm(mw: Double): Double = 10 * log10(mw)
