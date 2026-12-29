package dev.thomasbuilds.spectre.bluetooth

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import dev.thomasbuilds.spectre.R
import dev.thomasbuilds.spectre.bluetooth.gatt.GattCharacteristic
import dev.thomasbuilds.spectre.bluetooth.gatt.GattInspection
import dev.thomasbuilds.spectre.bluetooth.gatt.GattReading
import dev.thomasbuilds.spectre.bluetooth.gatt.GattService
import dev.thomasbuilds.spectre.bluetooth.gatt.shortUuid
import dev.thomasbuilds.spectre.ui.kit.CARD_PADDING
import dev.thomasbuilds.spectre.ui.kit.GroupTitle
import dev.thomasbuilds.spectre.ui.kit.PAGE_MARGIN
import dev.thomasbuilds.spectre.ui.kit.ROW_SPACING
import dev.thomasbuilds.spectre.ui.kit.SmallText
import dev.thomasbuilds.spectre.ui.kit.WideButton
import dev.thomasbuilds.spectre.ui.kit.copyToClipboard
import dev.thomasbuilds.spectre.ui.kit.counted
import dev.thomasbuilds.spectre.ui.kit.rowShape

@Composable
internal fun InspectButton(inspection: GattInspection?, onInspect: () -> Unit, modifier: Modifier = Modifier) =
  WideButton(inspection.buttonLabel, onInspect, modifier, isBusy = inspection is GattInspection.Busy)

internal fun LazyListScope.gattResults(signal: BluetoothSignal, inspection: GattInspection) {
  when (inspection) {
    is GattInspection.Busy -> {}

    is GattInspection.Failed -> {
      item(key = "gatt", contentType = "gatt") {
        Column(Modifier.padding(horizontal = PAGE_MARGIN)) {
          GroupTitle("GATT")
          Problem(inspection.reason)
        }
      }
    }

    is GattInspection.Done -> {
      item(key = "gatt", contentType = "gatt") {
        Column(Modifier.padding(horizontal = PAGE_MARGIN)) {
          GattTitle(signal, inspection)
          if (inspection.note != null) Problem(inspection.note)
        }
      }

      itemsIndexed(inspection.services, key = { index, _ -> "service $index" }, contentType = { _, _ -> "service" }) { index, service ->
        GattServiceCard(service, rowShape(index, inspection.services.size))
      }
    }
  }
}

@Composable
private fun GattTitle(signal: BluetoothSignal, inspection: GattInspection.Done) {
  val context = LocalContext.current

  Row(verticalAlignment = Alignment.CenterVertically) {
    GroupTitle("GATT, ${inspection.summary}", Modifier.weight(1f))
    IconButton(onClick = { context.copyToClipboard("GATT output", inspection.export(signal)) }) {
      Icon(painterResource(R.drawable.ic_content_copy), contentDescription = "Copy GATT output", modifier = Modifier.size(20.dp))
    }
  }
}

@Composable
private fun Problem(text: String) =
  SmallText(text, Modifier.padding(start = CARD_PADDING, end = CARD_PADDING, bottom = 8.dp), MaterialTheme.colorScheme.error)

/** Its parts are focusable, so that a keyboard can scroll the page. */
@Composable
private fun GattServiceCard(service: GattService, shape: Shape) {
  Column(
    Modifier
      .padding(start = PAGE_MARGIN, end = PAGE_MARGIN, bottom = ROW_SPACING)
      .fillMaxWidth()
      .background(MaterialTheme.colorScheme.surface, shape)
      .padding(horizontal = CARD_PADDING, vertical = 10.dp)
  ) {
    val label = service.name ?: shortUuid(service.uuid)
    val uuid = service.uuid.toString()

    Column(Modifier.focusable().semantics(mergeDescendants = true) {}) {
      Text(label, style = MaterialTheme.typography.titleMedium)
      if (label != uuid) SmallText(uuid, fontFamily = FontFamily.Monospace)
    }

    service.characteristics.forEach { GattCharacteristicRow(it) }
  }
}

@Composable
private fun GattCharacteristicRow(characteristic: GattCharacteristic) {
  Column(Modifier.focusable().semantics(mergeDescendants = true) {}.padding(top = 8.dp)) {
    Text(characteristic.name ?: shortUuid(characteristic.uuid), style = MaterialTheme.typography.bodyMedium)
    val reading = characteristic.reading

    if (reading is GattReading.Value) {
      if (reading.text != null) {
        Text("= ${reading.text}", fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyMedium)
      }

      if (reading.hex.isNotEmpty()) SmallText("0x ${reading.hex}", fontFamily = FontFamily.Monospace)
    } else if (reading != null) {
      SmallText(reading.description)
    }

    if (characteristic.propertiesLine.isNotEmpty()) SmallText(characteristic.propertiesLine, fontFamily = FontFamily.Monospace)
  }
}

private val GattInspection?.buttonLabel: String
  get() = when (this) {
    GattInspection.Connecting -> "Connecting…"
    GattInspection.Discovering -> "Discovering…"
    is GattInspection.Reading -> "Reading $done/$total"
    is GattInspection.Done -> "Inspect GATT again"
    is GattInspection.Failed, null -> "Inspect GATT"
  }

private val GattReading.description: String
  get() = when (this) {
    GattReading.Restricted -> "Restricted by Android"
    GattReading.NeedsPairing -> "Needs pairing"
    is GattReading.Failed -> "Read failed (status $status)"
    is GattReading.Value -> listOfNotNull(text, if (hex.isEmpty()) null else "[0x $hex]").joinToString(" ")
  }

private val GattCharacteristic.propertyLabels: String get() = properties.joinToString(",") { it.label }
private val GattCharacteristic.propertiesLine: String get() = if (name == null) propertyLabels else "${shortUuid(uuid)} · $propertyLabels"

private val GattInspection.Done.summary: String
  get() {
    val values = services.sumOf { service -> service.characteristics.count { it.reading is GattReading.Value } }
    return "${services.size.counted("service")} · ${values.counted("value")}"
  }

private fun GattInspection.Done.export(signal: BluetoothSignal): String = buildString {
  appendLine("GATT inspection")
  appendLine("Device: ${signal.displayName} (${signal.address})")
  if (note != null) appendLine("Note: $note")
  appendLine()
  if (!signal.advertisement?.hex.isNullOrBlank()) {
    appendLine("Advertisement:")
    signal.advertisement.hex.lines().forEach { appendLine("  $it") }
    appendLine()
  }

  services.forEach { service ->
    appendLine(listOfNotNull(service.name, service.uuid).joinToString(" / "))
    service.characteristics.forEach { characteristic ->
      appendLine("  ${listOfNotNull(characteristic.name, characteristic.uuid).joinToString(" / ")}")
      if (characteristic.properties.isNotEmpty()) appendLine("    properties: ${characteristic.propertyLabels}")
      characteristic.reading?.let { appendLine("    value: ${it.description}") }
    }

    appendLine()
  }
}.trimEnd()
