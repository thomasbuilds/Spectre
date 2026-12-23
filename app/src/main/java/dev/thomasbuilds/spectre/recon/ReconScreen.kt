package dev.thomasbuilds.spectre.recon

import android.Manifest
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.thomasbuilds.spectre.ui.kit.MessageDialog
import dev.thomasbuilds.spectre.ui.kit.MissingPermissionDialog
import dev.thomasbuilds.spectre.ui.kit.SubScreen
import dev.thomasbuilds.spectre.ui.kit.rememberPermissionRequest
import dev.thomasbuilds.spectre.ui.list.ExpandableRow

private const val HELP =
  "Scans the local network you're connected to and lists the devices it finds, with the open ports and services on each. It combines direct port probing with mDNS and UPnP discovery, so it also catches devices that announce themselves, such as AirPlay, Chromecast, printers, and media servers."

private const val INTRO =
  "Tap Scan local network to find the hosts on the network you're connected to.\n\nHost discovery tries common TCP ports on each address and searches for UPnP devices. mDNS lists the services that devices advertise (AirPlay, Chromecast, IPP printers, Plex, etc.). Scanning is limited to your current network. Host names come from your DNS server, which may be outside it."

private const val VPN_QUESTION =
  "Your VPN takes all traffic to this network's addresses, so the scan may reach the far end of the VPN instead of the devices around you."

@Composable
fun ReconScreen(
  viewModel: ReconViewModel,
  onBack: () -> Unit
) {
  val subnet by viewModel.subnet.collectAsStateWithLifecycle()
  val lastScan by viewModel.state.collectAsStateWithLifecycle()
  val state = lastScan.on(subnet)
  val target = state.target
  val needsVpnConsent by viewModel.needsVpnConsent.collectAsStateWithLifecycle()
  var showPermissionDialog by rememberSaveable { mutableStateOf(false) }
  val requestPermission = rememberPermissionRequest(onBlocked = { showPermissionDialog = true }, onGranted = viewModel::scan)
  var expandedHost by rememberSaveable(target) { mutableStateOf<String?>(null) }
  val hosts = remember(state.hosts) { state.hosts.values.sortedBy { it.address.sortKey } }
  val serviceGroups =
    remember(state.services) {
      state.services
        .groupBy { it.type }
        .entries
        .sortedBy { it.key }
    }
  val foundNothing = hosts.isEmpty() && serviceGroups.isEmpty()
  val scanning = state.phase == ReconPhase.SCANNING
  SubScreen("Local network scan", onBack, help = HELP) {
    item(key = "subnet", contentType = "subnet") { SubnetCard(subnet) }
    if (!state.pinnedToLan) {
      item(key = "vpn", contentType = "notice") {
        ReconCard(12.dp, Modifier.padding(top = 8.dp)) {
          Text(
            "This scan couldn't bypass your VPN, so the results may be wrong",
            Modifier.padding(16.dp),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium
          )
        }
      }
    }
    item(key = "controls", contentType = "controls") {
      ScanControls(
        scanning = scanning,
        canScan = subnet?.isScannable == true,
        onScan = {
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN) {
            requestPermission(listOf(Manifest.permission.ACCESS_LOCAL_NETWORK))
          } else {
            viewModel.scan()
          }
        },
        onStop = viewModel::stop
      )
    }
    if (target != null && !foundNothing) {
      item(key = "hosts", contentType = "label") { SectionLabel("Hosts on ${target.range} (${hosts.size})") }
      items(hosts, key = { it.address.hostAddress.orEmpty() }, contentType = { "host" }) { host ->
        val address = host.address.hostAddress.orEmpty()
        HostRow(host, address, expanded = expandedHost == address) { expandedHost = if (expandedHost == address) null else address }
      }
      item(key = "hosts-end", contentType = "spacer") { Spacer(Modifier.height(16.dp)) }
    }
    if (serviceGroups.isNotEmpty()) {
      item(key = "services", contentType = "label") { SectionLabel("mDNS services (${state.services.size})") }
      items(serviceGroups, key = { it.key }, contentType = { "services" }) { (type, services) -> MdnsGroup(type, services) }
    }
    if (!scanning && foundNothing) {
      item(key = "empty", contentType = "message") {
        Text(
          if (state.phase == ReconPhase.FINISHED) "No devices found" else INTRO,
          Modifier.padding(top = 24.dp),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          style = MaterialTheme.typography.bodyMedium
        )
      }
    }
    item(key = "end", contentType = "spacer") { Spacer(Modifier.height(24.dp)) }
  }
  if (needsVpnConsent) {
    MessageDialog(
      title = "Scan through the VPN?",
      text = VPN_QUESTION,
      onDismiss = viewModel::stop,
      confirmLabel = "Scan anyway",
      onConfirm = { viewModel.scan(throughVpn = true) },
      dismissLabel = "Cancel"
    )
  }
  if (showPermissionDialog) {
    MissingPermissionDialog(onDismiss = { showPermissionDialog = false }, hint = "There it's part of Nearby devices.")
  }
}

