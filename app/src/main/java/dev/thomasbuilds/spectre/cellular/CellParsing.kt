package dev.thomasbuilds.spectre.cellular

import android.os.Build
import android.telephony.CellIdentityNr
import android.telephony.CellIdentityWcdma
import android.telephony.CellInfo
import android.telephony.CellInfoGsm
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.CellInfoWcdma
import android.telephony.CellSignalStrengthLte
import android.telephony.CellSignalStrengthNr
import android.telephony.SignalStrength
import kotlin.math.log10
import kotlin.math.roundToInt

private const val RSRP_CEILING_DBM = -44
private const val NR_SS_RSRP_TO_CARRIER_DB = 30
private const val WCDMA_RSCP_TO_CARRIER_DB = 10
private const val WCDMA_EC_NO_FLOOR_DB = -24
private const val WCDMA_NEIGHBOR_FLOOR_DBM = -115
private const val WCDMA_RSCP_ASU_OFFSET_DB = 120
private const val UNKNOWN_BANDWIDTH_RESOURCE_BLOCKS = 75
private const val CSQ_CEILING_DBM = -51
private const val CSQ_FLOOR_DBM = -113
private const val GSM_TA_STEP_M = 553.46
private val GSM_TA_RANGE = 1..219
private val CSQ_MEASURED_DBM = -111..-53
private val PLAUSIBLE_RSSI_OVER_RSRP_DB = 0..40

// Without a value, Samsung modems report 0 and MediaTek modems 1282.
private val LTE_TA_RANGE = 1..1281

// Qualcomm modems count the round trip in microseconds, the others in the 0.52 µs steps of TS 36.213.
private val LTE_TA_STEP_M = if (Build.SOC_MANUFACTURER in setOf("QTI", "Qualcomm")) 149.9 else 78.07

// Without a value, some Samsung phones report 0 and MediaTek modems the highest LTE cell ID.
private val UNKNOWN_NCIS = setOf(CellInfo.UNAVAILABLE_LONG, 0L, 268_435_455L)

// Google's Tensor chips had a Samsung modem up to the G5.
private val hasSamsungModem =
  Build.SOC_MANUFACTURER == "Samsung" || Build.SOC_MODEL in setOf("Tensor", "GS201", "Tensor G3", "Tensor G4", "Tensor G5")

/** What a subscription knows about its cells besides their list. */
internal class CellContext(
  val subId: Int,
  val simSlot: Int?,
  val isActiveDataSubscription: Boolean,
  signalStrength: SignalStrength?
) {
  val lteStrength: CellSignalStrengthLte? =
    signalStrength?.getCellSignalStrengths(CellSignalStrengthLte::class.java)?.firstOrNull { it.rsrp.isMeasuredRsrp() }
}

internal fun CellInfo.identityKey(subId: Int): String? =
  when (this) {
    is CellInfoNr -> identity.run { "NR-${pci.known()}@${nrarfcn.known()}" }
    is CellInfoLte -> cellIdentity.run { "LTE-${pci.known()}@${earfcn.known()}" }
    is CellInfoWcdma -> cellIdentity.run { "WCDMA-${psc.known()}@${uarfcn.known()}" }
    is CellInfoGsm -> cellIdentity.run { "GSM-${bsic.known() ?: "?"}@${arfcn.known()}" }
    else -> null
  }?.let { "$subId:$it" }

internal fun CellInfo.toCellSignal(context: CellContext): CellSignal? {
  val key = identityKey(context.subId) ?: return null
  // Tensor sometimes lists the serving cell without its strength, which SignalStrength still has.
  val reading =
    when (this) {
      is CellInfoNr -> nrReading()
      is CellInfoLte -> lteReading(context.lteStrength.takeIf { isRegistered })
      is CellInfoWcdma -> wcdmaReading()
      is CellInfoGsm -> gsmReading()
      else -> null
    } ?: return null
  return CellSignal(
    key = key,
    role = role(),
    isConnected = isRegistered && context.isActiveDataSubscription,
    operator = cellIdentity.operatorAlphaLong?.toString()?.takeIf { it.isNotBlank() },
    simSlot = context.simSlot,
    reading = reading
  )
}

internal fun CellInfo.role(): CellRole =
  when {
    isRegistered || cellConnectionStatus == CellInfo.CONNECTION_PRIMARY_SERVING -> CellRole.SERVING
    cellConnectionStatus == CellInfo.CONNECTION_SECONDARY_SERVING -> CellRole.SECONDARY_SERVING
    else -> CellRole.NEIGHBOR
  }

