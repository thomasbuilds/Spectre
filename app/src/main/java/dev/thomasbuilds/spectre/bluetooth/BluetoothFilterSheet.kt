package dev.thomasbuilds.spectre.bluetooth

import android.os.Build
import androidx.compose.runtime.Composable
import dev.thomasbuilds.spectre.ui.list.FilterSection
import dev.thomasbuilds.spectre.ui.list.FilterSheet
import dev.thomasbuilds.spectre.ui.list.MultiChoice
import dev.thomasbuilds.spectre.ui.list.ShowStaleSwitch
import dev.thomasbuilds.spectre.ui.list.SingleChoice
import dev.thomasbuilds.spectre.ui.list.TextFilterSection

@Composable
internal fun BluetoothFilterSheet(
  filters: BluetoothFilters,
  onFiltersChange: (BluetoothFilters) -> Unit,
  showStale: Boolean,
  onShowStaleChange: (Boolean) -> Unit,
  onDismiss: () -> Unit
) = FilterSheet(canReset = filters != BluetoothFilters(), onReset = { onFiltersChange(BluetoothFilters()) }, onDismiss) {
  FilterSection("Sort by") {
    SingleChoice(BluetoothSort.entries, filters.sort, label = { it.label }, onSelect = { onFiltersChange(filters.copy(sort = it)) })
  }

  FilterSection("Kind") {
    MultiChoice(BluetoothKind.entries, filters.kinds, label = { it.label }, onChange = { onFiltersChange(filters.copy(kinds = it)) })
  }

  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
    FilterSection("Address type") {
      MultiChoice(
        BleAddressType.entries,
        filters.addressTypes,
        label = { it.label },
        onChange = { onFiltersChange(filters.copy(addressTypes = it)) }
      )
    }
  }

  TextFilterSection(
    title = "Manufacturer filter",
    filter = filters.manufacturer,
    onFilterChange = { onFiltersChange(filters.copy(manufacturer = it)) },
    placeholder = "apple, google, microsoft",
    hint = "Use commas to filter several manufacturers at once. Matches manufacturer, vendor (e.g. Apple), or company ID (e.g. 0x004C)."
  )

  ShowStaleSwitch(
    checked = showStale,
    onCheckedChange = onShowStaleChange,
    description = "Keep devices listed after they stop being detected, grayed out."
  )
}
