package dev.thomasbuilds.spectre.monitor

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import dev.thomasbuilds.spectre.bluetooth.BluetoothSource
import dev.thomasbuilds.spectre.cellular.CellularSource
import dev.thomasbuilds.spectre.core.OuiLookup
import dev.thomasbuilds.spectre.core.STOP_TIMEOUT
import dev.thomasbuilds.spectre.core.Signal
import dev.thomasbuilds.spectre.core.SourceState
import dev.thomasbuilds.spectre.gnss.GnssSource
import dev.thomasbuilds.spectre.wifi.WifiSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlin.time.Duration

private enum class DataTransport { WIFI, CELLULAR }

class Monitor(context: Context, scope: CoroutineScope) {
  private val app = context.applicationContext
  private val oui = OuiLookup(app)

  val state: StateFlow<ScanState> = combine(
    CellularSource(app).states(),
    WifiSource(app, oui).states(),
    BluetoothSource(app, oui).states(),
    GnssSource(app).states(),
    app.dataTransport()
  ) { cellular, wifi, bluetooth, gnss, transport ->
    // Cellular and Wi-Fi can both have a link, but only the one that carries the data is shown as connected.
    ScanState(
      cellular = if (transport == DataTransport.CELLULAR) cellular else cellular.mapSignals { it.copy(isConnected = false) },
      wifi = if (transport == DataTransport.WIFI) wifi else wifi.mapSignals { it.copy(isConnected = false) },
      bluetooth = bluetooth,
      gnss = gnss,
      exposure = exposureOf(cellular, wifi, bluetooth)
    )
  }.stateIn(scope, SharingStarted.WhileSubscribed(STOP_TIMEOUT, replayExpiration = Duration.ZERO), ScanState())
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
