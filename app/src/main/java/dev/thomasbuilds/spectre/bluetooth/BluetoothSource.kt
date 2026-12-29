package dev.thomasbuilds.spectre.bluetooth

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.media.AudioManager
import android.os.PowerManager
import dev.thomasbuilds.spectre.core.OuiLookup
import dev.thomasbuilds.spectre.core.Source
import dev.thomasbuilds.spectre.core.SourceState
import dev.thomasbuilds.spectre.core.SourceStatus
import dev.thomasbuilds.spectre.core.callbackExecutor
import dev.thomasbuilds.spectre.core.delayRealtime
import dev.thomasbuilds.spectre.core.elapsedRealtime
import dev.thomasbuilds.spectre.core.hasPermission
import dev.thomasbuilds.spectre.core.statusFlow
import dev.thomasbuilds.spectre.core.ticker
import dev.thomasbuilds.spectre.core.whileOk
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private val WARMUP = 6.seconds
private val PUBLISH_INTERVAL = 5.seconds
private val ARRIVAL_PUBLISH_SPACING = 250.milliseconds
private val WATCHDOG_INTERVAL = 3.seconds

// Android silently ignores a sixth scan start within 30 seconds.
private val STALL_TIMEOUT = 6.seconds

private val FIRST_RESULT_TIMEOUT = 30.seconds

// After 10 minutes (30 before Android 14), a scan only gets what other apps' scans find.
private val MAX_SCAN_AGE = 9.minutes

private val STALE_AFTER = 30.seconds

// As rare as Android's own searches while no one waits for one.
private val CLASSIC_SEARCH_INTERVAL = 5.minutes

// After a search that ended early.
private val CLASSIC_RETRY_INTERVAL = 1.minutes

// By then, nearly every device has answered.
private val CLASSIC_SEARCH_MIN_LENGTH = 8.seconds

private val CLASSIC_SEARCH_TIMEOUT = 1.minutes
private val CLASSIC_STALE_AFTER = CLASSIC_SEARCH_INTERVAL + 1.minutes
private val CLASSIC_WAIT_INTERVAL = 10.seconds
private val SCAN_PERMISSIONS = Source.BLUETOOTH.permissions - Manifest.permission.BLUETOOTH_CONNECT

/** What the screens do with Bluetooth. [inspected] is the address of the device that Spectre itself connected to last. */
data class BluetoothUse(val searchesClassic: Boolean = false, val inspected: String? = null)

class BluetoothSource(private val context: Context, private val oui: OuiLookup, private val use: StateFlow<BluetoothUse>) {
  private val manager: BluetoothManager? = context.getSystemService(BluetoothManager::class.java)
  private val adapter: BluetoothAdapter? = manager?.adapter
  private val power = checkNotNull(context.getSystemService(PowerManager::class.java))
  private val audio = checkNotNull(context.getSystemService(AudioManager::class.java))
  private val hasConnectPermission: Boolean get() = context.hasPermission(Manifest.permission.BLUETOOTH_CONNECT)
  private var nextSearchAt = -Duration.INFINITE

  fun states(): Flow<SourceState<BluetoothSignal>> = flow {
    val history = BluetoothHistory(context, oui)

    manager?.let { ConnectedDevices(context, it) }.use { connections ->
      emitAll(
        context
          .statusFlow(SCAN_PERMISSIONS, BluetoothAdapter.ACTION_STATE_CHANGED) { radioStatus() }
          .whileOk(Source.BLUETOOTH, WARMUP) {
            session(checkNotNull(manager), history, checkNotNull(connections), okSince = elapsedRealtime())
          }
      )
    }
  }

  private fun radioStatus(): SourceStatus = when {
    adapter == null -> SourceStatus.UNSUPPORTED
    !adapter.isEnabled -> SourceStatus.RADIO_OFF
    else -> SourceStatus.OK
  }

