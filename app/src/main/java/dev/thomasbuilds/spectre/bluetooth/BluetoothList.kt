package dev.thomasbuilds.spectre.bluetooth

import android.bluetooth.BluetoothDevice
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import dev.thomasbuilds.spectre.R
import dev.thomasbuilds.spectre.bluetooth.gatt.DeviceInspection
import dev.thomasbuilds.spectre.ui.list.Detail
import dev.thomasbuilds.spectre.ui.list.DetailTable
import dev.thomasbuilds.spectre.ui.list.ListRows
import dev.thomasbuilds.spectre.ui.list.SignalRowHeader
import dev.thomasbuilds.spectre.ui.list.Tag
import dev.thomasbuilds.spectre.ui.list.TagTone
import dev.thomasbuilds.spectre.ui.list.counted
import dev.thomasbuilds.spectre.ui.list.detailsOf
import dev.thomasbuilds.spectre.ui.list.formatEstimatedDistance
import dev.thomasbuilds.spectre.ui.list.signalList

internal fun bluetoothRows(
  signals: List<BluetoothSignal>,
  filters: BluetoothFilters,
  showStale: Boolean
): ListRows<BluetoothSignal> {
  val visible = if (showStale) signals else signals.filterNot { it.isStale }
  return ListRows(filters.sorted(visible.filter(filters::accepts).sortedBy { it.address }), visible.size)
}

internal fun LazyListScope.bluetoothList(
  rows: ListRows<BluetoothSignal>,
  ready: Boolean,
  filters: BluetoothFilters,
  expandedKey: String?,
  onToggle: (String) -> Unit,
  onOpenFilters: () -> Unit,
  inspection: DeviceInspection?,
  onInspect: (BluetoothDevice) -> Unit
) = signalList(
  title = "Bluetooth Devices",
  rows = rows,
  ready = ready,
  expandedKey = expandedKey,
  onToggle = onToggle,
  header = { BluetoothHeader(it) },
  details = { signal ->
    DetailTable(signal.details())
    GattSection(signal, inspection?.takeIf { it.address == signal.address }?.inspection, onInspect = { onInspect(signal.device) })
  },
  isFiltered = filters.isActive,
  filteredEmptyText = "No devices match the current filter",
  actions = {
    IconButton(onClick = onOpenFilters, modifier = Modifier.size(32.dp)) {
      Icon(painterResource(R.drawable.ic_tune), contentDescription = "Bluetooth view options", modifier = Modifier.size(20.dp))
    }
  }
)

@Composable
private fun BluetoothHeader(signal: BluetoothSignal) =
  SignalRowHeader(
    tag = signal.address.takeLast(5),
    title = signal.name ?: "Unknown",
    subtitle = listOf("${signal.rssi} dBm", signal.distanceMeters?.let(::formatEstimatedDistance) ?: "Pending")
  ) {
    if (signal.seenConnectable && !signal.isBonded) Tag("Connectable")
    if (signal.isBonded) Tag("Paired", tone = TagTone.OUTLINED)
  }

private fun BluetoothSignal.details(): List<Detail> =
  detailsOf(
    "Name" to (name ?: "Unknown"),
    "MAC" to address,
    "Vendor" to vendor,
    "Adv TX power" to txPowerDbm?.let { "$it dBm" },
    "iBeacon UUID" to ibeacon?.uuid,
    "iBeacon major" to ibeacon?.major,
    "iBeacon minor" to ibeacon?.minor,
    "iBeacon RSSI@1m" to ibeacon?.rssiAtOneMeterDbm?.let { "$it dBm" },
    "Connectable" to
      when {
        !seenConnectable -> "No"
        seenNonConnectable -> "Sometimes"
        else -> "Yes"
      },
    "Address type" to addressType?.label,
    "Primary PHY" to primaryPhy?.label,
    "Secondary PHY" to secondaryPhy?.label,
    "Service UUIDs" to serviceUuids.joinToString().ifEmpty { null },
    "Service data" to if (serviceDataCount > 0) serviceDataCount.counted("entry", "entries") else null,
    "Manufacturer" to manufacturers.joinToString { it.name ?: it.idHex }.ifEmpty { null },
    "Apple type" to appleTypes.joinToString().ifEmpty { null },
    "Google type" to googleType,
    "Microsoft type" to microsoftType,
    "Adv flags" to advertiseFlags?.toByte()?.toPrefixedHex()
  )
