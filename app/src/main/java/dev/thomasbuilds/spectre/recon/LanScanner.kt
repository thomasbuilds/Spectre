package dev.thomasbuilds.spectre.recon

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.flow.flatMapMerge
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.ByteBuffer
import java.nio.channels.AsynchronousChannelGroup
import java.nio.channels.AsynchronousSocketChannel
import java.nio.channels.CompletionHandler
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

// More connections at once can fail with ENOBUFS.
private const val MAX_OPEN_SOCKETS = 1_024
private const val PROBE_TIMEOUT_MS = 1_500L
private const val CONNECTION_REFUSED = "Connection refused"
private const val MIN_SILENT_SHARE = 0.1
private const val REVERSE_LOOKUP_TIMEOUT_MS = 500L
private const val MAX_SHOWN_CHARS = 200
private const val MAX_RESPONSE_BYTES = 4096
private const val REVERSE_LOOKUP_THREADS = 64
private val REVERSE_LOOKUPS = Dispatchers.IO.limitedParallelism(REVERSE_LOOKUP_THREADS)

// A lookup without an answer blocks its thread for seconds, so the many hosts without open ports only get half of them.
private val PORTLESS_LOOKUPS = REVERSE_LOOKUPS.limitedParallelism(REVERSE_LOOKUP_THREADS / 2)

// The first byte of a TLS server's answer to plain HTTP.
private const val TLS_ALERT = '\u0015'
private val SSH_BANNER = Regex("(?m)^SSH-\\d[\\d.]*-(\\S+)")
private val VNC_BANNER = Regex("^RFB (\\d{3}\\.\\d{3})")

enum class BannerProbe { NONE, GREETING, HTTP, RTSP }

enum class TcpService(
  val port: Int,
  val label: String,
  val probe: BannerProbe = BannerProbe.NONE
) {
  SSH(22, "SSH", BannerProbe.GREETING),
  DNS(53, "DNS"),
  HTTP(80, "HTTP", BannerProbe.HTTP),
  NETBIOS(139, "SMB"),
  HTTPS(443, "HTTPS"),
  SMB(445, "SMB"),

  // LPD and JetDirect must not get a probe, because printers print whatever they receive there.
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
  JETDIRECT(9100, "JetDirect"),
  PLEX(32400, "Plex", BannerProbe.HTTP)
}

data class OpenPort(
  val service: TcpService,
  val banner: String?
)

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
  data class Open(
    val port: OpenPort
  ) : Answer

  data object Refused : Answer
}

@OptIn(ExperimentalCoroutinesApi::class)
internal fun scanHosts(subnet: LocalSubnet): Flow<HostInfo> {
  val addresses = subnet.hostAddresses()
  return probes(addresses)
    // The phone answers its own probes, so it only counts with an open port.
    .filterNot { it?.address == subnet.address && it.ports.isEmpty() }
    .withoutFirewall(addresses.size)
    .flatMapMerge(REVERSE_LOOKUP_THREADS) { host ->
      flow {
        emit(host)
        reverseLookup(host)?.let { emit(host.copy(hostname = it)) }
      }
    }.flowOn(Dispatchers.IO)
}

/** Emits once per address, null if no host shows there. */
@OptIn(ExperimentalCoroutinesApi::class)
private fun probes(addresses: List<InetAddress>): Flow<HostInfo?> =
  flow {
    val group = AsynchronousChannelGroup.withFixedThreadPool(1, Executors.defaultThreadFactory())
    try {
      emitAll(
        addresses.asFlow().flatMapMerge(MAX_OPEN_SOCKETS / TcpService.entries.size) { address ->
          flow { emit(group.probe(address)) }
        }
      )
    } finally {
      group.shutdownNow()
    }
  }

/**
 * A firewall that refuses for every address looks like a network full of hosts without open ports. Such hosts are held
 * back until enough addresses stay silent.
 */
private fun Flow<HostInfo?>.withoutFirewall(addressCount: Int): Flow<HostInfo> =
  flow {
    val refusing = mutableListOf<HostInfo>()
    var silent = 0
    collect { host ->
      when {
        host == null -> silent++
        host.ports.isEmpty() -> refusing += host
        else -> emit(host)
      }
      if (silent > addressCount * MIN_SILENT_SHARE) {
        refusing.forEach { emit(it) }
        refusing.clear()
      }
    }
  }

