package dev.thomasbuilds.spectre.dashboard

import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.plus
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.thomasbuilds.spectre.R
import dev.thomasbuilds.spectre.bluetooth.BluetoothFilterSheet
import dev.thomasbuilds.spectre.bluetooth.bluetoothList
import dev.thomasbuilds.spectre.cellular.cellularList
import dev.thomasbuilds.spectre.core.Source
import dev.thomasbuilds.spectre.core.SourceStatus
import dev.thomasbuilds.spectre.gnss.gnssList
import dev.thomasbuilds.spectre.monitor.ScanState
import dev.thomasbuilds.spectre.ui.kit.HelpText
import dev.thomasbuilds.spectre.ui.kit.MessageDialog
import dev.thomasbuilds.spectre.ui.kit.ScreenSurface
import dev.thomasbuilds.spectre.ui.kit.rememberPermissionRequest
import dev.thomasbuilds.spectre.ui.kit.startFirstAvailable
import dev.thomasbuilds.spectre.wifi.WifiFilterSheet
import dev.thomasbuilds.spectre.wifi.wifiList
import java.io.Serializable

private val WIDE_WINDOW_MIN_WIDTH = 600.dp

/** What the open list shows over the dashboard. It closes with the list. */
private sealed interface ListOverlay : Serializable {
  data class Help(
    val help: HelpText
  ) : ListOverlay

  data object WifiFilters : ListOverlay

  data object BluetoothFilters : ListOverlay
}

@Composable
fun DashboardScreen(
  viewModel: DashboardViewModel,
  onOpenSettings: () -> Unit,
  onOpenRecon: () -> Unit
) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  val openSource by viewModel.openSource.collectAsStateWithLifecycle()
  var listOverlay by rememberSaveable(openSource) { mutableStateOf<ListOverlay?>(null) }
  var enableDialog by rememberSaveable { mutableStateOf<EnableDialog?>(null) }
  val context = LocalContext.current
  val requestPermissions = rememberPermissionRequest(onBlocked = { enableDialog = EnableDialog.PERMISSION })
  val requestBluetooth = rememberBluetoothRequest()
  val listItems = itemsOfOpenList(viewModel, state, onOpenRecon, onShow = { listOverlay = it })

  fun onCardClick(source: Source) {
    when (state[source].status) {
      SourceStatus.OK -> viewModel.toggleSource(source)
      SourceStatus.NO_PERMISSION -> requestPermissions(source.permissions)
      SourceStatus.RADIO_OFF if source == Source.WIFI -> enableDialog = EnableDialog.WIFI
      SourceStatus.RADIO_OFF if source == Source.BLUETOOTH -> requestBluetooth()
      SourceStatus.RADIO_OFF -> context.startFirstAvailable(settingsIntent(Settings.ACTION_WIRELESS_SETTINGS))
      SourceStatus.LOCATION_OFF -> enableDialog = EnableDialog.LOCATION
      SourceStatus.NO_SIM, SourceStatus.UNSUPPORTED, SourceStatus.FAILED -> Unit
    }
  }

  ScreenSurface("Spectre") {
    LazyColumn(
      Modifier.fillMaxSize(),
      contentPadding = WindowInsets.safeDrawing.asPaddingValues() + PaddingValues(horizontal = 16.dp, vertical = 12.dp)
    ) {
      item(key = "top-bar", contentType = "topBar") { TopBar(onOpenRecon, onOpenSettings) }
      item(key = "overview", contentType = "overview") { Overview(state, openSource, ::onCardClick) }
      if (state.isLocationOff) {
        item(key = "location", contentType = "location") { LocationButton(onClick = { enableDialog = EnableDialog.LOCATION }) }
      }
      listItems()
    }
  }
  listOverlay?.let { ListOverlayContent(it, viewModel, onDismiss = { listOverlay = null }) }
  enableDialog?.let { EnableDialogContent(it, onDismiss = { enableDialog = null }) }
}

@Composable
private fun TopBar(
  onOpenRecon: () -> Unit,
  onOpenSettings: () -> Unit
) {
  Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
    Icon(
      ImageVector.vectorResource(R.drawable.ic_logo),
      contentDescription = null,
      modifier = Modifier.padding(start = 11.7.dp, end = 10.7.dp).size(18.6.dp, 23.1.dp)
    )
    Text(
      "Spectre",
      Modifier.weight(1f).semantics { heading() },
      style = MaterialTheme.typography.headlineSmall,
      fontWeight = FontWeight.SemiBold
    )
    IconButton(onClick = onOpenRecon) {
      Icon(painterResource(R.drawable.ic_lan), contentDescription = "Local network scan")
    }
    IconButton(onClick = onOpenSettings) {
      Icon(painterResource(R.drawable.ic_settings), contentDescription = "Settings")
    }
  }
}

