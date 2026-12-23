package dev.thomasbuilds.spectre.bluetooth.gatt

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import dev.thomasbuilds.spectre.core.hasPermission
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.SendChannel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

private const val CONNECT_TIMEOUT_MS = 12_000L
private const val RESPONSE_WATCHDOG_MS = 60_000L
private const val CONNECT_RETRY_DELAY_MS = 600L
private const val CONNECT_ATTEMPTS = 3
private const val LINK_LOSS_GRACE_MS = 1_000L

// From the Bluetooth stack's gatt_api.h: pairing failed or was declined.
private const val GATT_AUTH_FAIL = 0x89

// Read first, because a refused pairing ends the inspection.
private val RARELY_PROTECTED_SERVICES = setOf(uuid16(0x1800), uuid16(0x180A)) // Generic Access, Device Information

// Android's GattService keeps these from apps. Asking for one anyway blocks every read after it.
private val HID_SERVICE = uuid16(0x1812)
private val RESTRICTED_HID_CHARACTERISTICS = 0x2A4A..0x2A4D
private val RESTRICTED_SERVICES =
  buildSet {
    add(uuid16(0xFFFD)) // FIDO
    add(UUID.fromString("ab5e0001-5a21-4f05-bc7d-af01f617b664")) // Android TV remote
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      listOf(0x1843, 0x1844, 0x1845, 0x1846, 0x184E, 0x184F, 0x1850, 0x1854).mapTo(this, ::uuid16) // LE Audio
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
      add(UUID.fromString("109b862f-50e3-45cc-8ea1-ac62de4846d1")) // Android head tracker
    }
  }

private sealed interface ConnectResult {
  class Connected(
    val gatt: BluetoothGatt
  ) : ConnectResult

  class Failed(
    val reason: String
  ) : ConnectResult
}

private sealed interface GattEvent {
  class Connection(
    val status: Int,
    val connected: Boolean
  ) : GattEvent

  class Discovered(
    val status: Int
  ) : GattEvent

  class Read(
    val characteristic: BluetoothGattCharacteristic,
    val value: ByteArray,
    val status: Int
  ) : GattEvent
}

