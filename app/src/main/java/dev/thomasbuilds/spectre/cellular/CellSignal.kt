package dev.thomasbuilds.spectre.cellular

import androidx.compose.runtime.Immutable
import dev.thomasbuilds.spectre.core.Signal

enum class CellNetworkType(
  val generation: String,
  val physicalIdName: String
) {
  NR("5G", "PCI"),
  LTE("4G", "PCI"),
  WCDMA("3G", "PSC"),
  GSM("2G", "BSIC")
}

enum class CellRole { SERVING, SECONDARY_SERVING, NEIGHBOR }

enum class CellMetric { RSRP, RSRQ, SNR, CQI, SS_RSRP, SS_RSRQ, SS_SINR, CSI_RSRP, RSCP, RSSI, EC_NO, RX_QUAL }

/** The part of a cell that every radio technology reports in its own way. */
data class CellReading(
  val type: CellNetworkType,
  val power: CellPower,
  val metrics: Map<CellMetric, Int>,
  val mcc: String?,
  val mnc: String?,
  val cellId: Long?,
  val physicalId: Int?,
  val areaCode: Int?,
  val arfcn: Int?,
  val downlinkMhz: Double?,
  val bandwidthKhz: Int? = null,
  val bands: List<Int> = emptyList(),
  val timingAdvance: Int? = null,
  val distanceMeters: Double? = null
)

@Immutable
data class CellSignal(
  override val key: String,
  val role: CellRole,
  val isConnected: Boolean,
  val operator: String?,
  val simSlot: Int?,
  val reading: CellReading
) : Signal
