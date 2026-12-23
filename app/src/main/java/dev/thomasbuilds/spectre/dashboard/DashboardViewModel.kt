package dev.thomasbuilds.spectre.dashboard

import android.bluetooth.BluetoothDevice
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.thomasbuilds.spectre.bluetooth.BluetoothFilters
import dev.thomasbuilds.spectre.bluetooth.BluetoothSignal
import dev.thomasbuilds.spectre.bluetooth.bluetoothRows
import dev.thomasbuilds.spectre.bluetooth.gatt.DeviceInspection
import dev.thomasbuilds.spectre.bluetooth.gatt.GattInspection
import dev.thomasbuilds.spectre.bluetooth.gatt.GattInspector
import dev.thomasbuilds.spectre.cellular.CellSignal
import dev.thomasbuilds.spectre.cellular.cellularRows
import dev.thomasbuilds.spectre.core.STOP_TIMEOUT_MS
import dev.thomasbuilds.spectre.core.Signal
import dev.thomasbuilds.spectre.core.Source
import dev.thomasbuilds.spectre.core.SourceState
import dev.thomasbuilds.spectre.core.SourceStatus
import dev.thomasbuilds.spectre.gnss.GnssSignal
import dev.thomasbuilds.spectre.gnss.gnssRows
import dev.thomasbuilds.spectre.monitor.Monitor
import dev.thomasbuilds.spectre.monitor.ScanState
import dev.thomasbuilds.spectre.settings.AppSettings
import dev.thomasbuilds.spectre.settings.SettingsRepository
import dev.thomasbuilds.spectre.ui.list.ListRows
import dev.thomasbuilds.spectre.ui.list.heldInPlace
import dev.thomasbuilds.spectre.wifi.WifiFilters
import dev.thomasbuilds.spectre.wifi.WifiSignal
import dev.thomasbuilds.spectre.wifi.wifiRows
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch

private const val OPEN_SOURCE = "open_source"
private const val EXPANDED_KEY = "expanded_key"
private const val WIFI_FILTERS = "wifi_filters"
private const val BLUETOOTH_FILTERS = "bluetooth_filters"

sealed interface OpenList {
  data class Cellular(
    val rows: ListRows<CellSignal>
  ) : OpenList

  data class Wifi(
    val rows: ListRows<WifiSignal>
  ) : OpenList

  data class Bluetooth(
    val rows: ListRows<BluetoothSignal>
  ) : OpenList

  data class Gnss(
    val rows: ListRows<GnssSignal>
  ) : OpenList
}

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModel(
  monitor: Monitor,
  private val repository: SettingsRepository,
  private val inspector: GattInspector,
  private val saved: SavedStateHandle
) : ViewModel() {
  private var inspectionJob: Job? = null

  val state: StateFlow<ScanState> = monitor.state
  val settings: StateFlow<AppSettings> =
    repository.settings.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
      AppSettings()
    )
  val openSource: StateFlow<Source?> = saved.getStateFlow(OPEN_SOURCE, null)
  val expandedKey: StateFlow<String?> = saved.getStateFlow(EXPANDED_KEY, null)
  val wifiFilters: StateFlow<WifiFilters> = saved.getStateFlow(WIFI_FILTERS, WifiFilters())
  val bluetoothFilters: StateFlow<BluetoothFilters> = saved.getStateFlow(BLUETOOTH_FILTERS, BluetoothFilters())
  val inspection: StateFlow<DeviceInspection?>
    field = MutableStateFlow(null)

  private val cellular = rows(state.signalsOf { it.cellular }, flowOf(Unit)) { signals, _ -> cellularRows(signals) }
  private val wifi =
    rows(state.signalsOf { it.wifi }, combine(wifiFilters, settings.map { it.showStaleWifi }, ::Pair)) { signals, (filters, showStale) ->
      wifiRows(signals, filters, showStale)
    }
  private val bluetooth =
    rows(
      state.signalsOf { it.bluetooth },
      combine(bluetoothFilters, settings.map { it.showStaleBluetooth }, ::Pair)
    ) { signals, (filters, showStale) -> bluetoothRows(signals, filters, showStale) }
  private val gnss = rows(state.signalsOf { it.gnss }, flowOf(Unit)) { signals, _ -> gnssRows(signals) }

  /** A list closes when its source stops working. */
  val openList: StateFlow<OpenList?> =
    openSource
      .transformLatest { source ->
        emit(source)
        if (source != null) {
          state.first { it[source].status != SourceStatus.OK }
          setOpenSource(null)
        }
      }.flatMapLatest { source ->
        when (source) {
          Source.CELLULAR -> cellular.map(OpenList::Cellular)
          Source.WIFI -> wifi.map(OpenList::Wifi)
          Source.BLUETOOTH -> bluetooth.map(OpenList::Bluetooth)
          Source.GNSS -> gnss.map(OpenList::Gnss)
          null -> flowOf(null)
        }
      }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

  fun toggleSource(source: Source) = setOpenSource(source.takeIf { it != openSource.value })

  private fun setOpenSource(source: Source?) {
    saved[OPEN_SOURCE] = source
    saved[EXPANDED_KEY] = null
    cancelBusyInspection(except = null)
  }

  fun toggleRow(key: String) {
    val expanded = key.takeIf { it != expandedKey.value }
    saved[EXPANDED_KEY] = expanded
    cancelBusyInspection(except = expanded)
  }

  fun setWifiFilters(filters: WifiFilters) {
    saved[WIFI_FILTERS] = filters
  }

  fun setBluetoothFilters(filters: BluetoothFilters) {
    saved[BLUETOOTH_FILTERS] = filters
  }

  fun setShowStaleWifi(show: Boolean) {
    viewModelScope.launch { repository.setShowStaleWifi(show) }
  }

  fun setShowStaleBluetooth(show: Boolean) {
    viewModelScope.launch { repository.setShowStaleBluetooth(show) }
  }

  fun inspect(device: BluetoothDevice) {
    inspectionJob?.cancel()
    inspectionJob =
      viewModelScope.launch { inspector.inspect(device).collect { inspection.value = DeviceInspection(device.address, it) } }
  }

  private fun cancelBusyInspection(except: String?) {
    val current = inspection.value ?: return
    if (current.address == except || current.inspection !is GattInspection.Busy) return
    inspectionJob?.cancel()
    inspection.value = null
  }

  private fun <T : Signal, F> rows(
    signals: Flow<List<T>>,
    filters: Flow<F>,
    build: (List<T>, F) -> ListRows<T>
  ): Flow<ListRows<T>> {
    // Outside the flow, so that an open row is still in its place when the app comes back from the background.
    var last: Pair<F, ListRows<T>>? = null
    return combine(signals, filters, expandedKey) { latest, filter, expanded ->
      val previous = last?.takeIf { (lastFilter, _) -> lastFilter == filter }?.second
      build(latest, filter).heldInPlace(previous, expanded).also { last = filter to it }
    }.flowOn(Dispatchers.Default)
  }
}

private fun <T : Signal> Flow<ScanState>.signalsOf(select: (ScanState) -> SourceState<T>): Flow<List<T>> =
  map { select(it).signals }.distinctUntilChanged()