@Composable
private fun SubnetCard(subnet: LocalSubnet?) {
  ReconCard(14.dp) {
    Column(Modifier.padding(16.dp)) {
      Text("This network", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
      Spacer(Modifier.height(8.dp))
      if (subnet == null) {
        Text(
          "No usable Wi-Fi or Ethernet network",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      } else {
        InfoRow("Local IP", subnet.address.hostAddress.orEmpty())
        InfoRow("Gateway", subnet.gateway?.hostAddress ?: "—")
        InfoRow("CIDR", "/${subnet.prefixLength}")
        subnet.interfaceName?.let { InfoRow("Interface", it) }
        subnet.scanNote()?.let {
          Text(
            it,
            Modifier.padding(top = 4.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
          )
        }
      }
    }
  }
}

@Composable
private fun ScanControls(
  scanning: Boolean,
  canScan: Boolean,
  onScan: () -> Unit,
  onStop: () -> Unit
) {
  Row(Modifier.padding(vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Button(onClick = onScan, modifier = Modifier.weight(1f), enabled = !scanning && canScan) {
      if (scanning) {
        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
        Spacer(Modifier.width(8.dp))
        Text("Scanning…", color = MaterialTheme.colorScheme.onSurfaceVariant)
      } else {
        Text("Scan local network")
      }
    }
    if (scanning) {
      OutlinedButton(onClick = onStop, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
        Text("Stop")
      }
    }
  }
}

@Composable
private fun HostRow(
  host: HostInfo,
  address: String,
  expanded: Boolean,
  onClick: () -> Unit
) {
  ReconCard(10.dp, Modifier.padding(vertical = 4.dp)) {
    ExpandableRow(
      expanded = expanded,
      onToggle = onClick,
      header = { HostHeader(host, address) },
      horizontalPadding = 12.dp,
      verticalPadding = 10.dp
    ) {
      HostDetails(host)
    }
  }
}

@Composable
private fun HostHeader(
  host: HostInfo,
  address: String
) {
  Column {
    FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
      Text(address, Modifier.padding(end = 8.dp), fontFamily = FontFamily.Monospace)
      Text(
        when {
          host.ports.isNotEmpty() -> "${host.ports.size} open"
          host.upnp != null -> "UPnP only"
          else -> "No open ports"
        },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.primary
      )
    }
    host.hostname?.let {
      Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    host.upnp?.server?.let {
      Text(
        "UPnP · $it",
        Modifier.padding(top = 4.dp),
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
      )
    }
  }
}

@Composable
private fun HostDetails(host: HostInfo) {
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    if (host.ports.isEmpty() && host.upnp == null) {
      Text(
        "None of the ${TcpService.entries.size} scanned ports is open",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall
      )
    }
    host.upnp?.location?.let {
      Text(
        "Device XML: $it",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
      )
    }
    host.ports.forEach { port ->
      Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Text("${port.service.port}", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
          Text(port.service.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        port.banner?.let {
          Text(
            it,
            Modifier.padding(start = 12.dp, top = 1.dp),
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
          )
        }
      }
    }
  }
}

@Composable
private fun MdnsGroup(
  type: String,
  services: List<MdnsService>
) {
  ReconCard(10.dp, Modifier.padding(vertical = 4.dp)) {
    Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
      Text(type, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
      Spacer(Modifier.height(4.dp))
      services.forEach { Text(it.name, Modifier.padding(vertical = 2.dp), style = MaterialTheme.typography.bodySmall) }
    }
  }
}

@Composable
private fun SectionLabel(text: String) {
  Text(
    text,
    Modifier.padding(vertical = 6.dp).semantics { heading() },
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    style = MaterialTheme.typography.titleSmall
  )
}

@Composable
private fun InfoRow(
  label: String,
  value: String
) {
  Row(
    Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(vertical = 3.dp),
    horizontalArrangement = Arrangement.SpaceBetween
  ) {
    Text(
      label,
      Modifier.padding(end = 8.dp),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Text(value, style = MaterialTheme.typography.bodyMedium, fontFamily = FontFamily.Monospace)
  }
}

@Composable
private fun ReconCard(
  cornerRadius: Dp,
  modifier: Modifier = Modifier,
  content: @Composable ColumnScope.() -> Unit
) = Card(
  modifier.fillMaxWidth(),
  shape = RoundedCornerShape(cornerRadius),
  colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
  content = content
)

private fun LocalSubnet.scanNote(): String? =
  when {
    !isScannable -> "/$prefixLength subnets are not scanned"
    isScannedInFull -> null
    gateway == null -> "Scans only $scannedRange, not all of /$prefixLength"
    else -> "Scans only $scannedRange and the gateway, not all of /$prefixLength"
  }
