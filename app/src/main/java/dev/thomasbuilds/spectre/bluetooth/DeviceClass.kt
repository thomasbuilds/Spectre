package dev.thomasbuilds.spectre.bluetooth

import android.bluetooth.BluetoothClass

// Android has no names for these, or only since version 13.
private const val HEARING_AID = 0x44C
private const val JOYSTICK = 0x504
private const val GAMEPAD = 0x508
private const val KEYBOARD = 0x540
private const val MOUSE = 0x580

private const val SCREEN_BIT = 0x10
private const val CAMERA_BIT = 0x20
private const val SCANNER_BIT = 0x40
private const val PRINTER_BIT = 0x80

// What a Bluetooth Classic device says it is.
internal val BluetoothClass.label: String?
  get() = DEVICES[deviceClass]
    ?: if (majorDeviceClass == BluetoothClass.Device.Major.IMAGING) imagingLabel else CATEGORIES[majorDeviceClass]

// One device can have several of these bits, such as a printer that scans.
private val BluetoothClass.imagingLabel: String?
  get() = when {
    deviceClass and PRINTER_BIT != 0 -> "Printer"
    deviceClass and SCANNER_BIT != 0 -> "Scanner"
    deviceClass and CAMERA_BIT != 0 -> "Camera"
    deviceClass and SCREEN_BIT != 0 -> "Screen"
    else -> null
  }

private val DEVICES = mapOf(
  BluetoothClass.Device.COMPUTER_LAPTOP to "Laptop",
  BluetoothClass.Device.COMPUTER_SERVER to "Server",
  BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET to "Headset",
  BluetoothClass.Device.AUDIO_VIDEO_HANDSFREE to "Hands-free kit",
  BluetoothClass.Device.AUDIO_VIDEO_MICROPHONE to "Microphone",
  BluetoothClass.Device.AUDIO_VIDEO_LOUDSPEAKER to "Speaker",
  BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES to "Headphones",
  BluetoothClass.Device.AUDIO_VIDEO_PORTABLE_AUDIO to "Portable speaker",
  BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO to "Car audio",
  BluetoothClass.Device.AUDIO_VIDEO_SET_TOP_BOX to "TV box",
  BluetoothClass.Device.AUDIO_VIDEO_HIFI_AUDIO to "Hi-fi",
  BluetoothClass.Device.AUDIO_VIDEO_VIDEO_CAMERA to "Video camera",
  BluetoothClass.Device.AUDIO_VIDEO_CAMCORDER to "Camcorder",
  BluetoothClass.Device.AUDIO_VIDEO_VIDEO_MONITOR to "Screen",
  BluetoothClass.Device.AUDIO_VIDEO_VIDEO_DISPLAY_AND_LOUDSPEAKER to "TV",
  HEARING_AID to "Hearing aid",
  JOYSTICK to "Joystick",
  GAMEPAD to "Gamepad",
  KEYBOARD to "Keyboard",
  MOUSE to "Mouse",
  BluetoothClass.Device.WEARABLE_WRIST_WATCH to "Watch",
  BluetoothClass.Device.WEARABLE_GLASSES to "Glasses"
)

private val CATEGORIES = mapOf(
  BluetoothClass.Device.Major.COMPUTER to "Computer",
  BluetoothClass.Device.Major.PHONE to "Phone",
  BluetoothClass.Device.Major.NETWORKING to "Network device",
  BluetoothClass.Device.Major.AUDIO_VIDEO to "Audio device",
  BluetoothClass.Device.Major.PERIPHERAL to "Input device",
  BluetoothClass.Device.Major.WEARABLE to "Wearable",
  BluetoothClass.Device.Major.TOY to "Toy",
  BluetoothClass.Device.Major.HEALTH to "Health device"
)