  @SuppressLint("MissingPermission")
  private fun session(
    manager: BluetoothManager,
    history: BluetoothHistory,
    connections: ConnectedDevices,
    okSince: Duration
  ): Flow<SourceState<BluetoothSignal>> = channelFlow {
    val adapter = manager.adapter
    val scanner = checkNotNull(adapter.bluetoothLeScanner)
    val settings = scanSettings(adapter)
    val executor = callbackExecutor()
    val arrivals = Channel<Unit>(Channel.CONFLATED)
    var connected = connections.current(use.value.inspected)
    var startedAt = Duration.ZERO
    var lastResultAt: Duration? = null

    fun freshSince(): FreshSince {
      val now = elapsedRealtime()

      return FreshSince(
        heard = maxOf(now - STALE_AFTER, okSince),
        answered = maxOf(now - CLASSIC_STALE_AFTER, history.lastSearchAt)
      )
    }

    val callback = object : ScanCallback() {
      override fun onScanResult(callbackType: Int, result: ScanResult) {
        executor.execute {
          val isFirstResult = lastResultAt == null
          lastResultAt = elapsedRealtime()
          if (history.record(result, freshSince()) || isFirstResult) arrivals.trySend(Unit)
        }
      }

      override fun onScanFailed(errorCode: Int) {
        close(IOException("Scan failed with error $errorCode"))
      }
    }

    fun start() {
      scanner.stopScan(callback)
      scanner.startScan(null, settings, callback)
      startedAt = elapsedRealtime()
      lastResultAt = null
    }

    fun publish() {
      trySend(SourceState(signals = history.signals(adapter.bondedAddresses(), connected, freshSince())))
    }

    start()

    // The first tick is skipped, because devices from before a failure would make a scan that keeps failing look ready.
    launch {
      ticker(PUBLISH_INTERVAL).drop(1).collect {
        connected = connections.current(use.value.inspected)
        publish()
      }
    }

    launch {
      while (true) {
        arrivals.receive()
        publish()
        delay(ARRIVAL_PUBLISH_SPACING)
      }
    }

    launch {
      ticker(WATCHDOG_INTERVAL).collect {
        val now = elapsedRealtime()
        val age = now - startedAt
        val isSilent = lastResultAt?.let { now - it >= STALL_TIMEOUT } ?: (age >= FIRST_RESULT_TIMEOUT)

        // Android pauses the scan while the screen is off.
        if (power.isInteractive && (isSilent || age >= MAX_SCAN_AGE)) start()
      }
    }

    launch {
      use.map { it.searchesClassic }.distinctUntilChanged().collectLatest { isWanted ->
        while (isWanted) searchClassic(adapter, history, onAnswer = { arrivals.trySend(Unit) })
      }
    }

    awaitClose {
      try {
        scanner.stopScan(callback)
      } catch (_: IllegalStateException) {
        // Android 12 to 16 throw once Bluetooth is off.
      }
    }
  }

  /** A search slows down connected devices, so it's rare and waits while one of them plays audio. */
  private suspend fun searchClassic(adapter: BluetoothAdapter, history: BluetoothHistory, onAnswer: () -> Unit) {
    delayRealtime(nextSearchAt - elapsedRealtime())
    while (!hasConnectPermission || audio.isPlayingOverBluetooth) delay(CLASSIC_WAIT_INTERVAL)
    val startedAt = elapsedRealtime()

    // Holds also if the list closes meanwhile.
    nextSearchAt = startedAt + CLASSIC_RETRY_INTERVAL
    val hasEnded = withTimeoutOrNull(CLASSIC_SEARCH_TIMEOUT) {
      context.classicAnswers(adapter).collect {
        history.record(it)
        onAnswer()
      }
    } != null

    // Another app or a pairing can end a search early.
    if (elapsedRealtime() - startedAt < CLASSIC_SEARCH_MIN_LENGTH) return
    nextSearchAt = startedAt + CLASSIC_SEARCH_INTERVAL
    if (hasEnded) history.lastSearchAt = startedAt
  }

  private fun scanSettings(adapter: BluetoothAdapter): ScanSettings = ScanSettings
    .Builder()
    .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
    .apply {
      if (adapter.isLeExtendedAdvertisingSupported) {
        setLegacy(false)
        setPhy(ScanSettings.PHY_LE_ALL_SUPPORTED)
      }
    }.build()

  @SuppressLint("MissingPermission")
  private fun BluetoothAdapter.bondedAddresses(): Set<String> =
    if (hasConnectPermission) bondedDevices.orEmpty().mapTo(HashSet()) { it.address } else emptySet()
}
