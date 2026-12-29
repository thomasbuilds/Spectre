package dev.thomasbuilds.spectre.ui.kit

import androidx.annotation.DrawableRes
import dev.thomasbuilds.spectre.R
import dev.thomasbuilds.spectre.core.Source

@get:DrawableRes
internal val Source.icon: Int
  get() = when (this) {
    Source.CELLULAR -> R.drawable.ic_signal_cellular_alt
    Source.WIFI -> R.drawable.ic_wifi
    Source.BLUETOOTH -> R.drawable.ic_bluetooth
    Source.GNSS -> R.drawable.ic_satellite_alt
  }

/** What sends the signals. */
internal fun Source.noun(count: Int): String {
  val noun = when (this) {
    Source.CELLULAR -> "cell"
    Source.WIFI -> "access point"
    Source.BLUETOOTH -> "device"
    Source.GNSS -> "satellite"
  }

  return if (count == 1) noun else "${noun}s"
}

internal val Source.unit: String get() = if (this == Source.GNSS) "dB-Hz" else "dBm"

/** From 0, hardly there, to 1, right next to it. */
internal fun Source.fractionOf(level: Int): Float {
  val scale = if (this == Source.GNSS) 10..50 else -100..-35
  return ((level - scale.first).toFloat() / (scale.last - scale.first)).coerceIn(0f, 1f)
}
