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
import android.os.SystemClock
import androidx.core.util.forEach
import dev.thomasbuilds.spectre.bluetooth.gatt.shortUuid
import dev.thomasbuilds.spectre.core.OuiLookup
import dev.thomasbuilds.spectre.core.Source
import dev.thomasbuilds.spectre.core.SourceState
import dev.thomasbuilds.spectre.core.SourceStatus
import dev.thomasbuilds.spectre.core.callbackExecutor
import dev.thomasbuilds.spectre.core.hasPermission
import dev.thomasbuilds.spectre.core.statusFlow
import dev.thomasbuilds.spectre.core.ticker
import dev.thomasbuilds.spectre.core.whileOk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import java.io.IOException
import kotlin.math.pow
import kotlin.math.roundToInt

private const val WARMUP_MS = 6_000L
private const val PUBLISH_INTERVAL_MS = 5_000L
private const val ARRIVAL_PUBLISH_SPACING_MS = 250L
private const val WATCHDOG_MS = 3_000L

// Android silently ignores a sixth scan start within 30 seconds, so a stalled scan can't be renewed any sooner.
private const val STALL_MS = 6_000L
private const val QUIET_MS = 30_000L

// After 10 minutes (30 before Android 14), a scan only gets what other apps' scans find.
private const val RENEW_BEFORE_OPPORTUNISTIC_DOWNGRADE_MS = 9 * 60_000L
private const val STALE_AFTER_MS = 30_000L
private const val MAX_TRACKED_DEVICES = 10_000
private const val MIN_SAMPLES_FOR_DISTANCE = 3
private const val DEFAULT_RSSI_AT_ONE_METER_DBM = -59
private const val TX_POWER_LOSS_AT_ONE_METER_DB = 41
private const val PATH_LOSS_EXPONENT = 2.5
private const val MIN_DISTANCE_M = 0.1
private const val MAX_DISTANCE_M = 200.0
private val PLAUSIBLE_RSSI_DBM = -127..-1
private val SCAN_PERMISSIONS = Source.BLUETOOTH.permissions - Manifest.permission.BLUETOOTH_CONNECT

