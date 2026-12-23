package dev.thomasbuilds.spectre.cellular

import android.os.Build
import android.telephony.CellIdentity
import android.telephony.CellIdentityLte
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

private const val WCDMA_EC_NO_FLOOR_DB = -24
private const val WCDMA_NEIGHBOR_FLOOR_DBM = -115
private const val WCDMA_RSCP_ASU_OFFSET_DB = 120
private const val RSSI_CEILING_DBM = -51
private const val RSSI_FLOOR_DBM = -113
private const val GSM_TA_STEP_M = 553.46
private val GSM_TA_RANGE = 1..219
private val MEASURED_RSRP_DBM = -139..-45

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
internal class SubscriptionSnapshot(
  val subId: Int,
  val simSlot: Int?,
  val isActiveDataSubscription: Boolean,
  signalStrength: SignalStrength?
) {
  val lteStrength: CellSignalStrengthLte? =
    signalStrength?.getCellSignalStrengths(CellSignalStrengthLte::class.java)?.firstOrNull { it.rsrp.isMeasuredRsrp() }
  val nrStrength: CellSignalStrengthNr? =
    signalStrength?.getCellSignalStrengths(CellSignalStrengthNr::class.java)?.firstOrNull { it.ssRsrp.isMeasuredRsrp() }
}

internal fun List<CellInfo>.toCellSignals(subscription: SubscriptionSnapshot): List<CellSignal> {
  val lteAnchor = lteAnchor()
  val lteBandwidthsKhz = lteBandwidthsKhz()
  val signals = mapNotNull { it.toCellSignal(subscription, lteAnchor, lteBandwidthsKhz) }
  if (lteAnchor == null || subscription.nrStrength == null || signals.any { it.reading.type == CellNetworkType.NR }) return signals
  // Many modems list an NSA connection's 5G carrier without its strength, or not at all.
  val carrier = filterIsInstance<CellInfoNr>().singleOrNull { !it.identity.isPlaceholder }
  return signals +
    CellSignal(
      key = carrier?.identityKey(subscription.subId, lteAnchor) ?: "${subscription.subId}:NR-NSA",
      role = CellRole.SECONDARY_SERVING,
      isConnected = subscription.isActiveDataSubscription,
      operator = lteAnchor.operatorName,
      simSlot = subscription.simSlot,
      reading = nrReading(subscription.nrStrength, carrier?.identity, lteAnchor)
    )
}

internal fun List<CellInfo>.servingKeys(subId: Int): Set<String> {
  val lteAnchor = lteAnchor()
  return filter { it.role() != CellRole.NEIGHBOR }.mapNotNullTo(HashSet()) { it.identityKey(subId, lteAnchor) }
}

private fun List<CellInfo>.lteAnchor(): CellIdentityLte? =
  filterIsInstance<CellInfoLte>().firstOrNull { it.role() == CellRole.SERVING }?.cellIdentity

private fun CellInfo.identityKey(
  subId: Int,
  lteAnchor: CellIdentityLte?
): String? =
  when (this) {
    is CellInfoNr -> identity.run { "NR-${physicalId(lteAnchor)}@${nrarfcn.known()}" }
    is CellInfoLte -> cellIdentity.run { "LTE-${pci.known()}@${earfcn.known()}" }
    is CellInfoWcdma -> cellIdentity.run { "WCDMA-${psc.known()}@${uarfcn.known()}" }
    is CellInfoGsm -> cellIdentity.run { "GSM-${bsic.known() ?: "?"}@${arfcn.known()}" }
    else -> null
  }?.let { "$subId:$it" }