private fun CellInfoNr.nrReading(): CellReading? {
  val strength = cellSignalStrength as CellSignalStrengthNr
  if (identity.isPlaceholder || !strength.ssRsrp.isMeasuredRsrp()) return null
  val arfcn = identity.nrarfcn.knownChannel()
  return CellReading(
    type = CellNetworkType.NR,
    exposureDbm = strength.ssRsrp + NR_SS_RSRP_TO_CARRIER_DB,
    metrics =
      metricsOf(
        CellMetric.SS_RSRP to strength.ssRsrp,
        CellMetric.SS_RSRQ to strength.ssRsrq.known(),
        CellMetric.SS_SINR to strength.ssSinr.known(),
        CellMetric.CSI_RSRP to strength.csiRsrp.takeIf { it.isMeasuredRsrp() }
      ),
    mcc = identity.mccString,
    mnc = identity.mncString,
    cellId = identity.nci.takeIf { it !in UNKNOWN_NCIS },
    physicalId = identity.pci.known(),
    areaCode = identity.tac.known(),
    arfcn = arfcn,
    downlinkMhz = arfcn?.let(::nrArfcnToMhz),
    bands = identity.bands.toList()
  )
}

private fun CellInfoLte.lteReading(connectionStrength: CellSignalStrengthLte?): CellReading? {
  val identity = cellIdentity
  val reported = cellSignalStrength
  val strength = reported.takeIf { it.rsrp.isMeasuredRsrp() } ?: connectionStrength ?: return null
  val rsrq = strength.rsrq.known()
  if (!isRegistered && isOtherRadioListedAsLte(rsrq, identity.earfcn)) return null
  val arfcn = identity.earfcn.knownChannel()
  val bandwidthKhz = identity.bandwidth.known()?.takeIf { it > 0 }
  val timingAdvance = reported.timingAdvance.takeIf { isRegistered && it in LTE_TA_RANGE }
  return CellReading(
    type = CellNetworkType.LTE,
    exposureDbm = lteCarrierRssiDbm(strength.rsrp, rsrq, strength.rssi.known(), bandwidthKhz),
    metrics =
      metricsOf(
        CellMetric.RSRP to strength.rsrp,
        CellMetric.RSRQ to rsrq,
        CellMetric.SNR to strength.rssnr.known(),
        CellMetric.CQI to strength.cqi.known()
      ),
    mcc = identity.mccString,
    mnc = identity.mncString,
    cellId = identity.ci.known()?.toLong(),
    physicalId = identity.pci.known(),
    areaCode = identity.tac.known(),
    arfcn = arfcn,
    downlinkMhz = arfcn?.let(::earfcnToMhz),
    bandwidthKhz = bandwidthKhz,
    bands = identity.bands.toList(),
    timingAdvance = timingAdvance,
    distanceMeters = timingAdvance?.let { it * LTE_TA_STEP_M }
  )
}

private fun CellInfoWcdma.wcdmaReading(): CellReading? {
  val identity = cellIdentity
  val strength = cellSignalStrength
  if (identity.isPlaceholder) return null
  val dbm = strength.dbm.known() ?: return null
  val ecNo = strength.ecNo.known()
  // getRscp() and getRssi() are hidden, but only an RSCP has this ASU level.
  val isRscp = strength.asuLevel == dbm + WCDMA_RSCP_ASU_OFFSET_DB
  // Some modems pad the list with unmeasured neighbors at -116 dBm and an Ec/No of -24 dB.
  val isPadding = if (isRscp) dbm <= WCDMA_NEIGHBOR_FLOOR_DBM else !dbm.isMeasuredRssi()
  if (!isRegistered && (isPadding || (ecNo != null && ecNo <= WCDMA_EC_NO_FLOOR_DB))) return null
  val arfcn = identity.uarfcn.knownChannel()
  return CellReading(
    type = CellNetworkType.WCDMA,
    exposureDbm =
      when {
        !isRscp -> dbm
        ecNo != null -> dbm - ecNo
        else -> dbm + WCDMA_RSCP_TO_CARRIER_DB
      },
    metrics = metricsOf((if (isRscp && ecNo != null) CellMetric.RSCP else CellMetric.RSCP_OR_RSSI) to dbm, CellMetric.EC_NO to ecNo),
    mcc = identity.mccString,
    mnc = identity.mncString,
    cellId = identity.cid.known()?.toLong(),
    physicalId = identity.psc.known(),
    areaCode = identity.lac.known(),
    arfcn = arfcn,
    downlinkMhz = arfcn?.let(::uarfcnToMhz)
  )
}

