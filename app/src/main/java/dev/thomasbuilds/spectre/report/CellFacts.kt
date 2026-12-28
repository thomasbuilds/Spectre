package dev.thomasbuilds.spectre.report

import android.annotation.SuppressLint
import android.content.Context
import android.telephony.CellIdentityGsm
import android.telephony.CellIdentityLte
import android.telephony.CellIdentityNr
import android.telephony.CellIdentityWcdma
import android.telephony.CellInfo
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import dev.thomasbuilds.spectre.cellular.CellSignal
import dev.thomasbuilds.spectre.core.elapsedRealtime
import kotlin.time.Duration.Companion.milliseconds

private val UNKNOWN_VALUE = Regex("\\w+ ?= ?${CellInfo.UNAVAILABLE} ?")

/** Public databases know where a cell is. Numbers still show which cells share an ID. */
internal class CellIds {
  private val numbers = HashMap<Pair<String, Long>, Int>()

  fun masked(physicalId: Int?, cellId: Long?, areaCode: Int?): String =
    "PCI ${masked("PCI", physicalId?.toLong())}, cell ${masked("cell", cellId)}, area ${masked("area", areaCode?.toLong())}"

  private fun masked(kind: String, id: Long?): String = when (id) {
    null, CellInfo.UNAVAILABLE.toLong(), CellInfo.UNAVAILABLE_LONG -> "?"

    // Modems report these when they don't know the ID.
    0L, 268_435_455L -> "$id"

    else -> "#${numbers.getOrPut(kind to id) { numbers.size + 1 }}"
  }
}

/** The cells of all SIMs. */
@SuppressLint("MissingPermission")
internal fun Context.androidCells(ids: CellIds): List<String> =
  checkNotNull(getSystemService(TelephonyManager::class.java)).allCellInfo.orEmpty().map { it.facts(ids) }

@SuppressLint("MissingPermission")
internal fun Context.signalStrengths(): List<String> {
  val telephony = checkNotNull(getSystemService(TelephonyManager::class.java))
  val sims = checkNotNull(getSystemService(SubscriptionManager::class.java)).activeSubscriptionInfoList.orEmpty()

  return sims.map { sim ->
    val modem = telephony.createForSubscriptionId(sim.subscriptionId)
    val strength = modem.signalStrength?.run { "${age(timestampMillis)}: ${known(cellSignalStrengths)}" }
    "SIM ${sim.simSlotIndex + 1}, network type ${modem.dataNetworkType}, $strength"
  }
}

private fun CellInfo.facts(ids: CellIds): String {
  val identity = when (val cell = cellIdentity) {
    is CellIdentityNr ->
      "NR channel ${cell.nrarfcn}, bands ${cell.bands.toList()}, ${ids.masked(cell.pci, cell.nci, cell.tac)}"

    is CellIdentityLte ->
      "LTE channel ${cell.earfcn}, bands ${cell.bands.toList()}, ${cell.bandwidth} kHz, ${ids.masked(cell.pci, cell.ci.toLong(), cell.tac)}"

    is CellIdentityWcdma -> "WCDMA channel ${cell.uarfcn}, ${ids.masked(cell.psc, cell.cid.toLong(), cell.lac)}"

    is CellIdentityGsm -> "GSM channel ${cell.arfcn}, ${ids.masked(cell.bsic, cell.cid.toLong(), cell.lac)}"

    else -> cell.javaClass.simpleName
  }

  return "$identity, registered $isRegistered, connection $cellConnectionStatus, ${age(timestampMillis)}: ${known(cellSignalStrength)}"
}

internal fun CellSignal.facts(ids: CellIds): String = reading.run {
  "$type channel $arfcn, bands $bands, $bandwidthKhz kHz, ${ids.masked(physicalId, cellId, areaCode)}, " +
    "$role, connected $isConnected, SIM $simSlot, timing advance $timingAdvance: $metrics, $power"
}

private fun known(values: Any): String = "$values".replace(UNKNOWN_VALUE, "")

private fun age(timestampMillis: Long): String = "${(elapsedRealtime() - timestampMillis.milliseconds).inWholeSeconds} s old"