private suspend fun AsynchronousChannelGroup.probe(address: InetAddress): HostInfo? {
  val answers = coroutineScope { TcpService.entries.map { async { answer(address, it) } }.awaitAll() }
  val ports = answers.filterIsInstance<Answer.Open>().map { it.port }
  // A few refusals prove nothing: a firewall that rejects with ICMP may only do so once a second, for any address.
  val refuses = answers.count { it == Answer.Refused } >= answers.size / 2
  return if (ports.isNotEmpty() || refuses) HostInfo(address, ports = ports) else null
}

private suspend fun AsynchronousChannelGroup.answer(
  address: InetAddress,
  service: TcpService
): Answer? =
  try {
    AsynchronousSocketChannel.open(this).use { channel ->
      if (channel.connects(InetSocketAddress(address, service.port))) {
        Answer.Open(OpenPort(service, channel.banner(service.probe, address)))
      } else {
        null
      }
    }
  } catch (e: IOException) {
    // Android throws the same exception type when it blocks the connection itself.
    if (e.message == CONNECTION_REFUSED) Answer.Refused else null
  }

private suspend fun AsynchronousSocketChannel.connects(address: InetSocketAddress): Boolean =
  withTimeoutOrNull(PROBE_TIMEOUT_MS) {
    await<Void?> { connect(address, null, it) }
    true
  } == true

private suspend fun AsynchronousSocketChannel.banner(
  probe: BannerProbe,
  address: InetAddress
): String? {
  val request =
    when (probe) {
      BannerProbe.NONE -> return null
      BannerProbe.GREETING -> null
      BannerProbe.HTTP -> "GET / HTTP/1.0\r\nHost: ${address.hostAddress}\r\nUser-Agent: Spectre-Recon\r\nConnection: close\r\n\r\n"
      BannerProbe.RTSP -> "OPTIONS * RTSP/1.0\r\nCSeq: 1\r\n\r\n"
    }
  return exchange(request).let { fingerprint(it) ?: firstLine(it) }?.printable()
}

/** Text from another device, shortened and without control characters. Null if nothing is left to show. */
internal fun String.printable(): String? = filterNot(Char::isISOControl).trim().take(MAX_SHOWN_CHARS).ifEmpty { null }

/** Reads the headers that answer [request], or a greeting line without one. Keeps what arrived if the rest does not. */
private suspend fun AsynchronousSocketChannel.exchange(request: String?): String {
  val end = if (request == null) "\n" else "\r\n\r\n"
  val buffer = ByteBuffer.allocate(MAX_RESPONSE_BYTES)
  var response = ""
  try {
    withTimeoutOrNull(PROBE_TIMEOUT_MS) {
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
  if (protocol == "http" || protocol == "rtsp") return listOfNotNull(protocol, serverHeader(response)).joinToString(" · ")
  return SSH_BANNER.find(response)?.let { "ssh · ${it.groupValues[1]}" }
    ?: VNC_BANNER.find(response)?.let { "vnc · ${it.groupValues[1]}" }
}

private fun serverHeader(response: String): String? =
  response
    .lineSequence()
    .drop(1)
    .takeWhile { it.isNotEmpty() }
    .firstOrNull { it.startsWith("Server:", ignoreCase = true) }
    ?.substringAfter(':')
    ?.trim()
    ?.takeIf { it.isNotEmpty() }

private fun firstLine(response: String): String? = response.lineSequence().first().takeUnless { it.startsWith(TLS_ALERT) }

private suspend fun reverseLookup(host: HostInfo): String? =
  withTimeoutOrNull(REVERSE_LOOKUP_TIMEOUT_MS) {
    suspendCancellableCoroutine { continuation ->
      val lookups = if (host.ports.isEmpty()) PORTLESS_LOOKUPS else REVERSE_LOOKUPS
      lookups.asExecutor().execute {
        if (continuation.isActive) continuation.resume(host.address.canonicalHostName.takeIf { it != host.address.hostAddress })
      }
    }
  }

@IgnorableReturnValue
private suspend fun <T> await(start: (CompletionHandler<T, Any?>) -> Unit): T =
  suspendCancellableCoroutine { continuation ->
    start(
      object : CompletionHandler<T, Any?> {
        override fun completed(
          result: T,
          attachment: Any?
        ) = continuation.resume(result)

        override fun failed(
          exc: Throwable,
          attachment: Any?
        ) = continuation.resumeWithException(exc)
      }
    )
  }
