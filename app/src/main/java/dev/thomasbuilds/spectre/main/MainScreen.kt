package dev.thomasbuilds.spectre.main

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.thomasbuilds.spectre.bluetooth.BluetoothFilterSheet
import dev.thomasbuilds.spectre.bluetooth.InspectButton
import dev.thomasbuilds.spectre.bluetooth.gatt.GattInspection
import dev.thomasbuilds.spectre.bluetooth.gattResults
import dev.thomasbuilds.spectre.core.Source
import dev.thomasbuilds.spectre.core.SourceStatus
import dev.thomasbuilds.spectre.core.hasPermission
import dev.thomasbuilds.spectre.monitor.ScanState
import dev.thomasbuilds.spectre.overview.OverviewPage
import dev.thomasbuilds.spectre.ui.kit.CARD_PADDING
import dev.thomasbuilds.spectre.ui.kit.HelpText
import dev.thomasbuilds.spectre.ui.kit.MessageDialog
import dev.thomasbuilds.spectre.ui.kit.PAGE_MARGIN
import dev.thomasbuilds.spectre.ui.kit.ScreenSurface
import dev.thomasbuilds.spectre.ui.kit.WideButton
import dev.thomasbuilds.spectre.ui.list.ListTools
import dev.thomasbuilds.spectre.ui.list.SignalDetailPage
import dev.thomasbuilds.spectre.ui.list.SignalListPage
import dev.thomasbuilds.spectre.wifi.WifiFilterSheet
import java.io.Serializable

private val TWO_PANES_MIN_WIDTH = 840.dp

private sealed interface Overlay : Serializable {
  data class Help(val help: HelpText) : Overlay

  data object WifiFilters : Overlay

  data object BluetoothFilters : Overlay
}

// What a screen reader says when the page opens.
private val Page.title: String
  get() = when {
    source == null -> "Overview"
    key == null -> source.title
    else -> "Details"
  }

/** What a page can ask for. */
private class PageActions(
  val open: (Page) -> Unit,
  val show: (Overlay) -> Unit,
  val fix: (Source, SourceStatus) -> Unit,
  val openRecon: () -> Unit,
  val openSettings: () -> Unit
)

@Composable
fun MainScreen(viewModel: MainViewModel, onOpenSettings: () -> Unit, onOpenRecon: () -> Unit) {
  val page by viewModel.page.collectAsStateWithLifecycle()
  val state by viewModel.state.collectAsStateWithLifecycle()
  var overlay by rememberSaveable { mutableStateOf<Overlay?>(null) }
  val states = rememberSaveableStateHolder()
  val hasTwoPanes = LocalWindowInfo.current.containerDpSize.width >= TWO_PANES_MIN_WIDTH

  fun isDetail(page: Page): Boolean = page.key != null && !hasTwoPanes && page.source?.let { state[it].status } == SourceStatus.OK

  /** A signal next to its list belongs to the same page. As text, because an enum has a different hash code in every process. */
  fun stateKey(page: Page): String = if (hasTwoPanes) "${Page(page.source)}" else "$page"

  fun open(target: Page) {
    // The next time, a signal starts at the top again.
    if (page.key != null) states.removeState("$page")
    viewModel.open(target)
  }

  val actions = PageActions(::open, show = { overlay = it }, rememberSourceFix(), onOpenRecon, onOpenSettings)
  BackHandler(enabled = page.parent != null) { page.parent?.let(::open) }
  ScreenSurface("Spectre") {
    WithTabs(page.source, hasBar = !isDetail(page), onSelect = { open(Page(it)) }) { barInsets ->
      AnimatedContent(
        targetState = page,
        transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(100)) },
        contentKey = ::stateKey
      ) { shown ->
        states.SaveableStateProvider(stateKey(shown)) {
          Box(
            Modifier
              .fillMaxSize()
              .semantics { paneTitle = shown.title }
              .windowInsetsPadding(if (isDetail(shown)) WindowInsets() else barInsets)
          ) {
            PageContent(shown, state, viewModel, hasTwoPanes, actions)
          }
        }
      }
    }
  }

  overlay?.let { OverlayContent(it, viewModel, onDismiss = { overlay = null }) }
}

