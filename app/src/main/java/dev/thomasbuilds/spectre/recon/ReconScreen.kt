package dev.thomasbuilds.spectre.recon

import android.Manifest
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.thomasbuilds.spectre.ui.kit.CARD_PADDING
import dev.thomasbuilds.spectre.ui.kit.CARD_SHAPE
import dev.thomasbuilds.spectre.ui.kit.GroupTitle
import dev.thomasbuilds.spectre.ui.kit.MessageDialog
import dev.thomasbuilds.spectre.ui.kit.MissingPermissionDialog
import dev.thomasbuilds.spectre.ui.kit.ROW_SPACING
import dev.thomasbuilds.spectre.ui.kit.SmallText
import dev.thomasbuilds.spectre.ui.kit.SubScreen
import dev.thomasbuilds.spectre.ui.kit.WideButton
import dev.thomasbuilds.spectre.ui.kit.rememberPermissionRequest
import dev.thomasbuilds.spectre.ui.kit.rowShape
import dev.thomasbuilds.spectre.ui.list.Fact
import dev.thomasbuilds.spectre.ui.list.FactRows

private const val HELP =
  "Scans the local network you're connected to and lists the devices it finds, with the open ports and services on each. It combines direct port probing with mDNS and UPnP discovery, so it also catches devices that announce themselves, such as AirPlay, Chromecast, printers, and media servers."

private const val INTRO =
  "Tap Scan local network to find the hosts on the network you're connected to.\n\nHost discovery checks every address, tries common TCP ports on those in use, and searches for UPnP devices. mDNS lists the services that devices advertise (AirPlay, Chromecast, IPP printers, Plex, etc.). Scanning is limited to your current network. Host names come from your DNS server, which may be outside it."

private const val VPN_QUESTION =
  "Your VPN takes all traffic to this network's addresses, so the scan may reach the far end of the VPN instead of the devices around you."

@Composable
fun ReconScreen(viewModel: ReconViewModel, onBack: () -> Unit) {
  val subnet by viewModel.subnet.collectAsStateWithLifecycle()
  val lastScan by viewModel.state.collectAsStateWithLifecycle()
  val state = lastScan.on(subnet)
  val target = state.target
  val needsVpnConsent by viewModel.needsVpnConsent.collectAsStateWithLifecycle()
  var showPermissionDialog by rememberSaveable { mutableStateOf(false) }
  val requestPermission = rememberPermissionRequest(onBlocked = { showPermissionDialog = true }, onGranted = viewModel::scan)
  var expandedHost by rememberSaveable(target) { mutableStateOf<String?>(null) }
  val hosts = remember(state.hosts) { state.hosts.values.sortedBy { it.address.sortKey } }
  val serviceGroups = remember(state.services) {
    state.services
      .groupBy { it.type }
      .entries
      .sortedBy { it.key }
  }

  val foundNothing = hosts.isEmpty() && serviceGroups.isEmpty()
  val scanning = state.phase == ReconPhase.SCANNING

  fun scan() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN) {
      requestPermission(listOf(Manifest.permission.ACCESS_LOCAL_NETWORK))
    } else {
      viewModel.scan()
    }
  }

  SubScreen("Local network scan", onBack, help = HELP) {
    item(key = "subnet", contentType = "subnet") { SubnetFacts(subnet) }
    if (state.vpnInterferes) {
      item(key = "vpn", contentType = "notice") {
        SmallText(
          "This scan couldn't bypass your VPN, so the results may be wrong",
          Modifier.padding(start = CARD_PADDING, top = 12.dp, end = CARD_PADDING),
          MaterialTheme.colorScheme.error
        )
      }
    }

    item(key = "controls", contentType = "controls") {
      ScanControls(scanning, canScan = subnet?.isScannable == true, onScan = ::scan, onStop = viewModel::stop)
    }

    if (target != null && !foundNothing) {
      item(key = "hosts", contentType = "label") { GroupTitle("Hosts on ${target.range} (${hosts.size})") }
      itemsIndexed(hosts, key = { _, host -> host.ip }, contentType = { _, _ -> "host" }) { index, host ->
        HostRow(
          host,
          rowShape(index, hosts.size),
          expanded = expandedHost == host.ip,
          onToggle = { expandedHost = host.ip.takeIf { it != expandedHost } }
        )
      }
    }

    if (serviceGroups.isNotEmpty()) {
      item(key = "services", contentType = "label") { GroupTitle("mDNS services (${state.services.size})") }
      itemsIndexed(serviceGroups, key = { _, group -> group.key }, contentType = { _, _ -> "services" }) { index, (type, services) ->
        MdnsGroup(type, services, rowShape(index, serviceGroups.size))
      }
    }

    if (!scanning && foundNothing) {
      item(key = "empty", contentType = "message") {
        Text(
          if (state.phase == ReconPhase.FINISHED) "No devices found" else INTRO,
          Modifier.padding(horizontal = CARD_PADDING, vertical = 12.dp),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          style = MaterialTheme.typography.bodyMedium
        )
      }
    }
  }

  if (needsVpnConsent) {
    MessageDialog(
      title = "Scan through the VPN?",
      text = VPN_QUESTION,
      onDismiss = viewModel::stop,
      confirmLabel = "Scan anyway",
      onConfirm = { viewModel.scan(hasVpnConsent = true) },
      dismissLabel = "Cancel"
    )
  }

  if (showPermissionDialog) {
    MissingPermissionDialog(onDismiss = { showPermissionDialog = false }, hint = "There it's part of Nearby devices.")
  }
}

