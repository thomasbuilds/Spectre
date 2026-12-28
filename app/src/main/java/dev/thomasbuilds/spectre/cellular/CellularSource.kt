package dev.thomasbuilds.spectre.cellular

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.telephony.CellInfo
import android.telephony.ServiceState
import android.telephony.SignalStrength
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import android.telephony.TelephonyCallback
import android.telephony.TelephonyDisplayInfo
import android.telephony.TelephonyManager
import android.util.Log
import dev.thomasbuilds.spectre.core.LOG_TAG
import dev.thomasbuilds.spectre.core.Source
import dev.thomasbuilds.spectre.core.SourceState
import dev.thomasbuilds.spectre.core.SourceStatus
import dev.thomasbuilds.spectre.core.callbackExecutor
import dev.thomasbuilds.spectre.core.elapsedRealtime
import dev.thomasbuilds.spectre.core.statusFlow
import dev.thomasbuilds.spectre.core.ticker
import dev.thomasbuilds.spectre.core.whileOk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import java.util.concurrent.Executor
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private val WARMUP = 8.seconds
private val REFRESH_INTERVAL = 5.seconds
private val EXPIRE_AFTER = 20.seconds
private val NR_OVERRIDES = setOf(TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_NSA, TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_ADVANCED)

class CellularSource(private val context: Context) {
  private val telephony: TelephonyManager? = context.getSystemService(TelephonyManager::class.java)
  private val subscriptions: SubscriptionManager? = context.getSystemService(SubscriptionManager::class.java)
  private val hasTelephony = context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)

  fun states(): Flow<SourceState<CellSignal>> = context
    .statusFlow(Source.CELLULAR.permissions, Intent.ACTION_AIRPLANE_MODE_CHANGED) { radioStatus() }
    .whileOk(Source.CELLULAR, WARMUP) { session(checkNotNull(telephony), checkNotNull(subscriptions)) }

  private fun radioStatus(): SourceStatus =
    if (telephony == null || subscriptions == null || !hasTelephony) SourceStatus.UNSUPPORTED else subscriptionStatus(telephony)

  @SuppressLint("MissingPermission")
  private fun subscriptionStatus(telephony: TelephonyManager): SourceStatus = try {
    val active = activeSubscriptions()

    when {
      active.isEmpty() -> SourceStatus.NO_SIM

      active.all {
        telephony.createForSubscriptionId(it.subscriptionId).serviceState?.state == ServiceState.STATE_POWER_OFF
      } -> SourceStatus.RADIO_OFF

      else -> SourceStatus.OK
    }
  } catch (_: UnsupportedOperationException) {
    SourceStatus.UNSUPPORTED
  }

  @SuppressLint("MissingPermission")
  private fun activeSubscriptions(): List<SubscriptionInfo> = subscriptions?.activeSubscriptionInfoList.orEmpty()

  private fun session(telephony: TelephonyManager, subscriptions: SubscriptionManager): Flow<SourceState<CellSignal>> = channelFlow {
    val executor = callbackExecutor()
    val monitors = HashMap<Int, SubscriptionMonitor>()

    fun modemLabel(): String? {
      val dataSubId = SubscriptionManager.getDefaultDataSubscriptionId()
      val displayInfo = (monitors[SubscriptionManager.getActiveDataSubscriptionId()] ?: monitors[dataSubId])?.displayInfo ?: return null
      return modemLabel(displayInfo, dataEnabled = monitors[dataSubId]?.dataEnabled != false)
    }

    fun publish() {
      val cells = monitors.values.flatMap { it.signals }
      trySend(SourceState(signals = if (monitors.size > 1) cells else cells.map { it.copy(simSlot = null) }, modemLabel = modemLabel()))
    }

    fun sync() {
      val active = activeSubscriptions().associateBy { it.subscriptionId }
      (monitors.keys - active.keys).forEach { monitors.remove(it)?.unregister() }
      (active - monitors.keys).forEach { (subId, info) ->
        val monitor = SubscriptionMonitor(info, telephony.createForSubscriptionId(subId), executor, onChange = ::publish)
        monitors[subId] = monitor
        monitor.register()
      }
    }

    launch {
      subscriptions.changes().collect {
        sync()
        publish()
      }
    }

    launch {
      sync()
      ticker(REFRESH_INTERVAL).collect { monitors.values.forEach { it.requestRefresh() } }
    }

    awaitClose { monitors.values.forEach { it.unregister() } }
  }

  @SuppressLint("MissingPermission")
  private class SubscriptionMonitor(
    info: SubscriptionInfo,
    private val telephony: TelephonyManager,
    private val executor: Executor,
    private val onChange: () -> Unit
  ) : TelephonyCallback(),
    TelephonyCallback.CellInfoListener,
    TelephonyCallback.SignalStrengthsListener,
    TelephonyCallback.DisplayInfoListener,
    TelephonyCallback.UserMobileDataStateListener {
    private class SeenCell(val signal: CellSignal, val seenAt: Duration)

    private val subId = info.subscriptionId
    private val simSlot = info.simSlotIndex + 1
    private val cells = HashMap<String, SeenCell>()
    private var signalStrength: SignalStrength? = null

    // Pixels with a Samsung modem list the 5G carrier of every NSA connection.
    private var listsNsaCarrier = IS_PIXEL_WITH_SAMSUNG_MODEM

    val signals: List<CellSignal> get() = cells.values.map { it.signal }

    var displayInfo: TelephonyDisplayInfo? = null
      private set

    var dataEnabled: Boolean? = null
      private set

    private val refreshCallback = object : TelephonyManager.CellInfoCallback() {
      override fun onCellInfo(cellInfo: List<CellInfo>) = ingest(cellInfo)

      override fun onError(errorCode: Int, detail: Throwable?) {
        Log.w(LOG_TAG, "Cell info refresh failed for subscription $subId with code $errorCode", detail)

        // Lets old cells expire.
        ingest(emptyList())
      }
    }

    fun register() = telephony.registerTelephonyCallback(executor, this)

    fun requestRefresh() {
      try {
        telephony.requestCellInfoUpdate(executor, refreshCallback)
      } catch (e: IllegalArgumentException) {
        Log.w(LOG_TAG, "Subscription $subId is gone", e)
        ingest(emptyList())
      }
    }

    fun unregister() = telephony.unregisterTelephonyCallback(this)

    override fun onCellInfoChanged(cellInfo: List<CellInfo>) = ingest(cellInfo)

    override fun onSignalStrengthsChanged(signalStrength: SignalStrength) {
      this.signalStrength = signalStrength
    }

    override fun onDisplayInfoChanged(telephonyDisplayInfo: TelephonyDisplayInfo) {
      displayInfo = telephonyDisplayInfo
      onChange()
    }

    override fun onUserMobileDataStateChanged(enabled: Boolean) {
      dataEnabled = enabled
      onChange()
    }

    private fun ingest(infos: List<CellInfo>) {
      val now = elapsedRealtime()
      val isActiveDataSubscription = subId == SubscriptionManager.getActiveDataSubscriptionId()

      // Only some modems list the 5G carrier of an NSA connection. With the others, the 5G icon is the only sign of it.
      listsNsaCarrier = listsNsaCarrier || infos.hasNsaCarrier()
      val hasUnlistedNr = !listsNsaCarrier && displayInfo?.overrideNetworkType in NR_OVERRIDES
      val subscription = SubscriptionSnapshot(subId, simSlot, isActiveDataSubscription, hasUnlistedNr, signalStrength)

      // A new listener first gets the last known list, however old.
      val latest = infos
        .filter { it.isRegistered || now - it.timestampMillis.milliseconds <= EXPIRE_AFTER }
        .toCellSignals(subscription)

      // Done on a timer, this would empty the list for a moment whenever the phone wakes up.
      cells.values.removeAll { now - it.seenAt > EXPIRE_AFTER }
      if (latest.any { it.role == CellRole.SERVING }) {
        // Modems sometimes list a serving cell without its strength.
        val listed = infos.servingKeys(subId)
        cells.values.removeAll { it.signal.role != CellRole.NEIGHBOR && it.signal.key !in listed }
      }

      // Modems leave cells they still receive out of some lists, or their strength.
      latest.filterNot { it.reading.power == null && it.key in cells }.forEach { cells[it.key] = SeenCell(it, now) }
      onChange()
    }
  }
}

