package dev.thomasbuilds.spectre.bluetooth

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import android.os.PowerManager
import dev.thomasbuilds.spectre.bluetooth.gatt.shortUuid
import dev.thomasbuilds.spectre.core.OuiLookup
import dev.thomasbuilds.spectre.core.Source
import dev.thomasbuilds.spectre.core.SourceState
import dev.thomasbuilds.spectre.core.SourceStatus
import dev.thomasbuilds.spectre.core.callbackExecutor
import dev.thomasbuilds.spectre.core.elapsedRealtime
import dev.thomasbuilds.spectre.core.hasPermission
import dev.thomasbuilds.spectre.core.nameTable
import dev.thomasbuilds.spectre.core.statusFlow
import dev.thomasbuilds.spectre.core.ticker
import dev.thomasbuilds.spectre.core.whileOk
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import java.io.IOException
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private val WARMUP = 6.seconds
private val PUBLISH_INTERVAL = 5.seconds
private val ARRIVAL_PUBLISH_SPACING = 250.milliseconds
private val WATCHDOG_INTERVAL = 3.seconds

// Android silently ignores a sixth scan start within 30 seconds, so a stalled scan can't be renewed any sooner.
private val STALL_TIMEOUT = 6.seconds

// A scan without any result yet may just have nothing around, so it gets more time.
private val FIRST_RESULT_TIMEOUT = 30.seconds

// After 10 minutes (30 before Android 14), a scan only gets what other apps' scans find.
private val MAX_SCAN_AGE = 9.minutes

private val STALE_AFTER = 30.seconds
private const val MAX_TRACKED_DEVICES = 10_000
private const val MIN_SAMPLES_FOR_DISTANCE = 3
private val PLAUSIBLE_RSSI_DBM = -127..-1

// Scanning works without BLUETOOTH_CONNECT. Only cached names, paired devices, GATT, and the prompt to turn Bluetooth on need it.
private val SCAN_PERMISSIONS = Source.BLUETOOTH.permissions - Manifest.permission.BLUETOOTH_CONNECT

class BluetoothSource(private val context: Context, private val oui: OuiLookup) {
  private val adapter: BluetoothAdapter? = context.getSystemService(BluetoothManager::class.java)?.adapter
  private val power = checkNotNull(context.getSystemService(PowerManager::class.java))
  private val companies by lazy { context.nameTable("cid.txt") }
  private val hasConnectPermission: Boolean get() = context.hasPermission(Manifest.permission.BLUETOOTH_CONNECT)

  fun states(): Flow<SourceState<BluetoothSignal>> = flow {
    val history = History()

    emitAll(
      context
        .statusFlow(SCAN_PERMISSIONS, BluetoothAdapter.ACTION_STATE_CHANGED) { radioStatus() }
        .whileOk(Source.BLUETOOTH, WARMUP) { session(checkNotNull(adapter), history, okSince = elapsedRealtime()) }
    )
  }

  private fun radioStatus(): SourceStatus = when {
    adapter == null -> SourceStatus.UNSUPPORTED
    !adapter.isEnabled -> SourceStatus.RADIO_OFF
    else -> SourceStatus.OK
  }

  private class Device(
    val result: ScanResult,
    val name: String?,
    val averagePower: AveragePower,
    val ibeacon: IBeacon?,
    val manufacturers: List<Manufacturer>,
    val samples: Int,
    val firstSeenAt: Duration,
    val lastSeenAt: Duration,
    val seenConnectable: Boolean,
    val seenNonConnectable: Boolean
  ) {
    var built: BluetoothSignal? = null
  }

  private inner class History {
    private val devices = LinkedHashMap<String, Device>()

    /** Returns whether the device is new or was stale. */
    fun record(result: ScanResult, freshSince: Duration): Boolean {
      if (result.rssi !in PLAUSIBLE_RSSI_DBM) return false
      val address = result.device.address
      val previous = devices.remove(address)
      devices[address] = result.toDevice(previous)
      while (devices.size > MAX_TRACKED_DEVICES) devices.remove(devices.keys.first())
      return previous == null || previous.lastSeenAt < freshSince
    }

    fun signals(bonded: Set<String>, freshSince: Duration): List<BluetoothSignal> =
      devices.map { (address, device) -> device.currentSignal(isBonded = address in bonded, isStale = device.lastSeenAt < freshSince) }

    private fun Device.currentSignal(isBonded: Boolean, isStale: Boolean): BluetoothSignal =
      built?.takeIf { it.isBonded == isBonded && it.isStale == isStale } ?: buildSignal(isBonded, isStale).also { built = it }

    private fun Device.buildSignal(isBonded: Boolean, isStale: Boolean): BluetoothSignal {
      val record = result.scanRecord
      val addressType = result.device.bleAddressType()

      return BluetoothSignal(
        device = result.device,
        name = name,
        rssi = averagePower.dbm.roundToInt(),
        distanceMeters = if (samples < MIN_SAMPLES_FOR_DISTANCE) {
          null
        } else {
          estimatedDistanceMeters(averagePower.dbm, ibeacon?.rssiAtOneMeterDbm)
        },
        vendor = if (addressType == null || addressType == BleAddressType.PUBLIC) oui.vendor(result.device.address) else null,
        addressType = addressType,
        seenConnectable = seenConnectable,
        seenNonConnectable = seenNonConnectable,
        isBonded = isBonded,
        txPowerDbm = record?.txPowerLevel?.takeIf { it != Int.MIN_VALUE },
        ibeacon = ibeacon,
        primaryPhy = result.primaryPhy.toBlePhy(),
        secondaryPhy = result.secondaryPhy.toBlePhy(),
        serviceUuids = record?.serviceUuids.orEmpty().map { shortUuid(it.uuid) },
        serviceDataCount = record?.serviceData?.size ?: 0,
        manufacturers = manufacturers,
        appleTypes = record?.appleTypes().orEmpty(),
        googleType = record?.googleType(),
        microsoftType = record?.microsoftType(),
        advertiseFlags = record?.advertiseFlags?.takeIf { it >= 0 },
        advertisementHex = record?.advertisementHex(companies),
        firstSeenAt = firstSeenAt,
        isStale = isStale
      )
    }

    private fun ScanResult.toDevice(previous: Device?): Device {
      val now = elapsedRealtime()

      return Device(
        result = this,
        name = advertisedName ?: if (previous != null) previous.name else device.cachedName(),
        averagePower = previous?.let { it.averagePower.plus(rssi, now - it.lastSeenAt) } ?: AveragePower(rssi),
        ibeacon = scanRecord?.ibeacon() ?: previous?.ibeacon,
        manufacturers = scanRecord?.manufacturers(companies).orEmpty().ifEmpty { previous?.manufacturers.orEmpty() },
        samples = (previous?.samples ?: 0) + 1,
        firstSeenAt = previous?.firstSeenAt ?: now,
        lastSeenAt = now,
        seenConnectable = previous?.seenConnectable == true || isConnectable,
        seenNonConnectable = previous?.seenNonConnectable == true || !isConnectable
      )
    }
  }

