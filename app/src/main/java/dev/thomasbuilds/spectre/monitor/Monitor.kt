package dev.thomasbuilds.spectre.monitor

import android.content.Context
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import dev.thomasbuilds.spectre.bluetooth.BluetoothSource
import dev.thomasbuilds.spectre.cellular.CellularSource
import dev.thomasbuilds.spectre.core.OuiLookup
import dev.thomasbuilds.spectre.core.Signal
import dev.thomasbuilds.spectre.core.SourceState
import dev.thomasbuilds.spectre.core.broadcasts
import dev.thomasbuilds.spectre.core.isLocationEnabled
import dev.thomasbuilds.spectre.gnss.GnssSource
import dev.thomasbuilds.spectre.wifi.WifiSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

private const val STOP_TIMEOUT_MS = 5_000L

private enum class DataTransport { WIFI, CELLULAR }

class Monitor(
  context: Context,
  private val scope: CoroutineScope
) {
  private val app = context.applicationContext
  private val oui = OuiLookup(app)
  private val cellular = CellularSource(app).states().shared()
  private val wifi = WifiSource(app, oui).states().shared()
  private val bluetooth = BluetoothSource(app, oui).states().shared()

  val locationEnabled: StateFlow<Boolean> =
    app.locationEnabled().stateIn(scope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), app.isLocationEnabled)

  // The notification only needs this, and GPS would keep running if it collected the full state.
  val exposure: StateFlow<Exposure> =
    combine(cellular, wifi, bluetooth, ::exposureOf)
      .stateIn(scope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS, replayExpirationMillis = 0), Exposure())

  // Stops while another screen is open, and keeps its last value so that the dashboard doesn't start over on the way back.
  val state: StateFlow<ScanState> =
    combine(cellular, wifi, bluetooth, GnssSource(app).states(), app.dataTransport()) { cellular, wifi, bluetooth, gnss, transport ->
      ScanState(
        cellular = if (transport == DataTransport.CELLULAR) cellular else cellular.mapSignals { it.copy(isConnected = false) },
        wifi = if (transport == DataTransport.WIFI) wifi else wifi.mapSignals { it.copy(isConnected = false) },
        bluetooth = bluetooth,
        gnss = gnss,
        exposure = exposureOf(cellular, wifi, bluetooth)
      )
    }.stateIn(scope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), ScanState())

  private fun <T : Signal> Flow<SourceState<T>>.shared(): StateFlow<SourceState<T>> =
    stateIn(scope, SharingStarted.WhileSubscribed(replayExpirationMillis = 0), SourceState())
}

private fun <T : Signal> SourceState<T>.mapSignals(transform: (T) -> T): SourceState<T> = copy(signals = signals.map(transform))

private fun Context.dataTransport(): Flow<DataTransport?> =
  callbackFlow {
    val connectivity = checkNotNull(getSystemService(ConnectivityManager::class.java))
    val callback =
      object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(
          network: Network,
          capabilities: NetworkCapabilities
        ) {
          trySend(capabilities.dataTransport)
        }

        override fun onLost(network: Network) {
          trySend(null)
        }
      }
    trySend(connectivity.getNetworkCapabilities(connectivity.activeNetwork)?.dataTransport)
    connectivity.registerDefaultNetworkCallback(callback)
    awaitClose { connectivity.unregisterNetworkCallback(callback) }
  }.distinctUntilChanged()

private val NetworkCapabilities.dataTransport: DataTransport?
  get() =
    when {
      hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> DataTransport.WIFI
      hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> DataTransport.CELLULAR
      else -> null
    }

private fun Context.locationEnabled(): Flow<Boolean> = broadcasts(LocationManager.MODE_CHANGED_ACTION).map { isLocationEnabled }