@Composable
private fun PageContent(page: Page, state: ScanState, viewModel: MainViewModel, hasTwoPanes: Boolean, actions: PageActions) {
  val source = page.source

  when {
    source == null -> {
      OverviewPage(state, onOpen = { actions.open(Page(it)) }, actions.fix, actions.openRecon, actions.openSettings)
    }

    state[source].status != SourceStatus.OK -> {
      SourceMessage(source, state[source].status, onFix = { actions.fix(source, state[source].status) })
    }

    page.key != null && !hasTwoPanes -> {
      DetailPage(source, page.key, state, viewModel, actions, onBack = { actions.open(Page(source)) })
    }

    else -> {
      Row {
        val sideInsets = if (hasTwoPanes) WindowInsets.safeDrawing.only(WindowInsetsSides.End) else WindowInsets()
        ListPage(source, page.key, state[source].ready, viewModel, actions, Modifier.weight(1f).consumeWindowInsets(sideInsets))
        if (hasTwoPanes) {
          Box(Modifier.weight(1f)) {
            key(page.key) {
              if (page.key == null) NothingOpen() else DetailPage(source, page.key, state, viewModel, actions, onBack = null)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ListPage(
  source: Source,
  openKey: String?,
  isReady: Boolean,
  viewModel: MainViewModel,
  actions: PageActions,
  modifier: Modifier
) {
  val list by viewModel.list(source).collectAsStateWithLifecycle()
  val query by viewModel.query.collectAsStateWithLifecycle()
  val wifiFilters by viewModel.wifiFilters.collectAsStateWithLifecycle()
  val bluetoothFilters by viewModel.bluetoothFilters.collectAsStateWithLifecycle()

  fun tools(isFiltered: Boolean, filters: Overlay) = ListTools(query, viewModel::setQuery, isFiltered, onOpenFilters = {
    actions.show(filters)
  })

  SignalListPage(
    source = source,
    list = list,
    isReady = isReady,
    tools = when (source) {
      Source.WIFI -> tools(wifiFilters.isActive, Overlay.WifiFilters)
      Source.BLUETOOTH -> tools(bluetoothFilters.isActive, Overlay.BluetoothFilters)
      Source.CELLULAR, Source.GNSS -> null
    },
    openKey = openKey,
    onOpen = { actions.open(Page(source, it)) },
    onShowHelp = { actions.show(Overlay.Help(it)) },
    modifier = modifier
  )
}

/** Next to a list, until the user opens something. */
@Composable
private fun NothingOpen() {
  Box(Modifier.fillMaxSize().padding(PAGE_MARGIN + CARD_PADDING), contentAlignment = Alignment.Center) {
    Text("Tap a row to see its details.", color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
  }
}

@Composable
private fun DetailPage(
  source: Source,
  key: String,
  state: ScanState,
  viewModel: MainViewModel,
  actions: PageActions,
  onBack: (() -> Unit)?
) {
  val detail by remember(source, key) { viewModel.detail(source, key) }.collectAsStateWithLifecycle(null)
  val lastInspection by viewModel.inspection.collectAsStateWithLifecycle()
  val inspection = lastInspection?.takeIf { it.address == key }?.inspection
  val device = state.bluetooth.signals.find { it.key == key }
  val canInspect =
    device?.advertisement?.seenConnectable == true && LocalContext.current.hasPermission(Manifest.permission.BLUETOOTH_CONNECT)

  val isOwnWifi = state.wifi.signals.any { it.key == key && it.isConnected }
  val actionModifier = Modifier.padding(horizontal = PAGE_MARGIN, vertical = 8.dp)

  SignalDetailPage(
    source = source,
    detail = detail,
    onBack = onBack,
    onOpen = { actions.open(Page(source, it)) },
    hasResults = inspection is GattInspection.Done || inspection is GattInspection.Failed,
    results = { if (device != null && inspection != null) gattResults(device, inspection) },
    content = {
      if (canInspect) InspectButton(inspection, onInspect = { viewModel.inspect(device.device) }, actionModifier)
      if (isOwnWifi) WideButton("Scan local network", actions.openRecon, actionModifier)
    }
  )
}

@Composable
private fun OverlayContent(overlay: Overlay, viewModel: MainViewModel, onDismiss: () -> Unit) {
  val settings by viewModel.settings.collectAsStateWithLifecycle()
  val wifiFilters by viewModel.wifiFilters.collectAsStateWithLifecycle()
  val bluetoothFilters by viewModel.bluetoothFilters.collectAsStateWithLifecycle()

  when (overlay) {
    is Overlay.Help -> {
      MessageDialog(overlay.help.title, overlay.help.text, onDismiss)
    }

    Overlay.WifiFilters -> {
      WifiFilterSheet(
        filters = wifiFilters,
        onFiltersChange = viewModel::setWifiFilters,
        showStale = settings.showStaleWifi,
        onShowStaleChange = viewModel::setShowStaleWifi,
        onDismiss = onDismiss
      )
    }

    Overlay.BluetoothFilters -> {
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
