package dev.thomasbuilds.spectre.main

import android.bluetooth.BluetoothDevice
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.thomasbuilds.spectre.bluetooth.BluetoothFilters
import dev.thomasbuilds.spectre.bluetooth.BluetoothSignal
import dev.thomasbuilds.spectre.bluetooth.BluetoothUse
import dev.thomasbuilds.spectre.bluetooth.bluetoothList
import dev.thomasbuilds.spectre.bluetooth.detail
import dev.thomasbuilds.spectre.bluetooth.gatt.DeviceInspection
import dev.thomasbuilds.spectre.bluetooth.gatt.GattInspection
import dev.thomasbuilds.spectre.bluetooth.gatt.GattInspector
import dev.thomasbuilds.spectre.cellular.CellSignal
import dev.thomasbuilds.spectre.cellular.cellularList
import dev.thomasbuilds.spectre.cellular.detail
import dev.thomasbuilds.spectre.core.STOP_TIMEOUT
import dev.thomasbuilds.spectre.core.Signal
import dev.thomasbuilds.spectre.core.Source
import dev.thomasbuilds.spectre.core.SourceState
import dev.thomasbuilds.spectre.core.Trace
import dev.thomasbuilds.spectre.core.elapsedRealtime
import dev.thomasbuilds.spectre.core.ticker
import dev.thomasbuilds.spectre.gnss.GnssSignal
import dev.thomasbuilds.spectre.gnss.detail
import dev.thomasbuilds.spectre.gnss.gnssList
import dev.thomasbuilds.spectre.monitor.Monitor
import dev.thomasbuilds.spectre.monitor.ScanState
import dev.thomasbuilds.spectre.settings.AppSettings
import dev.thomasbuilds.spectre.settings.SettingsRepository
import dev.thomasbuilds.spectre.ui.list.SignalDetail
import dev.thomasbuilds.spectre.ui.list.SignalList
import dev.thomasbuilds.spectre.wifi.WifiFilters
import dev.thomasbuilds.spectre.wifi.WifiSignal
import dev.thomasbuilds.spectre.wifi.detail
import dev.thomasbuilds.spectre.wifi.wifiList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.Serializable
import kotlin.time.Duration.Companion.seconds

/** The overview, the list of a source, or one of its signals. */
data class Page(val source: Source? = null, val key: String? = null) : Serializable {
  val parent: Page?
    get() = when {
      key != null -> Page(source)
      source != null -> Page()
      else -> null
    }
}