class GattInspector(
  private val context: Context
) {
  private val handler = Handler(Looper.getMainLooper())
  private val uuids = GattUuidLookup(context)

  fun inspect(device: BluetoothDevice): Flow<GattInspection> =
    channelFlow {
      val events = Channel<GattEvent>(Channel.UNLIMITED)
      val session = Session(device, EventCallback(events), events)
      try {
        send(session.execute { send(it) })
      } finally {
        session.close()
      }
    }.flowOn(Dispatchers.Main.immediate)

  private inner class Session(
    private val device: BluetoothDevice,
    private val callback: EventCallback,
    private val events: Channel<GattEvent>
  ) {
    private var gatt: BluetoothGatt? = null

    suspend fun execute(progress: suspend (GattInspection) -> Unit): GattInspection {
      if (!context.hasPermission(Manifest.permission.BLUETOOTH_CONNECT)) {
        return GattInspection.Failed("Nearby devices permission is not granted")
      }
      progress(GattInspection.Connecting)
      val link =
        when (val result = withTimeoutOrNull(CONNECT_TIMEOUT_MS) { connect() }) {
          is ConnectResult.Connected -> result.gatt
          is ConnectResult.Failed -> return GattInspection.Failed(result.reason)
          null -> return GattInspection.Failed("Connection timed out")
        }
      progress(GattInspection.Discovering)
      val failure = link.discover()
      if (failure != null) return GattInspection.Failed(failure)
      return link.readAll { done, total -> progress(GattInspection.Reading(done, total)) }
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private suspend fun connect(): ConnectResult {
      var attempt = 1
      while (true) {
        gatt?.close()
        gatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE, BluetoothDevice.PHY_LE_1M_MASK, handler)
        val link = gatt ?: return ConnectResult.Failed("Bluetooth is off")
        callback.current = link
        val outcome = events.next<GattEvent.Connection>()
        if (outcome.connected) return ConnectResult.Connected(link)
        if (outcome.status == BluetoothGatt.GATT_SUCCESS || attempt == CONNECT_ATTEMPTS) {
          return ConnectResult.Failed("Disconnected (status ${outcome.status})")
        }
        attempt++
        callback.current = null
        delay(CONNECT_RETRY_DELAY_MS)
      }
    }

    /** Returns what went wrong, if anything. */
    @SuppressLint("MissingPermission")
    private suspend fun BluetoothGatt.discover(): String? {
      val started = discoverServices()
      return when (val reply = awaitReply(started) { it is GattEvent.Discovered }) {
        is GattEvent.Discovered if reply.status == BluetoothGatt.GATT_SUCCESS -> null
        is GattEvent.Discovered -> "Service discovery failed (status ${reply.status})"
        is GattEvent.Connection -> "Disconnected (status ${reply.status})"
        null if !started -> "Service discovery could not start"
        else -> "No answer from the device"
      }
    }

    /** Null if nothing comes. A request that didn't start gets no reply, but the loss of the link can still explain why. */
    private suspend fun awaitReply(
      started: Boolean,
      isReply: (GattEvent) -> Boolean
    ): GattEvent? =
      withTimeoutOrNull(if (started) RESPONSE_WATCHDOG_MS else LINK_LOSS_GRACE_MS) {
        events.next<GattEvent> { isReply(it) || it.isLinkLoss }
      }

    private suspend fun BluetoothGatt.readAll(onProgress: suspend (done: Int, total: Int) -> Unit): GattInspection.Done {
      val readable =
        services
          .sortedByDescending { it.uuid in RARELY_PROTECTED_SERVICES }
          .flatMap { it.characteristics }
          .filter { it.isReadable && !it.isRestricted }
      val readings = HashMap<BluetoothGattCharacteristic, GattReading>()
      for ((index, characteristic) in readable.withIndex()) {
        onProgress(index, readable.size)
        val started =
          try {
            readCharacteristic(characteristic)
          } catch (_: SecurityException) {
            false
          }
        // By identity, because a device can have several characteristics with the same UUID.
        val reply = awaitReply(started) { it is GattEvent.Read && it.characteristic === characteristic }
        if (reply is GattEvent.Read) readings[characteristic] = reply.toReading()
        val problem =
          when (reply) {
            is GattEvent.Read if reply.status == GATT_AUTH_FAIL -> "Stopped because pairing failed"
            is GattEvent.Read -> null
            is GattEvent.Connection -> "Connection lost (status ${reply.status})"
            null if !started -> "Android refused to read ${shortUuid(characteristic.uuid)}"
            else -> "No answer from the device"
          }
        if (problem != null) return done(readings, problem)
      }
      return done(readings, null)
    }

    private suspend fun BluetoothGatt.done(
      readings: Map<BluetoothGattCharacteristic, GattReading>,
      note: String?
    ): GattInspection.Done =
      // Looking up the first name reads the whole list from the APK.
      withContext(Dispatchers.IO) { GattInspection.Done(services.map { it.toService(readings) }, note) }

    @SuppressLint("MissingPermission")
    fun close() {
      callback.current = null
      gatt?.run {
        disconnect()
        close()
      }
      events.close()
    }
  }

  private fun BluetoothGattService.toService(readings: Map<BluetoothGattCharacteristic, GattReading>): GattService =
    GattService(
      uuid = uuid,
      name = uuids.name(uuid),
      characteristics =
        characteristics.map { characteristic ->
          GattCharacteristic(
            uuid = characteristic.uuid,
            name = uuids.name(characteristic.uuid),
            properties = GattProperty.entries.filterTo(LinkedHashSet()) { characteristic.properties and it.mask != 0 },
            reading = if (characteristic.isRestricted) GattReading.Restricted else readings[characteristic]
          )
        }
    )

  private class EventCallback(
    private val events: SendChannel<GattEvent>
  ) : BluetoothGattCallback() {
    var current: BluetoothGatt? = null

    @SuppressLint("MissingPermission")
    override fun onConnectionStateChange(
      gatt: BluetoothGatt,
      status: Int,
      newState: Int
    ) {
      if (gatt === current) events.trySend(GattEvent.Connection(status, newState == BluetoothProfile.STATE_CONNECTED)) else gatt.close()
    }

    override fun onServicesDiscovered(
      gatt: BluetoothGatt,
      status: Int
    ) {
      if (gatt === current) events.trySend(GattEvent.Discovered(status))
    }

    override fun onCharacteristicRead(
      gatt: BluetoothGatt,
      characteristic: BluetoothGattCharacteristic,
      value: ByteArray,
      status: Int
    ) {
      if (gatt === current) events.trySend(GattEvent.Read(characteristic, value, status))
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onCharacteristicRead(
      gatt: BluetoothGatt,
      characteristic: BluetoothGattCharacteristic,
      status: Int
    ) = onCharacteristicRead(gatt, characteristic, characteristic.value ?: ByteArray(0), status)
  }
}

private suspend inline fun <reified E : GattEvent> Channel<GattEvent>.next(accept: (E) -> Boolean = { true }): E {
  while (true) {
    val event = receive()
    if (event is E && accept(event)) return event
  }
}

private val GattEvent.isLinkLoss: Boolean get() = this is GattEvent.Connection && !connected

private val BluetoothGattCharacteristic.isReadable: Boolean get() = properties and BluetoothGattCharacteristic.PROPERTY_READ != 0

private val BluetoothGattCharacteristic.isRestricted: Boolean
  get() = service.uuid in RESTRICTED_SERVICES || (service.uuid == HID_SERVICE && uuid.shortCode in RESTRICTED_HID_CHARACTERISTICS)

private fun GattEvent.Read.toReading(): GattReading =
  when (status) {
    BluetoothGatt.GATT_SUCCESS -> GattReading.Value(decodeGattValue(characteristic.uuid, value), value.toSpacedHex())
    BluetoothGatt.GATT_INSUFFICIENT_AUTHENTICATION, BluetoothGatt.GATT_INSUFFICIENT_ENCRYPTION, GATT_AUTH_FAIL -> GattReading.NeedsPairing
    else -> GattReading.Failed(status)
  }
