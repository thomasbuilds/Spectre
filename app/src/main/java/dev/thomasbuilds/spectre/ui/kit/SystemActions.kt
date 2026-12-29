package dev.thomasbuilds.spectre.ui.kit

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import dev.thomasbuilds.spectre.core.hasPermission

@Composable
internal fun rememberCopyAction(): (label: String, text: String) -> Unit {
  val context = LocalContext.current
  val haptics = LocalHapticFeedback.current

  return { label, text ->
    checkNotNull(context.getSystemService(ClipboardManager::class.java)).setPrimaryClip(ClipData.newPlainText(label, text))
    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
  }
}

internal fun Context.startFirstAvailable(vararg intents: Intent) {
  for (intent in intents) {
    try {
      startActivity(intent)
      return
    } catch (_: ActivityNotFoundException) {
    }
  }
}

internal fun settingsIntent(action: String, data: Uri? = null): Intent = Intent(action, data).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

@Composable
internal fun rememberPermissionRequest(onBlocked: () -> Unit, onGranted: () -> Unit = {}): (List<String>) -> Unit {
  val activity = checkNotNull(LocalActivity.current)
  var rationaleBefore by rememberSaveable { mutableStateOf(emptySet<String>()) }
  val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
    val denied = results.filterValues { !it }.keys

    when {
      results.isNotEmpty() && denied.isEmpty() -> onGranted()

      // To the app, a dismissed prompt and a refusal without one look the same.
      denied.any { it !in rationaleBefore && !activity.shouldShowRequestPermissionRationale(it) } -> onBlocked()
    }
  }

  return { permissions ->
    val missing = permissions.filterNot(activity::hasPermission)

    if (missing.isEmpty()) {
      onGranted()
    } else {
      rationaleBefore = missing.filter(activity::shouldShowRequestPermissionRationale).toSet()
      launcher.launch(missing.toTypedArray())
    }
  }
}

@Composable
internal fun MissingPermissionDialog(onDismiss: () -> Unit, hint: String?) {
  val context = LocalContext.current

  MessageDialog(
    title = "Permission still missing",
    text = listOfNotNull("Android may not ask again, but you can allow it in the app settings.", hint).joinToString(" "),
    onDismiss = onDismiss,
    confirmLabel = "Open Settings",
    onConfirm = {
      onDismiss()
      context.startFirstAvailable(
        settingsIntent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
      )
    },
    dismissLabel = "Cancel"
  )
}
