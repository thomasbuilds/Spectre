package dev.thomasbuilds.spectre.wifi

import android.annotation.SuppressLint
import android.content.Context
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.net.wifi.rtt.WifiRttManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import dev.thomasbuilds.spectre.core.OuiLookup
import dev.thomasbuilds.spectre.core.Source
import dev.thomasbuilds.spectre.core.SourceState
import dev.thomasbuilds.spectre.core.SourceStatus
import dev.thomasbuilds.spectre.core.callbackExecutor
import dev.thomasbuilds.spectre.core.delayRealtime
import dev.thomasbuilds.spectre.core.statusFlow
import dev.thomasbuilds.spectre.core.ticker
import dev.thomasbuilds.spectre.core.whileOk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import java.util.TreeMap

// Only a finished scan shows that nothing is there, so waiting alone never makes this source ready.
private const val WARMUP_MS = Long.MAX_VALUE
private const val FIRST_SCAN_TIMEOUT_MS = 60_000L
private const val PUBLISH_INTERVAL_MS = 5_000L

// Android lets a foreground app scan four times in two minutes.
private const val THROTTLING_WINDOW_MS = 120_000L
private const val THROTTLED_SCAN_INTERVAL_MS = THROTTLING_WINDOW_MS / 4 + 1_000L
private const val UNTHROTTLED_SCAN_INTERVAL_MS = 5_000L
private const val PLATFORM_SCAN_TIMEOUT_MS = 15_000L
private const val LONGEST_SCAN_GAP_MS = THROTTLING_WINDOW_MS + THROTTLED_SCAN_INTERVAL_MS + PLATFORM_SCAN_TIMEOUT_MS
private const val MAX_MISSED_SCANS = 2
private const val MAX_TRACKED_ACCESS_POINTS = 10_000
private const val REDACTED_BSSID = "02:00:00:00:00:00"
private val VALID_RSSI_DBM = -126..-1

class WifiSource(
  private val context: Context,
  private val oui: OuiLookup
) {
  private val wifi: WifiManager? = context.getSystemService(WifiManager::class.java)
  private val rtt: WifiRttManager? =
    context
      .getSystemService(WifiRttManager::class.java)
      ?.takeIf { context.packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI_RTT) }
  private val power = checkNotNull(context.getSystemService(PowerManager::class.java))
  private val lane = Dispatchers.IO.limitedParallelism(1)

  fun states(): Flow<SourceState<WifiSignal>> =
    flow {
      val history = History()
      emitAll(
        context
          .statusFlow(Source.WIFI.permissions, WifiManager.ACTION_WIFI_SCAN_AVAILABILITY_CHANGED) { radioStatus() }
          .whileOk(Source.WIFI, WARMUP_MS) { session(checkNotNull(wifi), history) }
      )
    }.flowOn(lane)

  private fun radioStatus(): SourceStatus =
    when {
      wifi == null -> SourceStatus.UNSUPPORTED
      !context.isScanAvailable(wifi) -> SourceStatus.RADIO_OFF
      else -> SourceStatus.OK
    }

  private class AccessPoint(
    val result: ScanResult,
    val firstSeenMs: Long
  ) {
    val capabilities = result.parseCapabilities()
    var isStale = false
  }

  private inner class History {
    val ranger = rtt?.let(::WifiRttRanger)
    private val accessPoints = LinkedHashMap<String, AccessPoint>()

    fun markAllStale() = accessPoints.values.forEach { it.isStale = true }

    /** Access points age here and not by the clock, because only a finished scan shows which are gone. */
    fun record(
      results: List<ScanResult>,
      freshSinceMs: Long
    ) {
      results.forEach { result ->
        val firstSeenMs = accessPoints.remove(result.BSSID)?.firstSeenMs ?: result.seenAtMs
        accessPoints[result.BSSID] = AccessPoint(result, firstSeenMs)
      }
      accessPoints.values.filter { it.result.seenAtMs < freshSinceMs }.forEach { it.isStale = true }
      while (accessPoints.size > MAX_TRACKED_ACCESS_POINTS) accessPoints.remove(accessPoints.keys.first())
    }

    fun signals(connected: Map<String, Int?>): List<WifiSignal> = accessPoints.values.map { it.toSignal(connected) }

    private fun AccessPoint.toSignal(connected: Map<String, Int?>): WifiSignal {
      val isConnected = result.BSSID in connected
      val liveRssi = connected[result.BSSID]
      return WifiSignal(
        bssid = result.BSSID,
        ssid = result.networkName,
        vendor = oui.vendor(result.BSSID),
        rssi = liveRssi ?: result.level,
        isRssiLive = liveRssi != null,
        measuredDistanceMeters = ranger?.distanceMeters(result.BSSID),
        band = WifiBand.of(result.frequency),
        frequencyMhz = result.frequency,
        channel = ScanResult.convertFrequencyMhzToChannelIfSupported(result.frequency).takeIf { it != ScanResult.UNSPECIFIED },
        widthMhz = result.widthMhz,
        centerFrequenciesMhz = result.centerFrequenciesMhz,
        security = capabilities.security,
        ciphers = capabilities.ciphers,
        hasWps = capabilities.hasWps,
        managementFrameProtection = capabilities.managementFrameProtection,
        isFtmResponder = result.isFtmResponder,
        isPasspoint = result.isPasspointNetwork,
        isConnected = isConnected,
        firstSeenMs = firstSeenMs,
        isStale = isStale && !isConnected
      )
    }
  }

  @SuppressLint("MissingPermission")
  private fun session(
    wifi: WifiManager,
    history: History
  ): Flow<SourceState<WifiSignal>> =
    channelFlow {
      val executor = callbackExecutor()
      val ranger = history.ranger
      var hasScanned = false
      var lastScanUptimeMs = SystemClock.uptimeMillis()
      var ranging: Job? = null

      // What was heard before Wi-Fi or location was off only counts if Android still returns it.
      history.markAllStale()

      fun publish() {
        val signals = history.signals(wifi.connectedLinks(withLiveRssi = power.isInteractive))
        val isReady = hasScanned || signals.any { !it.isStale }
        val longestWaitMs = if (isReady) LONGEST_SCAN_GAP_MS else FIRST_SCAN_TIMEOUT_MS
        val areScansStuck = SystemClock.uptimeMillis() - lastScanUptimeMs > longestWaitMs
        // Neither sleep nor Doze counts, because Android doesn't scan then.
        if (!areScansStuck && power.isDeviceIdleMode) lastScanUptimeMs = SystemClock.uptimeMillis()
        trySend(
          if (areScansStuck) {
            SourceState(status = SourceStatus.FAILED, ready = true)
          } else {
            SourceState(ready = isReady, signals = signals, isThrottled = wifi.isScanThrottleEnabled)
          }
        )
      }

      fun ingest() {
        val freshSinceMs = SystemClock.elapsedRealtime() - MAX_MISSED_SCANS * wifi.scanIntervalMs - PLATFORM_SCAN_TIMEOUT_MS
        // Android returns its last full scan, however old it is.
        val results = wifi.scanResults.filter { it.BSSID != null && it.level in VALID_RSSI_DBM }
        history.record(results, freshSinceMs)
        if (ranger != null && ranging?.isActive != true) {
          ranging =
            launch {
              if (ranger.range(results, freshSinceMs, executor)) publish()
            }
        }
      }

      val callback =
        object : WifiManager.ScanResultsCallback() {
          override fun onScanResultsAvailable() {
            hasScanned = true
            lastScanUptimeMs = SystemClock.uptimeMillis()
            ingest()
            publish()
          }
        }
      try {
        wifi.registerScanResultsCallback(executor, callback)
        ingest()
        launch { ticker(PUBLISH_INTERVAL_MS).collect { publish() } }
        launch {
          while (true) {
            @Suppress("DEPRECATION")
            wifi.startScan()
            delayRealtime(wifi.scanIntervalMs)
          }
        }
        awaitClose()
      } finally {
        wifi.unregisterScanResultsCallback(callback)
      }
    }
}

