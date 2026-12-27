package dev.thomasbuilds.spectre.recon

import android.app.Application
import android.net.ConnectivityManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.thomasbuilds.spectre.core.STOP_TIMEOUT_MS
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.InetAddress

private const val MDNS_PASS_MS = 8_000L

enum class ReconPhase { IDLE, SCANNING, FINISHED }

data class ReconState(
  val phase: ReconPhase = ReconPhase.IDLE,
  val target: LocalSubnet? = null,
  val hosts: Map<InetAddress, HostInfo> = emptyMap(),
  val services: Set<MdnsService> = emptySet(),
  val vpnInterferes: Boolean = false
) {
  /** Leaves out what was found on another network than [subnet]. */
  fun on(subnet: LocalSubnet?): ReconState = if (target == null || subnet == null || target.isSameNetworkAs(subnet)) this else ReconState()
}

class ReconViewModel(private val application: Application) : AndroidViewModel(application) {
  private val connectivity = checkNotNull(application.getSystemService(ConnectivityManager::class.java))
  private var scanJob: Job? = null

  val subnet: StateFlow<LocalSubnet?> = application.localSubnets().stateIn(
    viewModelScope,
    SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
    null
  )

  val state: StateFlow<ReconState>
    field = MutableStateFlow(ReconState())

  val needsVpnConsent: StateFlow<Boolean>
    field = MutableStateFlow(false)

  fun scan(hasVpnConsent: Boolean = false) = replaceScan {
    val target = subnet.value?.takeIf { it.isScannable } ?: return@replaceScan
    val isBound = connectivity.bindProcessToNetwork(target.network)
    val throughVpn = !isBound && connectivity.vpnCarries(target.address)

    if (throughVpn && !hasVpnConsent) {
      needsVpnConsent.value = true
      return@replaceScan
    }

    state.value = ReconState(ReconPhase.SCANNING, target, vpnInterferes = throughVpn)
    try {
      discoverWhileOn(target)
    } finally {
      connectivity.bindProcessToNetwork(null)

      // With "Block connections without VPN" on, this network is cut off even if the VPN leaves it alone, so no host answers.
      state.update { it.copy(phase = ReconPhase.FINISHED, vpnInterferes = throughVpn || (!isBound && it.hosts.isEmpty())) }
    }
  }

  fun stop() = replaceScan {}

  fun clear() = replaceScan { state.value = ReconState() }

  /** Ends the current scan or question first, off the main thread because a scan has about a thousand connections open. */
  private fun replaceScan(next: suspend () -> Unit) {
    val current = scanJob

    scanJob = viewModelScope.launch {
      withContext(NonCancellable + Dispatchers.Default) { current?.cancelAndJoin() }
      needsVpnConsent.value = false
      withContext(Dispatchers.Default) { next() }
    }
  }

  private suspend fun discoverWhileOn(target: LocalSubnet) = coroutineScope {
    val discovery = launch { discover(target) }
    val networkWatch = launch {
      subnet.first { it?.network != target.network }
      discovery.cancel()
    }

    discovery.join()
    networkWatch.cancel()
  }

  private suspend fun discover(target: LocalSubnet) = coroutineScope {
    val services = application.mdnsServices(target.network, MDNS_PASS_MS)
    val mdns = launch { services.collect { service -> state.update { it.copy(services = it.services + service) } } }

    coroutineScope {
      // One pass of mDNS asks for every service type, so a quick scan waits for it.
      launch { delay(MDNS_PASS_MS) }
      launch { ssdpDevices().collect { device -> updateHost(device.address) { it.copy(upnp = device) } } }
      launch { scanHosts(target).collect { host -> updateHost(host.address) { host.copy(upnp = it.upnp) } } }
    }

    mdns.cancel()
  }

  private fun updateHost(address: InetAddress, transform: (HostInfo) -> HostInfo) =
    state.update { it.copy(hosts = it.hosts + (address to transform(it.hosts[address] ?: HostInfo(address)))) }
}