private fun CellInfo.toCellSignal(
  subscription: SubscriptionSnapshot,
  lteAnchor: CellIdentityLte?,
  lteBandwidthsKhz: Map<Int, Int>
): CellSignal? {
  val key = identityKey(subscription.subId, lteAnchor) ?: return null
  val role = role()
  val isServing = role == CellRole.SERVING
  // Tensor and some Qualcomm modems list a serving cell without its strength, which SignalStrength still has.
  val reading =
    when (this) {
      is CellInfoNr -> nrReading(subscription.nrStrength.takeIf { isServing }, lteAnchor)
      is CellInfoLte -> lteReading(subscription.lteStrength.takeIf { isServing }, lteBandwidthsKhz)
      is CellInfoWcdma -> wcdmaReading()
      is CellInfoGsm -> gsmReading()
      else -> null
    } ?: return null
  // Next to an LTE anchor a 5G cell only adds a carrier, even when the modem calls it primary.
  val isSecondary = role == CellRole.SECONDARY_SERVING || (this is CellInfoNr && lteAnchor != null && role != CellRole.NEIGHBOR)
  return CellSignal(
    key = key,
    role = if (isSecondary) CellRole.SECONDARY_SERVING else role,
    // Modems list most of the cells that a connection adds without a name and as not registered.
    isConnected = (isRegistered || isSecondary) && subscription.isActiveDataSubscription,
    operator = cellIdentity.operatorName ?: lteAnchor?.operatorName.takeIf { isSecondary },
    simSlot = subscription.simSlot,
    reading = reading
  )
}

private fun CellInfo.role(): CellRole =
  when {
    isRegistered || cellConnectionStatus == CellInfo.CONNECTION_PRIMARY_SERVING -> CellRole.SERVING

    // Except on 5G, Galaxy phones with a Samsung modem flag plain neighbors as secondary serving. Pixels with one only flag the real ones.
    this !is CellInfoNr && Build.SOC_MANUFACTURER == "Samsung" -> CellRole.NEIGHBOR

    cellConnectionStatus == CellInfo.CONNECTION_SECONDARY_SERVING -> CellRole.SECONDARY_SERVING

    else -> CellRole.NEIGHBOR
  }

private fun CellInfoNr.nrReading(
  connectionStrength: CellSignalStrengthNr?,
  lteAnchor: CellIdentityLte?
): CellReading? {
  if (identity.isPlaceholder) return null
  val reported = cellSignalStrength as CellSignalStrengthNr
  val strength = reported.takeIf { it.ssRsrp.isMeasuredRsrp() } ?: connectionStrength ?: return null
  return nrReading(strength, identity, lteAnchor)
}

private fun nrReading(
  strength: CellSignalStrengthNr,
  identity: CellIdentityNr?,
  lteAnchor: CellIdentityLte?
): CellReading {
  val ssRsrq = strength.ssRsrq.validShare()
  val arfcn = identity?.nrarfcn?.knownChannel()
  val downlinkMhz = arfcn?.let(::nrArfcnToMhz)
  val bands = identity?.bands?.toList().orEmpty()
  return CellReading(
    type = CellNetworkType.NR,
    power = nrPower(strength.ssRsrp, ssRsrq, downlinkMhz, bands),
    metrics =
      metricsOf(
        CellMetric.SS_RSRP to strength.ssRsrp,
        CellMetric.SS_RSRQ to ssRsrq,
        CellMetric.SS_SINR to strength.ssSinr.known(),
        CellMetric.CSI_RSRP to strength.csiRsrp.takeIf { it.isMeasuredRsrp() }
      ),
    mcc = identity?.mccString,
    mnc = identity?.mncString,
    // An NSA carrier comes without a cell ID or an area code. The ones that modems give are the LTE anchor's.
    cellId = identity?.nci?.takeIf { lteAnchor == null && it !in UNKNOWN_NCIS },
    physicalId = identity?.physicalId(lteAnchor),
    areaCode = identity?.tac?.known()?.takeIf { lteAnchor == null },
    arfcn = arfcn,
    downlinkMhz = downlinkMhz,
    bands = bands
  )
}

