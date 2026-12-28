package dev.thomasbuilds.spectre.recon

import androidx.compose.runtime.Immutable
import dev.thomasbuilds.spectre.core.elapsedRealtime
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.flow.flatMapMerge
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NoRouteToHostException
import java.nio.ByteBuffer
import java.nio.channels.AsynchronousChannelGroup
import java.nio.channels.AsynchronousSocketChannel
import java.nio.channels.CompletionHandler
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private const val MAX_PORT_PROBES = 1_024
private val PROBE_TIMEOUT = 1.5.seconds

// If nobody has an address, connecting to it fails within about 3 seconds, because nobody answers the phone's 3 ARP requests.
private val ARP_TIMEOUT = 4.seconds

// Access points keep about 128 broadcasts for sleeping devices, and Linux only reports about 50 of these errors at once.
private val ARP_SPACING = 10.milliseconds

private val REVERSE_LOOKUP_TIMEOUT = 500.milliseconds
private const val CONNECTION_REFUSED = "Connection refused"
private const val MIN_WEAKER_SHARE = 0.1
private const val MAX_SHOWN_CHARS = 200
private const val MAX_RESPONSE_BYTES = 4096
private const val REVERSE_LOOKUP_THREADS = 64
private val reverseLookups = Dispatchers.IO.limitedParallelism(REVERSE_LOOKUP_THREADS)

// An unanswered lookup blocks its thread for seconds, so half stay free for hosts with open ports.
private val portlessLookups = reverseLookups.limitedParallelism(REVERSE_LOOKUP_THREADS / 2)

private const val TLS_ALERT = '\u0015'
private val SSH_BANNER = Regex("(?m)^SSH-\\d[\\d.]*-(\\S+)")
private val VNC_BANNER = Regex("^RFB (\\d{3}\\.\\d{3})")

enum class BannerProbe { NONE, GREETING, HTTP, RTSP }

enum class TcpService(val port: Int, val label: String, val probe: BannerProbe = BannerProbe.NONE) {
  SSH(22, "SSH", BannerProbe.GREETING),
  DNS(53, "DNS"),
  HTTP(80, "HTTP", BannerProbe.HTTP),
  NETBIOS(139, "SMB"),
  HTTPS(443, "HTTPS"),
  SMB(445, "SMB"),
  LPD(515, "LPD"),
  AFP(548, "AFP"),
  RTSP(554, "RTSP", BannerProbe.RTSP),
  IPP(631, "IPP", BannerProbe.HTTP),
  SSDP(1900, "SSDP", BannerProbe.HTTP),
  NFS(2049, "NFS"),
  RDP(3389, "RDP"),
  UPNP(5000, "UPnP", BannerProbe.HTTP),
  MDNS(5353, "mDNS"),
  VNC(5900, "VNC", BannerProbe.GREETING),
  HTTP_ALT(8000, "HTTP-alt", BannerProbe.HTTP),
  CHROMECAST(8008, "Chromecast", BannerProbe.HTTP),
  HTTP_PROXY(8080, "HTTP-proxy", BannerProbe.HTTP),
  HTTPS_ALT(8443, "HTTPS-alt", BannerProbe.HTTP),

  // No probe, because printers print whatever they receive there.
  JETDIRECT(9100, "JetDirect"),

  PLEX(32400, "Plex", BannerProbe.HTTP)
}

data class OpenPort(val service: TcpService, val banner: String?)

@Immutable
data class HostInfo(
  val address: InetAddress,
  val hostname: String? = null,
  val ports: List<OpenPort> = emptyList(),
  val upnp: SsdpDevice? = null
) {
  val ip: String get() = address.hostAddress.orEmpty()
}

private sealed interface Answer {
  data class Open(val port: OpenPort) : Answer

  data object Refused : Answer
}

/** From the weakest answer to the strongest. */
private enum class Presence { ABSENT, SILENT, REFUSING, OPEN }

private class Probe(val host: HostInfo, val presence: Presence)

@OptIn(ExperimentalCoroutinesApi::class)
internal fun scanHosts(subnet: LocalSubnet): Flow<HostInfo> {
  val addresses = subnet.hostAddresses()

  return probes(addresses)
    // The phone answers its own probes.
    .filterNot { it.host.address == subnet.address && it.presence != Presence.OPEN }
    .withoutPhantoms(addresses.size)
    .flatMapMerge(REVERSE_LOOKUP_THREADS) { host ->
      flow {
        emit(host)
        reverseLookup(host)?.let { emit(host.copy(hostname = it)) }
      }
    }.flowOn(Dispatchers.IO)
}

private fun probes(addresses: List<InetAddress>): Flow<Probe> = channelFlow {
  val group = AsynchronousChannelGroup.withFixedThreadPool(1, Executors.defaultThreadFactory())
  val portScans = Semaphore(MAX_PORT_PROBES / TcpService.entries.size)

  try {
    coroutineScope {
      for (address in addresses) {
        // Undispatched, so that the connections really start one by one.
        launch(start = CoroutineStart.UNDISPATCHED) {
          send(if (group.isTaken(address)) portScans.withPermit { group.probe(address) } else Probe(HostInfo(address), Presence.ABSENT))
        }

        delay(ARP_SPACING)
      }
    }
  } finally {
    group.shutdownNow()
  }
}

/** Some routers and firewalls answer for every address. Without an open port, a device only counts if enough addresses answered less. */
private fun Flow<Probe>.withoutPhantoms(addressCount: Int): Flow<HostInfo> = flow {
  val unproven = mutableListOf<Probe>()
  val counts = IntArray(Presence.entries.size)

  collect { probe ->
    counts[probe.presence.ordinal]++
    when (probe.presence) {
      Presence.ABSENT -> {}
      Presence.SILENT, Presence.REFUSING -> unproven += probe
      Presence.OPEN -> emit(probe.host)
    }

    val proven = unproven.filter { counts.take(it.presence.ordinal).sum() > addressCount * MIN_WEAKER_SHARE }
    unproven -= proven
    proven.forEach { emit(it.host) }
  }
}

