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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import dev.thomasbuilds.spectre.core.hasPermission

internal fun Context.copyToClipboard(
  label: String,
  text: String
) {
  checkNotNull(getSystemService(ClipboardManager::class.java)).setPrimaryClip(ClipData.newPlainText(label, text))
  if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
    Toast.makeText(this, "$label copied", Toast.LENGTH_SHORT).show()
  }
}

/** Starts the first of [intents] that the phone has an app for. */
internal fun Context.startFirstAvailable(vararg intents: Intent) {
  for (intent in intents) {
    try {
      startActivity(intent)
      return
    } catch (_: ActivityNotFoundException) {
    }
  }
}

internal fun settingsIntent(
  action: String,
  data: Uri? = null
): Intent = Intent(action, data).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

/** Asks for permissions. [onBlocked] runs when Android may not ask for them again, which leaves only the app settings. */
@Composable
internal fun rememberPermissionRequest(
  onBlocked: () -> Unit,
  onGranted: () -> Unit = {}
): (List<String>) -> Unit {
  val activity = checkNotNull(LocalActivity.current)
  val currentOnBlocked by rememberUpdatedState(onBlocked)
  val currentOnGranted by rememberUpdatedState(onGranted)
  var rationaleBefore by rememberSaveable { mutableStateOf(emptySet<String>()) }
  val launcher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
      val denied = results.filterValues { !it }.keys
      when {
        results.isNotEmpty() && denied.isEmpty() -> currentOnGranted()

        // To the app, a dismissed prompt and a refusal without one look the same.
        denied.any { it !in rationaleBefore && !activity.shouldShowRequestPermissionRationale(it) } -> currentOnBlocked()
      }
    }
  return remember(activity, launcher) {
    { permissions ->
      val missing = permissions.filterNot(activity::hasPermission)
      if (missing.isEmpty()) {
        currentOnGranted()
      } else {
        rationaleBefore = missing.filter(activity::shouldShowRequestPermissionRationale).toSet()
        launcher.launch(missing.toTypedArray())
      }
    }
  }
}

@Composable
internal fun MissingPermissionDialog(
  onDismiss: () -> Unit,
  hint: String?
) {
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
