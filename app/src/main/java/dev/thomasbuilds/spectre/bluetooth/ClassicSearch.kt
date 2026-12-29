package dev.thomasbuilds.spectre.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

private val START_RETRY_DELAY = 5.seconds

// BluetoothDevice.EXTRA_DISCOVERY_RESULT_TYPE, since Android 16 QPR2.
private const val EXTRA_FOUND_AS = "android.bluetooth.device.extra.DISCOVERY_RESULT_TYPE"

private val BLUETOOTH_AUDIO_TYPES = buildSet {
  add(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)
  add(AudioDeviceInfo.TYPE_BLUETOOTH_SCO)
  add(AudioDeviceInfo.TYPE_BLE_HEADSET)
  add(AudioDeviceInfo.TYPE_BLE_SPEAKER)
  add(AudioDeviceInfo.TYPE_HEARING_AID)
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(AudioDeviceInfo.TYPE_BLE_BROADCAST)
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN) add(AudioDeviceInfo.TYPE_BLE_HEARING_AID)
}

/** The answer of a Bluetooth Classic device. Its name can come in a later one, which [isOnlyName]. */
internal class ClassicAnswer(val device: BluetoothDevice, val name: String?, val type: String?, val rssi: Int?, val isOnlyName: Boolean)

/**
 * Takes about 13 seconds, unless another app or a pairing ends it. Only devices in pairing mode answer, and a few that always do.
 * Needs the permission to connect.
 */
@SuppressLint("MissingPermission")
internal fun Context.classicAnswers(adapter: BluetoothAdapter): Flow<ClassicAnswer> = callbackFlow {
  var isRunning = false
  val receiver = object : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
      if (intent.action == BluetoothAdapter.ACTION_DISCOVERY_FINISHED) {
        isRunning = false
        close()
      } else {
        intent.classicAnswer()?.let(::trySend)
      }
    }
  }

  val filter = IntentFilter().apply {
    addAction(BluetoothDevice.ACTION_FOUND)
    addAction(BluetoothDevice.ACTION_NAME_CHANGED)
    addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
  }

  // These come from the Bluetooth app, which doesn't count as the system. No other app can send them.
  ContextCompat.registerReceiver(this@classicAnswers, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
  launch {
    while (!adapter.startDiscovery()) delay(START_RETRY_DELAY)
    isRunning = true
  }

  awaitClose {
    unregisterReceiver(receiver)

    // Before Android 17, this would end a search of another app, too.
    if (isRunning) adapter.cancelDiscovery()
  }
}

/**
 * The search also finds BLE devices, which the scan hears anyway. Android thinks that most of them can do both, such as every iPhone.
 * But only a Classic answer has a device class.
 */
@SuppressLint("MissingPermission")
private fun Intent.classicAnswer(): ClassicAnswer? {
  val device = IntentCompat.getParcelableExtra(this, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java) ?: return null
  val type = IntentCompat.getParcelableExtra(this, BluetoothDevice.EXTRA_CLASS, BluetoothClass::class.java)?.label
  val isOnlyName = action == BluetoothDevice.ACTION_NAME_CHANGED
  val isClassic = when (getIntExtra(EXTRA_FOUND_AS, BluetoothDevice.DEVICE_TYPE_UNKNOWN)) {
    BluetoothDevice.DEVICE_TYPE_CLASSIC, BluetoothDevice.DEVICE_TYPE_DUAL -> true
    BluetoothDevice.DEVICE_TYPE_LE -> false
    else -> device.type == BluetoothDevice.DEVICE_TYPE_CLASSIC || type != null
  }

  if (!isClassic && !isOnlyName) return null

  return ClassicAnswer(
    device = device,
    name = getStringExtra(BluetoothDevice.EXTRA_NAME)?.cleanName(),
    type = type,
    rssi = getShortExtra(BluetoothDevice.EXTRA_RSSI, 0).toInt().takeIf { it in PLAUSIBLE_RSSI_DBM },
    isOnlyName = isOnlyName
  )
}

// Then a search would make it stutter.
internal val AudioManager.isPlayingOverBluetooth: Boolean
  get() = (isMusicActive || mode != AudioManager.MODE_NORMAL) &&
    getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { it.type in BLUETOOTH_AUDIO_TYPES }