  @SuppressLint("MissingPermission")
  private fun session(adapter: BluetoothAdapter, history: History, okSince: Duration): Flow<SourceState<BluetoothSignal>> = channelFlow {
    val scanner = checkNotNull(adapter.bluetoothLeScanner)
    val settings = scanSettings(adapter)
    val executor = callbackExecutor()
    val arrivals = Channel<Unit>(Channel.CONFLATED)
    var startedAt = Duration.ZERO
    var lastResultAt: Duration? = null

    // Devices have to be heard again after Bluetooth or location was off, but not after a failed scan.
    fun freshSince(): Duration = maxOf(elapsedRealtime() - STALE_AFTER, okSince)

    val callback = object : ScanCallback() {
      override fun onScanResult(callbackType: Int, result: ScanResult) {
        executor.execute {
          val isFirstResult = lastResultAt == null
          lastResultAt = elapsedRealtime()
          if (history.record(result, freshSince()) || isFirstResult) arrivals.trySend(Unit)
        }
      }

      override fun onScanFailed(errorCode: Int) {
        close(IOException("Scan failed with error $errorCode"))
      }
    }

    fun start() {
      scanner.stopScan(callback)
      scanner.startScan(null, settings, callback)
      startedAt = elapsedRealtime()
      lastResultAt = null
    }

    fun publish() {
      trySend(SourceState(signals = history.signals(adapter.bondedAddresses(), freshSince())))
    }

    start()

    // The first tick is skipped, because devices from before a failure would make a scan that keeps failing look ready.
    launch { ticker(PUBLISH_INTERVAL).drop(1).collect { publish() } }
    launch {
      while (true) {
        arrivals.receive()
        publish()
        delay(ARRIVAL_PUBLISH_SPACING)
      }
    }

    launch {
      ticker(WATCHDOG_INTERVAL).collect {
        val now = elapsedRealtime()
        val age = now - startedAt
        val isSilent = lastResultAt?.let { now - it >= STALL_TIMEOUT } ?: (age >= FIRST_RESULT_TIMEOUT)

        // Android pauses the scan while the screen is off.
        if (power.isInteractive && (isSilent || age >= MAX_SCAN_AGE)) start()
      }
    }

    awaitClose {
      try {
        scanner.stopScan(callback)
      } catch (_: IllegalStateException) {
        // Android 12 to 16 throw once Bluetooth is off, which has ended the scan anyway.
      }
    }
  }

  private fun scanSettings(adapter: BluetoothAdapter): ScanSettings = ScanSettings
    .Builder()
    .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
    .apply {
      if (adapter.isLeExtendedAdvertisingSupported) {
        setLegacy(false)
        setPhy(ScanSettings.PHY_LE_ALL_SUPPORTED)
      }
    }.build()

  @SuppressLint("MissingPermission")
  private fun BluetoothDevice.cachedName(): String? = if (hasConnectPermission) name?.takeIf { it.isNotBlank() } else null

  @SuppressLint("MissingPermission")
  private fun BluetoothAdapter.bondedAddresses(): Set<String> =
    if (hasConnectPermission) bondedDevices.orEmpty().mapTo(HashSet()) { it.address } else emptySet()
}

private val ScanResult.advertisedName: String?
  get() = scanRecord?.deviceName?.filterNot(Char::isISOControl)?.takeIf { it.isNotBlank() }

private fun BluetoothDevice.bleAddressType(): BleAddressType? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
  when (addressType) {
    BluetoothDevice.ADDRESS_TYPE_PUBLIC -> BleAddressType.PUBLIC
    BluetoothDevice.ADDRESS_TYPE_RANDOM -> BleAddressType.RANDOM
    BluetoothDevice.ADDRESS_TYPE_ANONYMOUS -> BleAddressType.ANONYMOUS
    else -> null
  }
} else {
  null
}

private fun Int.toBlePhy(): BlePhy? = if (this == ScanResult.PHY_UNUSED) null else BlePhy(this)
