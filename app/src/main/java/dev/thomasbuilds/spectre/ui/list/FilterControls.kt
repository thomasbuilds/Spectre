package dev.thomasbuilds.spectre.ui.list

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldLabelPosition
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.thomasbuilds.spectre.ui.kit.SmallText
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FilterSheet(canReset: Boolean, onReset: () -> Unit, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
  val sheet = rememberBottomSheetState(SheetValue.Hidden)
  val scope = rememberCoroutineScope()

  // The text fields keep their own text, so the sheet closes.
  fun reset() {
    onReset()
    scope.launch {
      sheet.hide()
      onDismiss()
    }
  }

  ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
    Column(
      Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
      verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Filters", Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        TextButton(onClick = ::reset, enabled = canReset) { Text("Reset") }
      }

      content()
    }
  }
}

@Composable
internal fun FilterSection(title: String, content: @Composable () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
  Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
  content()
}

@Composable
internal fun <T> SingleChoice(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) =
  Chips(options, { it == selected }, label, onSelect, Role.RadioButton, Modifier.selectableGroup())

@Composable
internal fun <T> MultiChoice(options: List<T>, selected: Set<T>, label: (T) -> String, onChange: (Set<T>) -> Unit) =
  Chips(options, { it in selected }, label, { onChange(if (it in selected) selected - it else selected + it) }, Role.Checkbox)

@Composable
private fun <T> Chips(
  options: List<T>,
  isSelected: (T) -> Boolean,
  label: (T) -> String,
  onClick: (T) -> Unit,
  role: Role,
  modifier: Modifier = Modifier
) {
  val scheme = MaterialTheme.colorScheme
  val chipColors = FilterChipDefaults.filterChipColors(
    containerColor = scheme.surfaceVariant,
    labelColor = scheme.onSurface,
    selectedContainerColor = scheme.primary,
    selectedLabelColor = scheme.onPrimary
  )

  FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    options.forEach { option ->
      val selected = isSelected(option)

      FilterChip(
        selected = selected,
        onClick = { onClick(option) },
        label = { Text(label(option)) },
        modifier = Modifier.semantics { this.role = role },
        shape = CircleShape,
        colors = chipColors,
        border = BorderStroke(Dp.Hairline, if (selected) scheme.primary else scheme.outlineVariant)
      )
    }
  }
}

@Composable
internal fun TextFilterSection(title: String, filter: TextFilter, onFilterChange: (TextFilter) -> Unit, placeholder: String, hint: String) =
  FilterSection(title) {
    SingleChoice(FilterMode.entries, filter.mode, label = { it.label }, onSelect = { onFilterChange(filter.copy(mode = it)) })
    val state = rememberTextFieldState(filter.text)
    val currentOnChange by rememberUpdatedState { text: String -> onFilterChange(filter.copy(text = text)) }
    LaunchedEffect(state) { snapshotFlow { state.text.toString() }.collect { currentOnChange(it) } }
    OutlinedTextField(
      state,
      Modifier.fillMaxWidth(),
      labelPosition = TextFieldLabelPosition.Cutout(isAlwaysMinimized = true),
      label = { Text(title) },
      placeholder = { Text(placeholder) },
      lineLimits = TextFieldLineLimits.SingleLine,
      keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false)
    )

    SmallText(hint, Modifier.padding(start = 4.dp, top = 2.dp))
  }

@Composable
internal fun ShowStaleSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, description: String) =
  FilterSection("No longer detected") {
    Row(
      Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
      verticalAlignment = Alignment.CenterVertically
    ) {
      SmallText(description, Modifier.weight(1f))
      Spacer(Modifier.width(12.dp))
      Switch(checked = checked, onCheckedChange = null, modifier = Modifier.minimumInteractiveComponentSize())
    }
  }
