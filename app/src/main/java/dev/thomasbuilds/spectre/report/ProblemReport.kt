package dev.thomasbuilds.spectre.report

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.location.LocationManager
import android.net.wifi.WifiManager
import android.os.Build
import android.telephony.CellInfo
import dev.thomasbuilds.spectre.bluetooth.BluetoothKind
import dev.thomasbuilds.spectre.bluetooth.BluetoothSignal
import dev.thomasbuilds.spectre.core.LOG_TAG
import dev.thomasbuilds.spectre.core.Source
import dev.thomasbuilds.spectre.gnss.GnssSignal
import dev.thomasbuilds.spectre.monitor.ScanState
import dev.thomasbuilds.spectre.monitor.headline
import dev.thomasbuilds.spectre.ui.kit.counted
import dev.thomasbuilds.spectre.wifi.isFtmResponder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.InputStream
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.seconds

private const val LISTED_ACCESS_POINTS = 20
private const val LISTED_EXITS = 5
private const val LISTED_LOG_LINES = 150
private val READY_TIMEOUT = 10.seconds

// GitHub refuses issues with more than 65,536 characters.
private const val MAX_LENGTH = 60_000

// Quoted text, MAC, IPv6, and IPv4 addresses, and the app's keys for cells. Error messages can contain any of them.
private val PRIVATE_TEXT =
  Regex("\"[^\"]*\"|[0-9A-FX]{0,4}(:[0-9A-FX]{0,4}){3,}|\\d+(\\.\\d+){3}|\\w+-\\w+@\\w+", RegexOption.IGNORE_CASE)

/** Reports become public, so nothing in them tells who someone is or where exactly. */
internal suspend fun Context.problemReport(states: StateFlow<ScanState>): String {
  val state = withTimeoutOrNull(READY_TIMEOUT) { states.first { it.isReady } } ?: states.value
  val ids = CellIds()

  return withContext(Dispatchers.IO) {
    listOf(
      section("Phone") { phone() },
      section("Sources") { state.sources() },
      section("Last exits of the app") { exits() },
      section("Last crashes") { log("AndroidRuntime:E") },
      section("Recent warnings") { log("$LOG_TAG:W") },
      section("Cells from Android") { androidCells(ids) },
      section("Signal strength from Android") { signalStrengths() },
      section("Cells in Spectre") { state.cellular.signals.map { it.facts(ids) } },
      section("Strongest access points from Android") { androidAccessPoints() },
      section("Bluetooth devices in Spectre") { state.bluetooth.signals.counts() },
      section("Satellites in Spectre") { state.gnss.signals.constellations() }
    ).joinToString("\n\n").replace(CellInfo.UNAVAILABLE.toString(), "?").take(MAX_LENGTH)
  }
}

private val ScanState.isReady: Boolean get() = Source.entries.all { this[it].ready }

/** A section that fails can be the very problem to report. */
private fun section(title: String, lines: () -> List<String>): String {
  val content = try {
    lines()
  } catch (e: Exception) {
    listOf(e.toString().withoutPrivateText())
  }

  return "$title\n${content.ifEmpty { listOf("None") }.joinToString("\n")}"
}

private fun String.withoutPrivateText(): String = replace(PRIVATE_TEXT, "[hidden]")

private fun Context.phone(): List<String> {
  val app = packageManager.getPackageInfo(packageName, 0)
  val screen = resources.configuration

  // Android gives it once per SIM slot.
  val modem = Build.getRadioVersion()?.substringBefore(',')

  // Not Build.DISPLAY, which has the name of whoever built a custom ROM.
  return listOf(
    "Spectre ${app.versionName} (${app.longVersionCode}), ${LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS)}",
    "${Build.MANUFACTURER} ${Build.MODEL} (${Build.PRODUCT})",
    "Android ${Build.VERSION.RELEASE_OR_CODENAME} (API ${Build.VERSION.SDK_INT}), ${Build.ID} ${Build.TYPE}, patch ${Build.VERSION.SECURITY_PATCH}",
    "Chip ${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL}, modem $modem",
    "GNSS chip ${getSystemService(LocationManager::class.java)?.gnssHardwareModelName}",
    "Screen ${screen.screenWidthDp} x ${screen.screenHeightDp} dp, font scale ${screen.fontScale}"
  )
}