class MainViewModel(
  private val monitor: Monitor,
  private val repository: SettingsRepository,
  private val inspector: GattInspector,
  saved: SavedStateHandle
) : ViewModel() {
  private val clock: Flow<Unit> = ticker(1.seconds)
  private val isBluetoothListOpen = MutableStateFlow(false)
  private var inspectionJob: Job? = null

  @Volatile
  private var lastDetail: Pair<Page, SignalDetail>? = null

  val state: StateFlow<ScanState> = monitor.state

  val settings: StateFlow<AppSettings> = repository.settings.stateIn(
    viewModelScope,
    SharingStarted.WhileSubscribed(STOP_TIMEOUT),
    AppSettings()
  )

  val page: StateFlow<Page>
    field = saved.getMutableStateFlow("page", Page())

  val query: StateFlow<String?>
    field = saved.getMutableStateFlow("query", null)

  val wifiFilters: StateFlow<WifiFilters>
    field = saved.getMutableStateFlow("wifi_filters", WifiFilters())

  val bluetoothFilters: StateFlow<BluetoothFilters>
    field = saved.getMutableStateFlow("bluetooth_filters", BluetoothFilters())

  val inspection: StateFlow<DeviceInspection?>
    field = MutableStateFlow(null)

  private val lists: Map<Source, StateFlow<SignalList?>> = Source.entries.associateWith { source ->
    // Outlives the flow, which restarts when the list opens again.
    var last: SignalList? = null

    newestList(source)
      .map { latest -> latest.crowdedAfter(last).also { last = it } }
      .flowOn(Dispatchers.Default)
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT), null)
  }

  init {
    // A search for Bluetooth Classic slows down connected devices, and new connections can fail meanwhile.
    combine(isBluetoothListOpen, inspection) { isOpen, latest ->
      BluetoothUse(searchesClassic = isOpen && latest?.inspection !is GattInspection.Busy, inspected = latest?.address)
    }.onEach { monitor.bluetoothUse.value = it }
      .onCompletion { monitor.bluetoothUse.value = BluetoothUse() }
      .launchIn(viewModelScope)
  }

  internal fun list(source: Source): StateFlow<SignalList?> = lists.getValue(source)

  private fun newestList(source: Source): Flow<SignalList> = when (source) {
    Source.CELLULAR -> {
      statesOf { it.cellular }.map(::cellularList)
    }

    Source.WIFI -> {
      combine(statesOf { it.wifi }, wifiFilters, query, settings) { wifi, filters, query, settings ->
        wifiList(wifi, filters, query.orEmpty().trim(), settings.showStaleWifi)
      }
    }

    Source.BLUETOOTH -> {
      combine(statesOf { it.bluetooth }, bluetoothFilters, query, settings, clock) { bluetooth, filters, query, settings, _ ->
        bluetoothList(bluetooth, filters, query.orEmpty().trim(), settings.showStaleBluetooth, elapsedRealtime())
      }.onStart { isBluetoothListOpen.value = true }.onCompletion { isBluetoothListOpen.value = false }
    }

    Source.GNSS -> {
      statesOf { it.gnss }.map(::gnssList)
    }
  }

  private fun <T : Signal> statesOf(select: (ScanState) -> SourceState<T>): Flow<SourceState<T>> = state.map(select).distinctUntilChanged()

  /** What was known about a signal stays when it disappears. */
  internal fun detail(source: Source, key: String): Flow<SignalDetail> = combine(state, settings, clock) { state, settings, _ ->
    val page = Page(source, key)
    val isReady = state[source].ready

    state.detail(source, key, settings.showStaleWifi)?.also { lastDetail = page to it }
      ?: lastDetail?.takeIf { it.first == page }?.second?.copy(isGone = isReady)
      ?: if (isReady) {
        SignalDetail("No longer detected", note = "It may be out of range or switched off.")
      } else {
        SignalDetail("Measuring…")
      }
  }.flowOn(Dispatchers.Default)

  fun open(page: Page) {
    if (page.source != this.page.value.source) query.value = null
    this.page.value = page
    cancelBusyInspection(except = page.key)
  }

  fun setQuery(text: String?) {
    query.value = text
  }

  fun setWifiFilters(filters: WifiFilters) {
    wifiFilters.value = filters
  }

  fun setBluetoothFilters(filters: BluetoothFilters) {
    bluetoothFilters.value = filters
  }

  fun setShowStaleWifi(show: Boolean) {
    viewModelScope.launch { repository.setShowStaleWifi(show) }
  }

  fun setShowStaleBluetooth(show: Boolean) {
    viewModelScope.launch { repository.setShowStaleBluetooth(show) }
  }

  fun inspect(device: BluetoothDevice) {
    inspectionJob?.cancel()
    inspectionJob = viewModelScope.launch {
      inspector.inspect(device).collect { inspection.value = DeviceInspection(device.address, it) }
    }
  }

  private fun cancelBusyInspection(except: String?) {
    val current = inspection.value ?: return
    if (current.address == except || current.inspection !is GattInspection.Busy) return
    inspectionJob?.cancel()
    inspection.value = null
  }
}

private fun ScanState.detail(source: Source, key: String, showStaleWifi: Boolean): SignalDetail? {
  val now = elapsedRealtime()
  val signal = this[source].signals.find { it.key == key }
  val detail = when (signal) {
    is CellSignal -> signal.detail()
    is WifiSignal -> signal.detail(wifi, showStaleWifi, now)
    is BluetoothSignal -> signal.detail(now)
    is GnssSignal -> signal.detail()
    else -> return null
  }

  return detail.copy(trace = this[source].traces[key] ?: Trace(), isGone = signal.isStale)
}
