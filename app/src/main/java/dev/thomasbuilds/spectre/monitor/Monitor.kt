package dev.thomasbuilds.spectre.monitor

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import dev.thomasbuilds.spectre.bluetooth.BluetoothSource
import dev.thomasbuilds.spectre.bluetooth.BluetoothUse
import dev.thomasbuilds.spectre.cellular.CellularSource
import dev.thomasbuilds.spectre.core.OuiLookup
import dev.thomasbuilds.spectre.core.STOP_TIMEOUT
import dev.thomasbuilds.spectre.core.Signal
import dev.thomasbuilds.spectre.core.SourceState
import dev.thomasbuilds.spectre.core.Trace
import dev.thomasbuilds.spectre.core.elapsedRealtime
import dev.thomasbuilds.spectre.gnss.GnssSource
import dev.thomasbuilds.spectre.wifi.WifiSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.runningReduce
import kotlinx.coroutines.flow.stateIn
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private const val MIN_RANK_CHANGE_DB = 4
private val RANKING_TIME = 15.seconds

private enum class DataTransport { WIFI, CELLULAR }

class Monitor(context: Context, scope: CoroutineScope) {
  val bluetoothUse = MutableStateFlow(BluetoothUse())

  private val app = context.applicationContext
  private val oui = OuiLookup(app)

  val state: StateFlow<ScanState> = combine(
    CellularSource(app).states().withPast(),
    WifiSource(app, oui).states().withPast(),
    BluetoothSource(app, oui, bluetoothUse).states().withPast(),
    GnssSource(app).states().withPast(),
    app.dataTransport()
  ) { cellular, wifi, bluetooth, gnss, transport ->
    ScanState(
      cellular = if (transport == DataTransport.CELLULAR) cellular else cellular.mapSignals { it.copy(isConnected = false) },
      wifi = if (transport == DataTransport.WIFI) wifi else wifi.mapSignals { it.copy(isConnected = false) },
      bluetooth = bluetooth,
      gnss = gnss,
      exposure = exposureOf(cellular, wifi, bluetooth)
    )
  }.runningReduce { previous, latest -> latest.copy(exposure = latest.exposure.continuing(previous.exposure, elapsedRealtime())) }
    .stateIn(scope, SharingStarted.WhileSubscribed(STOP_TIMEOUT, replayExpiration = Duration.ZERO), ScanState())
}

private fun <T : Signal> Flow<SourceState<T>>.withPast(): Flow<SourceState<T>> = runningReduce { previous, latest ->
  val now = elapsedRealtime()
  val traces = latest.signals.traces(previous.traces, now)
  latest.copy(traces = traces, ranks = latest.signals.ranks(previous.ranks, traces, now))
}

/** Once a signal has no current level, its curve stops and ends a minute later. */
private fun List<Signal>.traces(previous: Map<String, Trace>, now: Duration): Map<String, Trace> = buildMap {
  for (signal in this@traces) {
    val level = signal.currentLevel
    val trace = previous[signal.key]

    if (level != null) {
      put(signal.key, (trace ?: Trace()).plus(level, now))
    } else if (trace != null && !trace.isOver(now)) {
      put(signal.key, trace)
    }
  }
}

/** Even with the noise of real phones, most updates then keep the order. A device that comes close is still on top within 20 seconds. */
private fun List<Signal>.ranks(previous: Map<String, Int>, traces: Map<String, Trace>, now: Duration): Map<String, Int> = buildMap {
  for (signal in this@ranks) {
    val level = signal.level ?: continue
    val average = if (signal.currentLevel == null) level.toDouble() else traces.getValue(signal.key).averageSince(now - RANKING_TIME)
    val rank = previous[signal.key]
    put(signal.key, if (rank != null && abs(average - rank) < MIN_RANK_CHANGE_DB) rank else average.roundToInt())
  }
}

private fun <T : Signal> SourceState<T>.mapSignals(transform: (T) -> T): SourceState<T> = copy(signals = signals.map(transform))

private fun Context.dataTransport(): Flow<DataTransport?> = callbackFlow {
  val connectivity = checkNotNull(getSystemService(ConnectivityManager::class.java))
  val callback = object : ConnectivityManager.NetworkCallback() {
    override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
      trySend(capabilities.dataTransport)
    }

    override fun onLost(network: Network) {
      trySend(null)
    }
  }

  // Without any network the callback stays silent, and combine() would emit nothing until there is one.
  trySend(connectivity.getNetworkCapabilities(connectivity.activeNetwork)?.dataTransport)
  connectivity.registerDefaultNetworkCallback(callback)
  awaitClose { connectivity.unregisterNetworkCallback(callback) }
}.distinctUntilChanged()

private val NetworkCapabilities.dataTransport: DataTransport?
  get() = when {
    hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> DataTransport.WIFI
    hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> DataTransport.CELLULAR
    else -> null
  }
