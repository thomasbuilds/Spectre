package dev.thomasbuilds.spectre.onboarding

import android.Manifest
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.thomasbuilds.spectre.R
import dev.thomasbuilds.spectre.ui.kit.ScreenSurface

private class PermissionGroup(
  val title: String,
  val description: String,
  val permissions: List<String>
)

private val PERMISSION_GROUPS: List<PermissionGroup> =
  buildList {
    add(
      PermissionGroup(
        "Phone state",
        "Read visible cellular tower info: 5G, 4G, 3G, 2G.",
        listOf(Manifest.permission.READ_PHONE_STATE)
      )
    )
    add(
      PermissionGroup(
        "Precise location",
        "Required by Android to enumerate Wi-Fi access points, GNSS satellites, Bluetooth devices, and cellular cell IDs. Location data stays on your device.",
        listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
      )
    )
    add(
      PermissionGroup(
        "Nearby devices",
        "Discover BLE advertising devices nearby and connect to the ones you inspect.",
        listOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
      )
    )
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      add(
        PermissionGroup(
          "Notifications",
          "Keep monitoring in the background and show your live RF exposure in a notification. Without it, monitoring stops when you leave the app.",
          listOf(Manifest.permission.POST_NOTIFICATIONS)
        )
      )
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN) {
      add(
        PermissionGroup(
          "Local network",
          "Discover hosts, probe ports, and browse mDNS services on the LAN you're connected to.",
          listOf(Manifest.permission.ACCESS_LOCAL_NETWORK)
        )
      )
    }
  }

internal val ONBOARDING_PERMISSIONS: List<String> = PERMISSION_GROUPS.flatMap { it.permissions }

@Composable
fun PermissionsScreen(onContinue: () -> Unit) {
  ScreenSurface("Permissions") {
    Column(
      Modifier
        .fillMaxSize()
        .verticalScroll(rememberScrollState())
        .safeDrawingPadding()
        .padding(24.dp)
    ) {
      Row(
        Modifier.height(96.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically
      ) {
        Icon(ImageVector.vectorResource(R.drawable.ic_logo), contentDescription = null)
        Text("Spectre", Modifier.semantics { heading() }, style = MaterialTheme.typography.displaySmall)
      }
      Text(
        "Radio frequency and local network scanner",
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
      Spacer(Modifier.height(36.dp))
      Text(
        "Permissions",
        Modifier.semantics { heading() },
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
      Spacer(Modifier.height(12.dp))
      PERMISSION_GROUPS.forEach { PermissionRow(it.title, it.description) }
      Spacer(Modifier.height(36.dp))
      Button(onClick = onContinue, modifier = Modifier.fillMaxWidth()) {
        Text("Grant permissions")
      }
      Spacer(Modifier.height(24.dp))
    }
  }
}

@Composable
private fun PermissionRow(
  title: String,
  description: String
) {
  Column(Modifier.semantics(mergeDescendants = true) {}.padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Text(title, style = MaterialTheme.typography.titleMedium)
    Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
  }
}
