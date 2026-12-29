package dev.thomasbuilds.spectre.cellular

import androidx.compose.runtime.Immutable
import dev.thomasbuilds.spectre.core.Signal

enum class CellNetworkType(
  val generation: String,
  val cellIdName: String,
  val physicalIdName: String,
  val areaCodeName: String,
  val channelName: String
) {
  NR("5G", "NCI", "PCI", "TAC", "NR-ARFCN"),
  LTE("4G", "CI", "PCI", "TAC", "EARFCN"),
  WCDMA("3G", "CID", "PSC", "LAC", "UARFCN"),
  GSM("2G", "CID", "BSIC", "LAC", "ARFCN")
}

enum class CellRole(val label: String) {
  SERVING("Serving"),
  SECONDARY_SERVING("Secondary serving"),
  NEIGHBOR("Neighbor")
}

enum class CellMetric(val label: String, val unit: String? = null) {
  RSRP("RSRP", "dBm"),
  RSRQ("RSRQ", "dB"),
  SNR("SNR", "dB"),
  CQI("CQI"),
  SS_RSRP("SS-RSRP", "dBm"),
  SS_RSRQ("SS-RSRQ", "dB"),
  SS_SINR("SS-SINR", "dB"),
  CSI_RSRP("CSI-RSRP", "dBm"),
  RSCP("RSCP", "dBm"),
  RSSI("RSSI", "dBm"),
  EC_NO("Ec/No", "dB"),
  RX_QUAL("RXQUAL")
}

data class CellReading(
  val type: CellNetworkType,
  val power: CellPower?,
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
) : Signal {
  override val level: Int? get() = reading.power?.cellDbm
}