private suspend fun AsynchronousChannelGroup.isTaken(address: InetAddress): Boolean {
  val target = InetSocketAddress(address, TcpService.HTTP.port)

  // Linux drops some of these errors when many occur at once, so silence only counts the second time.
  repeat(2) {
    val startedAt = elapsedRealtime()

    try {
      val isConnected = AsynchronousSocketChannel.open(this).use { it.connects(target, ARP_TIMEOUT) }
      if (isConnected) return true
    } catch (_: NoRouteToHostException) {
      // A firewall can cause the same error, but at once.
      return elapsedRealtime() - startedAt < 1.seconds
    } catch (e: IOException) {
      return e.message == CONNECTION_REFUSED
    }
  }

  return true
}

private suspend fun AsynchronousChannelGroup.probe(address: InetAddress): Probe {
  val answers = coroutineScope { TcpService.entries.map { async { answer(address, it) } }.awaitAll() }
  val ports = answers.filterIsInstance<Answer.Open>().map { it.port }

  return Probe(
    HostInfo(address, ports = ports),
    when {
      ports.isNotEmpty() -> Presence.OPEN

      // A firewall that rejects with ICMP may only do so once a second, for any address.
      answers.count { it == Answer.Refused } >= answers.size / 2 -> Presence.REFUSING

      else -> Presence.SILENT
    }
  )
}

private suspend fun AsynchronousChannelGroup.answer(address: InetAddress, service: TcpService): Answer? = try {
  AsynchronousSocketChannel.open(this).use { channel ->
    if (channel.connects(InetSocketAddress(address, service.port), PROBE_TIMEOUT)) {
      Answer.Open(OpenPort(service, channel.banner(service.probe, address)))
    } else {
      null
    }
  }
} catch (e: IOException) {
  // Android throws the same exception type when it blocks the connection itself.
  if (e.message == CONNECTION_REFUSED) Answer.Refused else null
}

private suspend fun AsynchronousSocketChannel.connects(address: InetSocketAddress, timeout: Duration): Boolean =
  withTimeoutOrNull(timeout) {
    await<Void?> { connect(address, null, it) }
    true
  } == true

private suspend fun AsynchronousSocketChannel.banner(probe: BannerProbe, address: InetAddress): String? {
  val request = when (probe) {
    BannerProbe.NONE -> return null
    BannerProbe.GREETING -> null
    BannerProbe.HTTP -> "GET / HTTP/1.0\r\nHost: ${address.hostAddress}\r\nUser-Agent: Spectre-Recon\r\nConnection: close\r\n\r\n"
    BannerProbe.RTSP -> "OPTIONS * RTSP/1.0\r\nCSeq: 1\r\n\r\n"
  }

  return exchange(request).let { fingerprint(it) ?: firstLine(it) }?.printable()
}

internal fun String.printable(): String? = filterNot(Char::isISOControl).trim().take(MAX_SHOWN_CHARS).ifEmpty { null }

private suspend fun AsynchronousSocketChannel.exchange(request: String?): String {
  val end = if (request == null) "\n" else "\r\n\r\n"
  val buffer = ByteBuffer.allocate(MAX_RESPONSE_BYTES)
  var response = ""

  try {
    withTimeoutOrNull(PROBE_TIMEOUT) {
      if (request != null) await<Int> { write(ByteBuffer.wrap(request.toByteArray(Charsets.US_ASCII)), null, it) }
      while (end !in response && buffer.hasRemaining() && await<Int> { read(buffer, null, it) } > 0) {
        response = String(buffer.array(), 0, buffer.position(), Charsets.ISO_8859_1)
      }
    }
  } catch (_: IOException) {
  }

  return response
}

private fun fingerprint(response: String): String? {
  val protocol = response.substringBefore('/').lowercase()
  if (protocol == "http" || protocol == "rtsp") return listOfNotNull(protocol, response.httpHeader("Server")).joinToString(" · ")

  return SSH_BANNER.find(response)?.let { "ssh · ${it.groupValues[1]}" }
    ?: VNC_BANNER.find(response)?.let { "vnc · ${it.groupValues[1]}" }
}

internal fun String.httpHeader(name: String): String? = lineSequence()
  .drop(1)
  .takeWhile { it.isNotEmpty() }
  .firstOrNull { it.startsWith("$name:", ignoreCase = true) }
  ?.substringAfter(':')
  ?.printable()

private fun firstLine(response: String): String? = response.lineSequence().first().takeUnless { it.startsWith(TLS_ALERT) }

private suspend fun reverseLookup(host: HostInfo): String? = withTimeoutOrNull(REVERSE_LOOKUP_TIMEOUT) {
  suspendCancellableCoroutine { continuation ->
    val lookups = if (host.ports.isEmpty()) portlessLookups else reverseLookups

    lookups.asExecutor().execute {
      if (continuation.isActive) continuation.resume(host.address.canonicalHostName.takeIf { it != host.address.hostAddress })
    }
  }
}

@IgnorableReturnValue
private suspend fun <T> await(start: (CompletionHandler<T, Any?>) -> Unit): T = suspendCancellableCoroutine { continuation ->
  start(
    object : CompletionHandler<T, Any?> {
      override fun completed(result: T, attachment: Any?) = continuation.resume(result)

      override fun failed(exc: Throwable, attachment: Any?) = continuation.resumeWithException(exc)
    }
  )
}
