package dev.thomasbuilds.spectre.ui.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FilterAlt
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldLabelPosition
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import dev.thomasbuilds.spectre.ui.kit.SectionHeader
import dev.thomasbuilds.spectre.ui.kit.SingleChoice

@Composable
internal fun FilterSection(
  title: String,
  icon: ImageVector,
  content: @Composable () -> Unit
) = Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
  SectionHeader(title, icon = icon)
  content()
}

@Composable
internal fun TextFilterSection(
  title: String,
  filter: TextFilter,
  onFilterChange: (TextFilter) -> Unit,
  placeholder: String,
  hint: String
) {
  val colors = MaterialTheme.colorScheme
  val typography = MaterialTheme.typography
  FilterSection(title, Icons.Rounded.FilterAlt) {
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
    Text(hint, Modifier.padding(start = 4.dp, top = 2.dp), style = typography.bodySmall, color = colors.onSurfaceVariant)
  }
}

@Composable
internal fun ShowStaleSwitch(
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  description: String
) {
  FilterSection("No longer detected", Icons.Rounded.History) {
    SwitchRow(text = description, checked = checked, onCheckedChange = onCheckedChange)
  }
}

@Composable
private fun SwitchRow(
  text: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  modifier: Modifier = Modifier
) {
  Row(
    modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Text(
      text,
      Modifier.weight(1f),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.width(12.dp))
    Switch(checked = checked, onCheckedChange = null, modifier = Modifier.minimumInteractiveComponentSize())
  }
}