class BluetoothSource(
  private val context: Context,
  private val oui: OuiLookup
) {
  private val adapter: BluetoothAdapter? = context.getSystemService(BluetoothManager::class.java)?.adapter
  private val power = checkNotNull(context.getSystemService(PowerManager::class.java))
  private val companies = CompanyIdLookup(context)
  private val lane = Dispatchers.IO.limitedParallelism(1)
  private val hasConnectPermission: Boolean get() = context.hasPermission(Manifest.permission.BLUETOOTH_CONNECT)

  fun states(): Flow<SourceState<BluetoothSignal>> =
    flow {
      val history = History()
      emitAll(
        context
          .statusFlow(SCAN_PERMISSIONS, BluetoothAdapter.ACTION_STATE_CHANGED) { radioStatus() }
          .whileOk(Source.BLUETOOTH, WARMUP_MS) { session(checkNotNull(adapter), history, okSinceMs = SystemClock.elapsedRealtime()) }
      )
    }.flowOn(lane)

  private fun radioStatus(): SourceStatus =
    when {
      adapter == null -> SourceStatus.UNSUPPORTED
      !adapter.isEnabled -> SourceStatus.RADIO_OFF
      else -> SourceStatus.OK
    }

  private class Device(
    val result: ScanResult,
    val name: String?,
    val averagePower: AveragePower,
    val samples: Int,
    val firstSeenMs: Long,
    val lastSeenMs: Long,
    val seenConnectable: Boolean,
    val seenNonConnectable: Boolean
  ) {
    var built: BluetoothSignal? = null
  }

  private inner class History {
    private val devices = LinkedHashMap<String, Device>()

    /** Returns whether the device is new or was stale. */
    fun record(
      result: ScanResult,
      freshSinceMs: Long
    ): Boolean {
      if (result.rssi !in PLAUSIBLE_RSSI_DBM) return false
      val address = result.device.address
      val previous = devices.remove(address)
      devices[address] = result.toDevice(previous)
      while (devices.size > MAX_TRACKED_DEVICES) devices.remove(devices.keys.first())
      return previous == null || previous.lastSeenMs < freshSinceMs
    }

    fun signals(
      bonded: Set<String>,
      freshSinceMs: Long
    ): List<BluetoothSignal> =
      devices.map { (address, device) -> device.signal(isBonded = address in bonded, isStale = device.lastSeenMs < freshSinceMs) }

    private fun Device.signal(
      isBonded: Boolean,
      isStale: Boolean
    ): BluetoothSignal =
      built?.takeIf { it.isBonded == isBonded && it.isStale == isStale } ?: toSignal(isBonded, isStale).also { built = it }

    private fun ScanResult.toDevice(previous: Device?): Device {
      val now = SystemClock.elapsedRealtime()
      return Device(
        result = this,
        name = advertisedName ?: if (previous != null) previous.name else device.cachedName(),
        averagePower = previous?.let { it.averagePower.plus(rssi, now - it.lastSeenMs) } ?: AveragePower(rssi),
        samples = (previous?.samples ?: 0) + 1,
        firstSeenMs = previous?.firstSeenMs ?: now,
        lastSeenMs = now,
        seenConnectable = previous?.seenConnectable == true || isConnectable,
        seenNonConnectable = previous?.seenNonConnectable == true || !isConnectable
      )
    }
  }

  @SuppressLint("MissingPermission")
  private fun session(
    adapter: BluetoothAdapter,
    history: History,
    okSinceMs: Long
  ): Flow<SourceState<BluetoothSignal>> =
    channelFlow {
      val scanner = checkNotNull(adapter.bluetoothLeScanner)
      val settings = scanSettings(adapter)
      val executor = callbackExecutor()
      val arrivals = Channel<Unit>(Channel.CONFLATED)
      var startedAtMs = 0L
      var lastResultAtMs: Long? = null

      // Devices have to be heard again after Bluetooth or location was off, but not after a failed scan.
      fun freshSinceMs(): Long = maxOf(SystemClock.elapsedRealtime() - STALE_AFTER_MS, okSinceMs)

      val callback =
        object : ScanCallback() {
          override fun onScanResult(
            callbackType: Int,
            result: ScanResult
          ) {
            executor.execute {
              val isFirstResult = lastResultAtMs == null
              lastResultAtMs = SystemClock.elapsedRealtime()
              if (history.record(result, freshSinceMs()) || isFirstResult) arrivals.trySend(Unit)
            }
          }

          override fun onScanFailed(errorCode: Int) {
            close(IOException("Scan failed with error $errorCode"))
          }
        }

      fun start() {
        scanner.stopScan(callback)
        scanner.startScan(null, settings, callback)
        startedAtMs = SystemClock.elapsedRealtime()
        lastResultAtMs = null
      }

      fun publish() {
        trySend(SourceState(signals = history.signals(adapter.bondedAddresses(), freshSinceMs())))
      }

      start()
      // The first tick is skipped, because devices from before a failure would make a scan that keeps failing look ready.
      launch { ticker(PUBLISH_INTERVAL_MS).drop(1).collect { publish() } }
      launch {
        while (true) {
          arrivals.receive()
          publish()
          delay(ARRIVAL_PUBLISH_SPACING_MS)
        }
      }
      launch {
        ticker(WATCHDOG_MS).collect {
          val now = SystemClock.elapsedRealtime()
          val age = now - startedAtMs
          val isSilent = lastResultAtMs?.let { now - it >= STALL_MS } ?: (age >= QUIET_MS)
          // Android pauses the scan while the screen is off.
          if (power.isInteractive && (isSilent || age >= RENEW_BEFORE_OPPORTUNISTIC_DOWNGRADE_MS)) start()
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

  private fun scanSettings(adapter: BluetoothAdapter): ScanSettings =
    ScanSettings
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

  private fun Device.toSignal(
    isBonded: Boolean,
    isStale: Boolean
  ): BluetoothSignal {
    val record = result.scanRecord
    val appleData = record?.getManufacturerSpecificData(APPLE_COMPANY_ID)
    val ibeaconPower = appleData?.let(::ibeaconMeasuredPower)
    val txPower = record?.txPowerLevel?.takeIf { it != Int.MIN_VALUE }
    val addressType = result.device.bleAddressType()
    return BluetoothSignal(
      device = result.device,
      name = name,
      rssi = averagePower.dbm.roundToInt(),
      distanceMeters =
        if (samples < MIN_SAMPLES_FOR_DISTANCE) {
          null
        } else {
          bleDistanceMeters(
            averagePower.dbm,
            ibeaconPower ?: txPower?.minus(TX_POWER_LOSS_AT_ONE_METER_DB) ?: DEFAULT_RSSI_AT_ONE_METER_DBM
          )
        },
      vendor = if (addressType == null || addressType == BleAddressType.PUBLIC) oui.vendor(result.device.address) else null,
      addressType = addressType,
      isConnectable = result.isConnectable,
      alternatesConnectable = seenConnectable && seenNonConnectable,
      isBonded = isBonded,
      txPowerDbm = txPower,
      ibeaconPowerDbm = ibeaconPower,
      primaryPhy = result.primaryPhy.toBlePhy(),
      secondaryPhy = result.secondaryPhy.toBlePhy(),
      serviceUuids = record?.serviceUuids.orEmpty().map { shortUuid(it.uuid) },
      serviceDataCount = record?.serviceData?.size ?: 0,
      manufacturers = buildList { record?.manufacturerSpecificData?.forEach { id, _ -> add(Manufacturer(id, companies.name(id))) } },
      appleTypes = appleData?.let(::appleTypes).orEmpty(),
      googleType = record?.let(::googleType),
      microsoftType = record?.let(::microsoftType),
      advertiseFlags = record?.advertiseFlags?.takeIf { it >= 0 },
      advertisementHex = record?.let { advertisementHex(it, companies) },
      firstSeenMs = firstSeenMs,
      isStale = isStale
    )
  }
}

private val ScanResult.advertisedName: String?
  get() = scanRecord?.deviceName?.filterNot(Char::isISOControl)?.takeIf { it.isNotBlank() }

private fun BluetoothDevice.bleAddressType(): BleAddressType? =
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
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

private fun bleDistanceMeters(
  rssi: Double,
  rssiAtOneMeterDbm: Int
): Double = 10.0.pow((rssiAtOneMeterDbm - rssi) / (10 * PATH_LOSS_EXPONENT)).coerceIn(MIN_DISTANCE_M, MAX_DISTANCE_M)
