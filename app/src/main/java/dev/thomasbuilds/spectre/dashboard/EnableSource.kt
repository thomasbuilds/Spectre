package dev.thomasbuilds.spectre.dashboard

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import dev.thomasbuilds.spectre.core.hasPermission
import dev.thomasbuilds.spectre.ui.kit.MessageDialog
import dev.thomasbuilds.spectre.ui.kit.MissingPermissionDialog
import dev.thomasbuilds.spectre.ui.kit.startFirstAvailable

internal enum class EnableDialog { WIFI, LOCATION, PERMISSION }

@Composable
internal fun EnableDialogContent(
  dialog: EnableDialog,
  onDismiss: () -> Unit
) = when (dialog) {
  EnableDialog.WIFI -> EnableWifiDialog(onDismiss)
  EnableDialog.LOCATION -> EnableLocationDialog(onDismiss)
  EnableDialog.PERMISSION -> EnablePermissionDialog(onDismiss)
}

@Composable
private fun EnableWifiDialog(onDismiss: () -> Unit) {
  val context = LocalContext.current
  MessageDialog(
    title = "Enable Wi-Fi?",
    text = "Spectre needs Wi-Fi turned on to scan for access points.\n\nTap Enable to open the Internet panel, where you can turn it on.",
    onDismiss = onDismiss,
    confirmLabel = "Enable",
    onConfirm = {
      onDismiss()
      context.startFirstAvailable(
        Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY),
        Intent(Settings.Panel.ACTION_WIFI),
        settingsIntent(Settings.ACTION_WIRELESS_SETTINGS)
      )
    },
    dismissLabel = "Cancel"
  )
}

@Composable
private fun EnableLocationDialog(onDismiss: () -> Unit) {
  val context = LocalContext.current
  MessageDialog(
    title = "Enable Location?",
    text = "Android only lets Spectre scan for cellular, Wi-Fi, Bluetooth, and GNSS signals while Location is on.",
    onDismiss = onDismiss,
    confirmLabel = "Open Settings",
    onConfirm = {
      onDismiss()
      context.startFirstAvailable(settingsIntent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
    },
    dismissLabel = "Cancel"
  )
}

@Composable
private fun EnablePermissionDialog(onDismiss: () -> Unit) {
  val isLocationPrecise = LocalContext.current.hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)
  MissingPermissionDialog(onDismiss, hint = "Location has to be precise.".takeUnless { isLocationPrecise })
}

/** Asks to turn Bluetooth on, or opens its settings if the app can't ask. */
@Composable
internal fun rememberBluetoothRequest(): () -> Unit {
  val context = LocalContext.current
  val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {}
  return {
    try {
      launcher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
    } catch (_: ActivityNotFoundException) {
      context.startFirstAvailable(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
    } catch (_: SecurityException) {
      context.startFirstAvailable(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
    }
  }
}

internal fun settingsIntent(action: String): Intent = Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
