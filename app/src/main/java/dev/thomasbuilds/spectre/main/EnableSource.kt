package dev.thomasbuilds.spectre.main

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.thomasbuilds.spectre.core.Source
import dev.thomasbuilds.spectre.core.SourceStatus
import dev.thomasbuilds.spectre.core.hasPermission
import dev.thomasbuilds.spectre.ui.kit.CARD_PADDING
import dev.thomasbuilds.spectre.ui.kit.MissingPermissionDialog
import dev.thomasbuilds.spectre.ui.kit.PAGE_MARGIN
import dev.thomasbuilds.spectre.ui.kit.WideButton
import dev.thomasbuilds.spectre.ui.kit.icon
import dev.thomasbuilds.spectre.ui.kit.rememberPermissionRequest
import dev.thomasbuilds.spectre.ui.kit.settingsIntent
import dev.thomasbuilds.spectre.ui.kit.startFirstAvailable

/** Opens what the user has to change so that a source works again. */
@Composable
internal fun rememberSourceFix(): (Source, SourceStatus) -> Unit {
  val context = LocalContext.current
  var showPermissionDialog by rememberSaveable { mutableStateOf(false) }
  val requestPermissions = rememberPermissionRequest(onBlocked = { showPermissionDialog = true })
  val requestBluetooth = rememberBluetoothRequest()

  if (showPermissionDialog) {
    MissingPermissionDialog(
      onDismiss = { showPermissionDialog = false },
      hint = "Location has to be precise.".takeUnless { context.hasPermission(Manifest.permission.ACCESS_FINE_LOCATION) }
    )
  }

  return { source, status ->
    when (status) {
      SourceStatus.NO_PERMISSION -> requestPermissions(source.permissions)
      SourceStatus.LOCATION_OFF -> context.startFirstAvailable(settingsIntent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
      SourceStatus.RADIO_OFF if source == Source.BLUETOOTH -> requestBluetooth()
      SourceStatus.RADIO_OFF if source == Source.WIFI -> context.openWifiPanel()
      SourceStatus.RADIO_OFF -> context.startFirstAvailable(settingsIntent(Settings.ACTION_WIRELESS_SETTINGS))
      SourceStatus.OK, SourceStatus.NO_SIM, SourceStatus.UNSUPPORTED, SourceStatus.FAILED -> {}
    }
  }
}

/** An app can't turn on Wi-Fi itself. */
private fun Context.openWifiPanel() = startFirstAvailable(
  Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY),
  Intent(Settings.Panel.ACTION_WIFI),
  settingsIntent(Settings.ACTION_WIRELESS_SETTINGS)
)

/** Takes the place of a list or a signal while the source doesn't work. */
@Composable
internal fun SourceMessage(source: Source, status: SourceStatus, onFix: () -> Unit) {
  Column(
    Modifier
      .fillMaxHeight()
      .widthIn(max = 480.dp)
      .windowInsetsPadding(WindowInsets.safeDrawing)
      .verticalScroll(rememberScrollState())
      .padding(PAGE_MARGIN + CARD_PADDING),
    verticalArrangement = Arrangement.spacedBy(12.dp)
  ) {
    Icon(painterResource(source.icon), contentDescription = null, modifier = Modifier.size(40.dp))
    Text(source.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
    Text(source.explain(status), color = MaterialTheme.colorScheme.onSurfaceVariant)
    when (status) {
      SourceStatus.LOCATION_OFF -> WideButton("Turn on Location", onFix)
      SourceStatus.NO_PERMISSION -> WideButton("Grant permission", onFix)
      SourceStatus.RADIO_OFF -> WideButton("Turn on ${source.title}", onFix)
      SourceStatus.NO_SIM, SourceStatus.UNSUPPORTED, SourceStatus.FAILED, SourceStatus.OK -> {}
    }
  }
}

private fun Source.explain(status: SourceStatus): String = when (status) {
  SourceStatus.LOCATION_OFF -> "Android hides these signals while Location is off."
  SourceStatus.NO_PERMISSION -> "Spectre has no permission to read these signals."
  SourceStatus.RADIO_OFF -> "$title is off."
  SourceStatus.NO_SIM -> "There is no active SIM."
  SourceStatus.UNSUPPORTED -> "This phone doesn't support $title."
  SourceStatus.FAILED -> "$title isn't responding. Spectre keeps trying."
  SourceStatus.OK -> ""
}

@Composable
private fun rememberBluetoothRequest(): () -> Unit {
  val context = LocalContext.current
  val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {}

  return {
    try {
      launcher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
    } catch (_: ActivityNotFoundException) {
      context.startFirstAvailable(settingsIntent(Settings.ACTION_BLUETOOTH_SETTINGS))
    } catch (_: SecurityException) {
      context.startFirstAvailable(settingsIntent(Settings.ACTION_BLUETOOTH_SETTINGS))
    }
  }
}
