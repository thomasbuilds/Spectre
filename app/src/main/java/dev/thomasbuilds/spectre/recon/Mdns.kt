package dev.thomasbuilds.spectre.recon

import android.content.Context
import android.net.Network
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.util.Log
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds

private const val TAG = "Mdns"

// Android 12 to 14 can refuse an eleventh.
private const val MAX_CONCURRENT_BROWSES = 10

/** How long it takes to browse for every service type once. */
internal val MDNS_PASS = 8.seconds

private val SERVICE_TYPES = listOf(
  "_http._tcp",
  "_https._tcp",
  "_ssh._tcp",
  "_printer._tcp",
  "_ipp._tcp",
  "_ipps._tcp",
  "_airplay._tcp",
  "_raop._tcp",
  "_companion-link._tcp",
  "_googlecast._tcp",
  "_spotify-connect._tcp",
  "_hap._tcp",
  "_apple-mobdev2._tcp",
  "_smb._tcp",
  "_afpovertcp._tcp",
  "_workstation._tcp",
  "_device-info._tcp", // Samba announces it as a service of its own
  "_plexmediasvr._tcp",
  "_googlerpc._tcp"
)

data class MdnsService(val name: String, val type: String)

/** Browses for every type once per [MDNS_PASS], over and over. Before Android 13 this can't be limited to [network]. */
internal fun Context.mdnsServices(network: Network): Flow<MdnsService> = channelFlow {
  val nsd = checkNotNull(getSystemService(NsdManager::class.java))

  // Android 12 and some Android 13 phones filter out mDNS answers unless the app holds this.
  val multicastLock = getSystemService(WifiManager::class.java)?.createMulticastLock(TAG)
  multicastLock?.acquire()
  try {
    val batches = SERVICE_TYPES.chunked(MAX_CONCURRENT_BROWSES)

    // In a plain flow, the timeout could interrupt emit(), and the next emit() would then throw.
    while (true) {
      for (batch in batches) {
        withTimeoutOrNull(MDNS_PASS / batches.size) { nsd.browse(batch, network).collect { send(it) } }
      }
    }
  } finally {
    multicastLock?.release()
  }
}

private fun NsdManager.browse(types: List<String>, network: Network): Flow<MdnsService> = callbackFlow {
  val listeners = types.associateWith {
    object : NsdManager.DiscoveryListener {
      override fun onServiceFound(info: NsdServiceInfo) {
        val name = info.serviceName.printable() ?: return
        trySend(MdnsService(name, info.serviceType.removeSuffix(".")))
      }

      override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
        Log.w(TAG, "Browsing $serviceType failed with code $errorCode")
      }

      override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit

      override fun onDiscoveryStarted(serviceType: String) = Unit

      override fun onDiscoveryStopped(serviceType: String) = Unit

      override fun onServiceLost(info: NsdServiceInfo) = Unit
    }
  }

  try {
    listeners.forEach { (type, listener) ->
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        discoverServices(type, NsdManager.PROTOCOL_DNS_SD, network, Runnable::run, listener)
      } else {
        discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener)
      }
    }

    awaitClose()
  } finally {
    listeners.values.forEach(::stopBrowsing)
  }
}.buffer(Channel.UNLIMITED)

private fun NsdManager.stopBrowsing(listener: NsdManager.DiscoveryListener) {
  try {
    stopServiceDiscovery(listener)
  } catch (_: IllegalArgumentException) {
  }
}