/** Before Android 15, this listener can only be created on a thread with a Looper. */
private fun SubscriptionManager.changes(): Flow<Unit> = callbackFlow {
  val listener = object : SubscriptionManager.OnSubscriptionsChangedListener() {
    override fun onSubscriptionsChanged() {
      trySend(Unit)
    }
  }

  addOnSubscriptionsChangedListener(Runnable::run, listener)
  awaitClose { removeOnSubscriptionsChangedListener(listener) }
}.flowOn(Dispatchers.Main)

private fun modemLabel(info: TelephonyDisplayInfo, dataEnabled: Boolean): String {
  val network = when (info.networkType) {
    TelephonyManager.NETWORK_TYPE_NR -> nrLabel(info.overrideNetworkType)

    TelephonyManager.NETWORK_TYPE_LTE -> lteLabel(info.overrideNetworkType)

    TelephonyManager.NETWORK_TYPE_UMTS,
    TelephonyManager.NETWORK_TYPE_HSDPA,
    TelephonyManager.NETWORK_TYPE_HSUPA,
    TelephonyManager.NETWORK_TYPE_HSPA,
    TelephonyManager.NETWORK_TYPE_HSPAP -> "3G UMTS"

    TelephonyManager.NETWORK_TYPE_EDGE,
    TelephonyManager.NETWORK_TYPE_GPRS,
    TelephonyManager.NETWORK_TYPE_GSM -> "2G GSM"

    TelephonyManager.NETWORK_TYPE_UNKNOWN -> return "Not connected"

    else -> "Unknown"
  }

  return if (dataEnabled) network else "$network · data off"
}

private fun nrLabel(overrideNetworkType: Int): String =
  if (overrideNetworkType == TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_ADVANCED) "5G+ SA" else "5G SA"

private fun lteLabel(overrideNetworkType: Int): String = when (overrideNetworkType) {
  TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_ADVANCED -> "5G+ NSA (4G anchor)"
  TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_NR_NSA -> "5G NSA (4G anchor)"
  TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_LTE_ADVANCED_PRO -> "4G LTE-A Pro"
  TelephonyDisplayInfo.OVERRIDE_NETWORK_TYPE_LTE_CA -> "4G LTE-CA"
  else -> "4G LTE"
}