@Composable
private fun SubnetFacts(subnet: LocalSubnet?) {
  Column(verticalArrangement = Arrangement.spacedBy(ROW_SPACING)) {
    GroupTitle("This network")
    if (subnet == null) {
      Text(
        "No usable Wi-Fi or Ethernet network",
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, CARD_SHAPE).padding(CARD_PADDING),
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    } else {
      FactRows(
        listOfNotNull(
          Fact("Local IP", subnet.address.hostAddress.orEmpty()),
          Fact("Gateway", subnet.gateway?.hostAddress ?: "–"),
          Fact("CIDR", "/${subnet.prefixLength}"),
          subnet.interfaceName?.let { Fact("Interface", it) }
        )
      )

      subnet.scanNote()?.let { SmallText(it, Modifier.padding(horizontal = CARD_PADDING, vertical = 4.dp)) }
    }
  }
}

@Composable
private fun ScanControls(scanning: Boolean, canScan: Boolean, onScan: () -> Unit, onStop: () -> Unit) {
  Row(Modifier.padding(vertical = 12.dp).height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    WideButton(
      if (scanning) "Scanning…" else "Scan local network",
      onScan,
      Modifier.weight(1f).fillMaxHeight(),
      enabled = canScan,
      isBusy = scanning
    )

    if (scanning) {
      OutlinedButton(
        onClick = onStop,
        modifier = Modifier.fillMaxHeight(),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
      ) {
        Text("Stop")
      }
    }
  }
}

@Composable
private fun HostRow(host: HostInfo, shape: Shape, expanded: Boolean, onToggle: () -> Unit) {
  Column(
    Modifier
      .padding(bottom = ROW_SPACING)
      .fillMaxWidth()
      .clip(shape)
      .background(MaterialTheme.colorScheme.surface)
      .clickable(onClickLabel = if (expanded) "Collapse" else "Expand", onClick = onToggle)
      .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }
      .padding(horizontal = CARD_PADDING, vertical = 10.dp)
  ) {
    FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
      Text(host.ip, Modifier.padding(end = 8.dp), style = MaterialTheme.typography.titleMedium)
      Text(
        when {
          host.ports.isNotEmpty() -> "${host.ports.size} open"
          host.upnp != null -> "UPnP only"
          else -> "No open ports"
        },
        style = MaterialTheme.typography.bodyMedium
      )
    }

    host.hostname?.let { SmallText(it) }
    host.upnp?.server?.let { SmallText("UPnP · $it") }
    AnimatedVisibility(visible = expanded) { HostDetails(host) }
  }
}

@Composable
private fun HostDetails(host: HostInfo) {
  Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    if (host.ports.isEmpty() && host.upnp == null) {
      SmallText("None of the ${TcpService.entries.size} scanned ports is open")
    }

    host.upnp?.location?.let { SmallText("Device XML: $it", fontFamily = FontFamily.Monospace) }
    host.ports.forEach { port ->
      Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
          Text("${port.service.port}", fontWeight = FontWeight.Medium)
          Text(port.service.label, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        port.banner?.let { SmallText(it, fontFamily = FontFamily.Monospace) }
      }
    }
  }
}

@Composable
private fun MdnsGroup(type: String, services: List<MdnsService>, shape: Shape) {
  Column(
    Modifier
      .padding(bottom = ROW_SPACING)
      .fillMaxWidth()
      .background(MaterialTheme.colorScheme.surface, shape)
      .padding(horizontal = CARD_PADDING, vertical = 10.dp)
  ) {
    Text(type, style = MaterialTheme.typography.titleMedium)
    services.forEach { SmallText(it.name) }
  }
}

private fun LocalSubnet.scanNote(): String? = when {
  !isScannable -> "/$prefixLength subnets are not scanned"
  isScannedInFull -> null
  gateway == null -> "Scans only $scannedRange, not all of /$prefixLength"
  else -> "Scans only $scannedRange and the gateway, not all of /$prefixLength"
}