// The broadcast is sticky, but missing until Wi-Fi first starts after a reboot.
private fun Context.isScanAvailable(wifi: WifiManager): Boolean =
  registerReceiver(null, IntentFilter(WifiManager.ACTION_WIFI_SCAN_AVAILABILITY_CHANGED))
    ?.getBooleanExtra(WifiManager.EXTRA_SCAN_AVAILABLE, false)
    ?: wifi.isWifiEnabled

private val WifiManager.scanIntervalMs: Long
  get() = if (isScanThrottleEnabled) THROTTLED_SCAN_INTERVAL_MS else UNTHROTTLED_SCAN_INTERVAL_MS

/**
 * The BSSIDs this phone is connected to, several on Wi-Fi 7, with their RSSI. Android only updates it while the screen
 * is on, so it's null otherwise.
 */
@Suppress("DEPRECATION")
private fun WifiManager.connectedLinks(withLiveRssi: Boolean): Map<String, Int?> {
  val info = connectionInfo ?: return emptyMap()

  fun Int.live(): Int? = takeIf { withLiveRssi && it in VALID_RSSI_DBM }

  val links =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      info.associatedMloLinks.mapNotNull { link -> link.apMacAddress?.let { it.toString() to link.rssi.live() } }
    } else {
      emptyList()
    }
  val connected = links.ifEmpty { listOfNotNull(info.bssid?.takeIf { it != REDACTED_BSSID }?.let { it to info.rssi.live() }) }
  return connected.toMap(TreeMap(String.CASE_INSENSITIVE_ORDER))
}

private val ScanResult.seenAtMs: Long get() = timestamp / 1_000

// Android 13+ calls every name that isn't UTF-8 unknown. WifiSsid gives its bytes in hex.
private val ScanResult.networkName: String?
  get() {
    @Suppress("DEPRECATION")
    val name = SSID?.takeIf { it.isNotBlank() }
    return if (name == WifiManager.UNKNOWN_SSID && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) wifiSsid?.toString() else name
  }

private val ScanResult.widthMhz: Int
  get() =
    when (channelWidth) {
      ScanResult.CHANNEL_WIDTH_40MHZ -> 40
      ScanResult.CHANNEL_WIDTH_80MHZ -> 80
      ScanResult.CHANNEL_WIDTH_160MHZ, ScanResult.CHANNEL_WIDTH_80MHZ_PLUS_MHZ -> 160
      ScanResult.CHANNEL_WIDTH_320MHZ -> 320
      else -> 20
    }

// At 160 and 320 MHz centerFreq0 is only the middle of the primary half, whatever the ScanResult documentation says.
private val ScanResult.centerFrequenciesMhz: List<Int>
  get() =
    when (channelWidth) {
      ScanResult.CHANNEL_WIDTH_80MHZ_PLUS_MHZ -> listOf(centerFreq0, centerFreq1)
      ScanResult.CHANNEL_WIDTH_160MHZ, ScanResult.CHANNEL_WIDTH_320MHZ -> listOf(if (centerFreq1 > 0) centerFreq1 else centerFreq0)
      else -> listOf(centerFreq0)
    }.filter { it > 0 && it != frequency }
