package dev.thomasbuilds.spectre.bluetooth

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Build
import dev.thomasbuilds.spectre.core.hasPermission
import java.util.concurrent.ConcurrentHashMap

// Keyboards, mice, and game controllers. Android hides the constant, but not the profile.
private const val HID_HOST = 4

private val PROFILES = buildList {
  add(BluetoothProfile.A2DP)
  add(BluetoothProfile.HEADSET)
  add(BluetoothProfile.HEARING_AID)
  add(HID_HOST)
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(BluetoothProfile.LE_AUDIO)
}

internal class Connection(val device: BluetoothDevice, val kind: BluetoothKind)

/**
 * Devices often go silent once they're connected. Android only tells through each profile's own service which ones are.
 * The services come back by themselves after Bluetooth was off, and one that never comes can't be closed. So each is asked for only once.
 */
@SuppressLint("MissingPermission")
internal class ConnectedDevices(private val context: Context, private val manager: BluetoothManager) : AutoCloseable {
  private val services = ConcurrentHashMap<Int, BluetoothProfile>()
  private var isRequested = false

  @Volatile
  private var isClosed = false

  private val listener = object : BluetoothProfile.ServiceListener {
    override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
      if (isClosed) manager.adapter.closeProfileProxy(profile, proxy) else services[profile] = proxy
    }

    // Until it's back, the service has no devices.
    override fun onServiceDisconnected(profile: Int) = Unit
  }

  /** Spectre's own connection to the [inspected] device doesn't make it one of the user's devices. */
  fun current(inspected: String?): List<Connection> {
    if (!context.hasPermission(Manifest.permission.BLUETOOTH_CONNECT)) return emptyList()
    if (!isRequested) PROFILES.forEach { manager.adapter.getProfileProxy(context, listener, it) }
    isRequested = true

    return services.flatMap { (profile, service) -> service.connectedDevices.map { Connection(it, it.kindOver(profile)) } } +
      manager
        .getConnectedDevices(BluetoothProfile.GATT)
        .filterNot { it.address == inspected && it.bondState == BluetoothDevice.BOND_NONE }
        .map { Connection(it, BluetoothKind.LOW_ENERGY) }
  }

  private fun BluetoothDevice.kindOver(profile: Int): BluetoothKind = when (profile) {
    BluetoothProfile.A2DP, BluetoothProfile.HEADSET -> BluetoothKind.CLASSIC
    HID_HOST if type != BluetoothDevice.DEVICE_TYPE_LE -> BluetoothKind.CLASSIC
    else -> BluetoothKind.LOW_ENERGY
  }

  override fun close() {
    isClosed = true
    services.forEach { (profile, service) -> manager.adapter.closeProfileProxy(profile, service) }
  }
}
