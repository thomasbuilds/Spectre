package dev.thomasbuilds.spectre.wifi

import androidx.compose.runtime.Immutable
import dev.thomasbuilds.spectre.core.Signal
import kotlin.time.Duration

enum class WifiBand(val label: String) {
  GHZ_2_4("2.4 GHz"),
  GHZ_5("5 GHz"),
  GHZ_6("6 GHz");

  companion object {
    fun of(frequencyMhz: Int): WifiBand = when {
      frequencyMhz < 3_000 -> GHZ_2_4
      frequencyMhz < 5_925 -> GHZ_5
      else -> GHZ_6
    }
  }
}

enum class WifiSecurity(val label: String) {
  WPA3("WPA3"),
  WPA2("WPA2"),
  WPA("WPA"),
  PSK("PSK"),
  EAP("EAP"),
  OWE("OWE"),
  WAPI("WAPI"),
  WEP("WEP"),
  OPEN("Open")
}

enum class ManagementFrameProtection(val label: String) {
  REQUIRED("Required"),
  CAPABLE("Capable"),
  NONE("Not advertised")
}

@Immutable
data class WifiSignal(
  val bssid: String,
  val ssid: String?,
  val vendor: String?,
  val rssi: Int,
  val isRssiLive: Boolean,
  val measuredDistanceMeters: Double?,
  val band: WifiBand,
  val frequencyMhz: Int,
  val channel: Int?,
  val widthMhz: Int,
  val centerFrequenciesMhz: List<Int>,
  val security: Set<WifiSecurity>,
  val ciphers: List<String>,
  val hasWps: Boolean,
  val managementFrameProtection: ManagementFrameProtection,
  val isFtmResponder: Boolean,
  val isPasspoint: Boolean,
  val isConnected: Boolean,
  val firstSeenAt: Duration,
  val lastSeenAt: Duration,
  override val isStale: Boolean
) : Signal {
  override val key: String get() = bssid
  override val level: Int get() = rssi
  val displayName: String get() = ssid ?: "Hidden network"
}