private fun CellInfoLte.lteReading(
  connectionStrength: CellSignalStrengthLte?,
  channelBandwidthsKhz: Map<Int, Int>
): CellReading? {
  val identity = cellIdentity
  val reported = cellSignalStrength
  val strength = reported.takeIf { it.rsrp.isMeasuredRsrp() } ?: connectionStrength ?: return null
  val rsrq = strength.rsrq.validShare()
  if (!isRegistered && isOtherRadioListedAsLte(rsrq, identity.earfcn)) return null
  val arfcn = identity.earfcn.knownChannel()
  val bandwidthKhz = identity.bandwidthKhz
  val timingAdvance = reported.timingAdvance.takeIf { isRegistered && it in LTE_TA_RANGE }
  return CellReading(
    type = CellNetworkType.LTE,
    power = ltePower(strength.rsrp, rsrq, bandwidthKhz ?: channelBandwidthsKhz[arfcn]),
    metrics =
      metricsOf(
        CellMetric.RSRP to strength.rsrp,
        CellMetric.RSRQ to rsrq,
        // Neighbors have neither, though some modems report 0. Tensor lists the serving cell's SNR ten times too low.
        CellMetric.SNR to (connectionStrength?.rssnr?.known() ?: reported.rssnr.known()).takeIf { isRegistered },
        CellMetric.CQI to strength.cqi.known().takeIf { isRegistered }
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
  val ecNo = strength.ecNo.validShare()
  // getRscp() and getRssi() are hidden, but only an RSCP has this ASU level.
  val isRscp = strength.asuLevel == dbm + WCDMA_RSCP_ASU_OFFSET_DB
  // Some modems pad the list with unmeasured neighbors at -116 dBm and an Ec/No of -24 dB.
  val isPadding = if (isRscp) dbm <= WCDMA_NEIGHBOR_FLOOR_DBM else !dbm.isMeasuredRssi()
  if (!isRegistered && (isPadding || (ecNo != null && ecNo <= WCDMA_EC_NO_FLOOR_DB))) return null
  val arfcn = identity.uarfcn.knownChannel()
  return CellReading(
    type = CellNetworkType.WCDMA,
    power = if (isRscp) wcdmaPower(dbm, ecNo) else rssiPower(dbm),
    metrics = metricsOf((if (isRscp) CellMetric.RSCP else CellMetric.RSSI) to dbm, CellMetric.EC_NO to ecNo),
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
    power = rssiPower(rssi),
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
private val CellIdentity.operatorName: String? get() = operatorAlphaLong?.toString()?.takeIf { it.isNotBlank() }
private val CellIdentityLte.bandwidthKhz: Int? get() = bandwidth.known()?.takeIf { it > 0 }

// Many modems copy the LTE anchor's PCI along with its area code.
private fun CellIdentityNr.physicalId(lteAnchor: CellIdentityLte?): Int? =
  pci.known()?.takeUnless { lteAnchor != null && pci == lteAnchor.pci && tac == lteAnchor.tac }

private fun List<CellInfo>.lteBandwidthsKhz(): Map<Int, Int> =
  filterIsInstance<CellInfoLte>().map { it.cellIdentity }.filter { it.bandwidthKhz != null }.associate { it.earfcn to it.bandwidth }

private fun metricsOf(vararg metrics: Pair<CellMetric, Int?>): Map<CellMetric, Int> =
  metrics.mapNotNull { (metric, value) -> value?.let { metric to it } }.toMap()

private fun Int.known(): Int? = takeIf { it != CellInfo.UNAVAILABLE }

// Some modems report channel 0 when they don't know it. Only on 2G can a cell be on it.
private fun Int.knownChannel(): Int? = known()?.takeIf { it != 0 }

// MediaTek modems fill unmeasured cells with the top of the reporting range, Samsung modems with the bottom.
private fun Int.isMeasuredRsrp(): Boolean = this in MEASURED_RSRP_DBM

// -113 dBm stands for anything weaker. Samsung modems fill unmeasured neighbors with the other end of the range.
private fun Int.isMeasuredRssi(): Boolean = this != RSSI_FLOOR_DBM && !(this == RSSI_CEILING_DBM && hasSamsungModem)

// A share of the received power is below 0 dB. Some modems report 0 when they have none.
private fun Int.validShare(): Int? = takeIf { it < 0 }