private fun ScanState.sources(): List<String> = Source.entries.map { source ->
  val state = this[source]

  listOfNotNull(
    "${source.title}: ${state.status}",
    if (state.ready) "ready" else "not ready",
    state.signals.size.counted("signal"),
    "${state.signals.count { it.isStale }} stale",
    "throttled".takeIf { state.isThrottled },
    state.modemLabel
  ).joinToString()
} + "${exposure.total.headline} (${exposure.sources.entries.joinToString { (source, part) -> "${source.title} ${part.dbm}" }})"

@SuppressLint("MissingPermission")
private fun Context.androidAccessPoints(): List<String> = getSystemService(WifiManager::class.java)?.scanResults.orEmpty()
  .sortedByDescending { it.level }
  .take(LISTED_ACCESS_POINTS)
  .map {
    "${it.level} dBm, ${it.frequency} MHz, width ${it.channelWidth}, center ${it.centerFreq0} ${it.centerFreq1}, " +
      "standard ${it.wifiStandard}, ranging ${it.isFtmResponder}, ${it.capabilities}"
  }

private fun List<BluetoothSignal>.counts(): List<String> {
  if (isEmpty()) return emptyList()
  val advertising = mapNotNull { it.advertisement }.groupBy { it.addressType }.map { (addressType, devices) ->
    "BLE, ${addressType?.label}: ${devices.size}, connectable ${devices.count { it.seenConnectable }}, " +
      "PHYs ${devices.groupingBy { it.primaryPhy?.label }.eachCount()}"
  }

  val levels = mapNotNull { it.rssi }

  return advertising +
    "Classic: ${count { BluetoothKind.CLASSIC in it.kinds }}, connected ${count { it.isConnected }}, paired ${count { it.isBonded }}" +
    "RSSI ${levels.minOrNull()} to ${levels.maxOrNull()} dBm"
}

private fun List<GnssSignal>.constellations(): List<String> = groupBy { it.constellation }.map { (constellation, satellites) ->
  val bands = satellites.flatMap { it.bands }

  "${constellation.label}: ${satellites.size}, used in fix ${satellites.count { satellite -> satellite.bands.any { it.usedInFix } }}, " +
    "range rates ${satellites.count { it.rangeRateMps != null }}, bands ${bands.groupingBy { it.name }.eachCount()}, " +
    "C/N0 ${bands.minOf { it.cn0DbHz }.roundToInt()} to ${bands.maxOf { it.cn0DbHz }.roundToInt()} dB-Hz"
}

private fun Context.exits(): List<String> {
  val activities = checkNotNull(getSystemService(ActivityManager::class.java))
  val exits = activities.getHistoricalProcessExitReasons(null, 0, LISTED_EXITS)

  // If the app froze and recovered, Android adds the trace to its next exit. Native crashes have one that isn't text.
  val trace = exits.filterNot { it.reason == ApplicationExitInfo.REASON_CRASH_NATIVE }.firstNotNullOfOrNull { it.traceInputStream }
  return exits.map { it.toString().withoutPrivateText() } + trace?.mainThread().orEmpty()
}

private fun InputStream.mainThread(): List<String> =
  bufferedReader().useLines { lines -> lines.dropWhile { !it.startsWith("\"main\"") }.takeWhile { it.isNotBlank() }.toList() }

/** Android only gives an app its own entries, also those from before a crash. */
private fun log(filter: String): List<String> = ProcessBuilder("logcat", "-d", "-v", "time", "-s", filter)
  .redirectErrorStream(true)
  .start()
  .inputStream
  .bufferedReader()
  .useLines { lines -> lines.filterNot { it.startsWith("---------") }.toList() }
  .takeLast(LISTED_LOG_LINES)
  .map { it.withoutPrivateText() }
