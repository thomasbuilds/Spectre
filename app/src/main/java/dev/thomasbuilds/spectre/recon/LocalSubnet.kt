package dev.thomasbuilds.spectre.recon

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.RouteInfo
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.net.Inet4Address
import java.net.InetAddress
import java.nio.ByteBuffer

private const val WIDEST_SCANNED_PREFIX = 22
private const val NARROWEST_SCANNABLE_PREFIX = 30

@Immutable
data class LocalSubnet(
  val network: Network,
  val address: Inet4Address,
  val prefixLength: Int,
  val gateway: InetAddress?,
  val interfaceName: String?
) {
  val isScannable: Boolean get() = prefixLength <= NARROWEST_SCANNABLE_PREFIX
  val isScannedInFull: Boolean get() = scannedPrefixLength == prefixLength
  val range: String get() = cidr(prefixLength)
  val scannedRange: String get() = cidr(scannedPrefixLength)

  private val scannedPrefixLength: Int get() = prefixLength.coerceAtLeast(WIDEST_SCANNED_PREFIX)

  /** The hosts of the scanned range, and the gateway, which can be outside it. */
  fun hostAddresses(): List<InetAddress> {
    if (!isScannable) return emptyList()
    return (listOfNotNull(gateway) + block(scannedPrefixLength).drop(1).dropLast(1).map { it.toAddress() }).distinct()
  }

  /** Android hands out a new [network] on every reconnect, so only the addresses tell. */
  fun isSameNetworkAs(other: LocalSubnet): Boolean =
    address == other.address && prefixLength == other.prefixLength && gateway == other.gateway

  private fun cidr(prefixLength: Int): String = "${block(prefixLength).first.toAddress().hostAddress}/$prefixLength"

  private fun block(prefixLength: Int): IntRange {
    val ip = ByteBuffer.wrap(address.address).int
    val mask = (-1L shl (32 - prefixLength)).toInt()
    return (ip and mask)..(ip or mask.inv())
  }
}

private fun Int.toAddress(): InetAddress = InetAddress.getByAddress(ByteBuffer.allocate(4).putInt(this).array())

internal val InetAddress.sortKey: UInt get() = ByteBuffer.wrap(address).int.toUInt()

internal fun Context.localSubnets(): Flow<LocalSubnet?> =
  callbackFlow {
    val connectivity = checkNotNull(getSystemService(ConnectivityManager::class.java))
    var current: Network? = null
    val callback =
      object : ConnectivityManager.NetworkCallback() {
        override fun onLinkPropertiesChanged(
          network: Network,
          linkProperties: LinkProperties
        ) {
          current = network
          trySend(linkProperties.toLocalSubnet(network))
        }

        override fun onLost(network: Network) {
          if (network != current) return
          current = null
          trySend(null)
        }
      }
    val request =
      NetworkRequest
        .Builder()
        .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
        .addTransportType(NetworkCapabilities.TRANSPORT_ETHERNET)
        .build()
    trySend(null)
    connectivity.registerBestMatchingNetworkCallback(request, callback, Handler(Looper.getMainLooper()))
    awaitClose { connectivity.unregisterNetworkCallback(callback) }
  }

private fun LinkProperties.toLocalSubnet(network: Network): LocalSubnet? {
  val ipv4 = linkAddresses.firstOrNull { it.address is Inet4Address } ?: return null
  return LocalSubnet(
    network = network,
    address = ipv4.address as Inet4Address,
    prefixLength = ipv4.prefixLength,
    gateway = routes.firstOrNull { it.isDefaultRoute && it.hasGateway() && it.gateway is Inet4Address }?.gateway,
    interfaceName = interfaceName
  )
}

/** Whether a VPN takes the traffic to [address]. The most specific route decides. */
internal fun ConnectivityManager.vpnCarries(address: InetAddress): Boolean {
  val network = activeNetwork ?: return false
  if (getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) != true) return false
  val routes = getLinkProperties(network)?.routes.orEmpty().filter { it.matches(address) }
  val route = routes.maxByOrNull { it.destination.prefixLength } ?: return false
  // Since Android 13 a VPN can also have routes for what it leaves out.
  return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || route.type == RouteInfo.RTN_UNICAST
}