/** The total and the cards, side by side in a wide window, so that a phone in landscape shows every reading. */
@Composable
private fun Overview(
  state: ScanState,
  openSource: Source?,
  onCardClick: (Source) -> Unit
) {
  if (LocalWindowInfo.current.containerDpSize.width < WIDE_WINDOW_MIN_WIDTH) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
      ExposureGauge(state.exposure.total, Modifier.padding(top = 24.dp, bottom = 8.dp))
      SourceCards(state, openSource, onCardClick, minCardHeight = 132.dp)
    }
  } else {
    Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      ExposureGauge(state.exposure.total, Modifier.weight(1f))
      // Two rows of cards are as tall as the gauge.
      SourceCards(state, openSource, onCardClick, minCardHeight = 114.dp, modifier = Modifier.weight(1f))
    }
  }
}

@Composable
private fun LocationButton(onClick: () -> Unit) {
  Button(onClick = onClick, modifier = Modifier.padding(top = 16.dp).fillMaxWidth()) {
    Icon(painterResource(R.drawable.ic_location_on), contentDescription = null, modifier = Modifier.size(18.dp))
    Spacer(Modifier.width(8.dp))
    Text("Enable Location")
  }
}

/** The open list as items of the dashboard, so that everything scrolls together. */
@Composable
private fun itemsOfOpenList(
  viewModel: DashboardViewModel,
  state: ScanState,
  onOpenRecon: () -> Unit,
  onShow: (ListOverlay) -> Unit
): LazyListScope.() -> Unit {
  val openList by viewModel.openList.collectAsStateWithLifecycle()
  val expandedKey by viewModel.expandedKey.collectAsStateWithLifecycle()
  val wifiFilters by viewModel.wifiFilters.collectAsStateWithLifecycle()
  val bluetoothFilters by viewModel.bluetoothFilters.collectAsStateWithLifecycle()
  val inspection by viewModel.inspection.collectAsStateWithLifecycle()
  return {
    when (val list = openList) {
      is OpenList.Cellular -> {
        cellularList(
          list.rows,
          state.cellular.ready,
          expandedKey,
          onToggle = viewModel::toggleRow,
          modemLabel = state.cellular.label,
          onShowHelp = { onShow(ListOverlay.Help(it)) }
        )
      }

      is OpenList.Wifi -> {
        wifiList(
          list.rows,
          state.wifi.ready,
          wifiFilters,
          state.wifi.isThrottled,
          expandedKey,
          onToggle = viewModel::toggleRow,
          onOpenFilters = { onShow(ListOverlay.WifiFilters) },
          onOpenRecon = onOpenRecon,
          onShowHelp = { onShow(ListOverlay.Help(it)) }
        )
      }

      is OpenList.Bluetooth -> {
        bluetoothList(
          list.rows,
          state.bluetooth.ready,
          bluetoothFilters,
          expandedKey,
          onToggle = viewModel::toggleRow,
          onOpenFilters = { onShow(ListOverlay.BluetoothFilters) },
          inspection = inspection,
          onInspect = viewModel::inspect
        )
      }

      is OpenList.Gnss -> {
        gnssList(list.rows, state.gnss.ready, expandedKey, onToggle = viewModel::toggleRow)
      }

      null -> {}
    }
  }
}

@Composable
private fun ListOverlayContent(
  overlay: ListOverlay,
  viewModel: DashboardViewModel,
  onDismiss: () -> Unit
) {
  val settings by viewModel.settings.collectAsStateWithLifecycle()
  val wifiFilters by viewModel.wifiFilters.collectAsStateWithLifecycle()
  val bluetoothFilters by viewModel.bluetoothFilters.collectAsStateWithLifecycle()
  when (overlay) {
    is ListOverlay.Help -> {
      MessageDialog(overlay.help.title, overlay.help.text, onDismiss)
    }

    ListOverlay.WifiFilters -> {
      WifiFilterSheet(
        filters = wifiFilters,
        onFiltersChange = viewModel::setWifiFilters,
        showStale = settings.showStaleWifi,
        onShowStaleChange = viewModel::setShowStaleWifi,
        onDismiss = onDismiss
      )
    }

    ListOverlay.BluetoothFilters -> {
      BluetoothFilterSheet(
        filters = bluetoothFilters,
        onFiltersChange = viewModel::setBluetoothFilters,
        showStale = settings.showStaleBluetooth,
        onShowStaleChange = viewModel::setShowStaleBluetooth,
        onDismiss = onDismiss
      )
    }
  }
}