private fun CellInfoGsm.gsmReading(): CellReading? {
  val identity = cellIdentity
  val strength = cellSignalStrength
  val rssi = strength.dbm.known() ?: return null
  if (!isRegistered && !rssi.isMeasuredRssi()) return null
  val arfcn = identity.arfcn.known()
  val timingAdvance = strength.timingAdvance.takeIf { isRegistered && it in GSM_TA_RANGE }
  return CellReading(
    type = CellNetworkType.GSM,
    exposureDbm = rssi,
    metrics = metricsOf(CellMetric.RX_QUAL to strength.bitErrorRate.takeIf { it in 0..7 }),
    mcc = identity.mccString,
    mnc = identity.mncString,
    cellId = identity.cid.known()?.toLong(),
    physicalId = identity.bsic.known(),
    areaCode = identity.lac.known(),
    arfcn = arfcn,
    downlinkMhz = arfcn?.let(::arfcnToMhz),
    timingAdvance = timingAdvance,
    distanceMeters = timingAdvance?.let { it * GSM_TA_STEP_M }
  )
}

// Some modems list all-zero placeholder cells during 5G NSA and network changes.
private val CellIdentityNr.isPlaceholder: Boolean get() = nrarfcn == 0 && nci == 0L && pci == 0 && tac == 0
private val CellIdentityWcdma.isPlaceholder: Boolean get() = uarfcn == 0 && cid == 0 && psc == 0 && lac == 0

// Samsung modems list 2G and 3G neighbors as LTE: RSRQ is missing or at the Ec/No floor, or the channel isn't an LTE one.
private fun isOtherRadioListedAsLte(
  rsrq: Int?,
  earfcn: Int
): Boolean = hasSamsungModem && (rsrq == null || rsrq <= WCDMA_EC_NO_FLOOR_DB || earfcnToMhz(earfcn) == null)

private val CellInfoNr.identity: CellIdentityNr get() = cellIdentity as CellIdentityNr

private fun metricsOf(vararg metrics: Pair<CellMetric, Int?>): Map<CellMetric, Int> =
  metrics.mapNotNull { (metric, value) -> value?.let { metric to it } }.toMap()

private fun Int.known(): Int? = takeIf { it != CellInfo.UNAVAILABLE }

// Some modems report channel 0 when they don't know it. Only on 2G can a cell be on it.
private fun Int.knownChannel(): Int? = known()?.takeIf { it != 0 }

// Modems fill unmeasured cells with the top of the reporting range, which is more than a receiver can take.
private fun Int.isMeasuredRsrp(): Boolean = this < RSRP_CEILING_DBM

// -113 dBm stands for anything weaker. Samsung modems fill unmeasured neighbors with the other end of the range.
private fun Int.isMeasuredRssi(): Boolean = this != CSQ_FLOOR_DBM && !(this == CSQ_CEILING_DBM && hasSamsungModem)

private fun lteCarrierRssiDbm(
  rsrp: Int,
  rsrq: Int?,
  rssi: Int?,
  bandwidthKhz: Int?
): Int {
  val resourceBlocks = bandwidthKhz?.let(::lteResourceBlocks) ?: UNKNOWN_BANDWIDTH_RESOURCE_BLOCKS
  val fullLoadDbm = rsrp + (10 * log10(12.0 * resourceBlocks)).roundToInt()
  return when {
    rsrq != null -> (rsrp + 10 * log10(resourceBlocks.toDouble()) - rsrq).roundToInt()
    rssi == null || rssi - rsrp !in PLAUSIBLE_RSSI_OVER_RSRP_DB -> fullLoadDbm
    rssi in CSQ_MEASURED_DBM -> rssi
    rssi == CSQ_CEILING_DBM -> maxOf(CSQ_CEILING_DBM, fullLoadDbm)
    else -> fullLoadDbm
  }
}

private fun lteResourceBlocks(bandwidthKhz: Int): Int? =
  when (bandwidthKhz) {
    in 1300..1500 -> 6
    in 2900..3100 -> 15
    in 4900..5100 -> 25
    in 9900..10100 -> 50
    in 14900..15100 -> 75
    in 19900..20100 -> 100
    else -> null
  }
