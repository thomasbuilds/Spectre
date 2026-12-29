package dev.thomasbuilds.spectre.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/** Choices next to each other, one of them selected. */
@Composable
internal fun <T> Tiles(
  items: List<T>,
  isSelected: (T) -> Boolean,
  onSelect: (T) -> Unit,
  role: Role,
  isEnabled: (T) -> Boolean = { true },
  content: @Composable (T) -> Unit
) {
  val colors = MaterialTheme.colorScheme

  Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(ROW_SPACING)) {
    items.forEachIndexed { index, item ->
      val selected = isSelected(item)

      Column(
        Modifier
          .weight(1f)
          .fillMaxHeight()
          .clip(columnShape(index, items.size))
          .background(if (selected) colors.primary else colors.surface)
          .selectable(selected, enabled = isEnabled(item), role = role, onClick = { onSelect(item) })
          .padding(horizontal = 4.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
      ) {
        CompositionLocalProvider(LocalContentColor provides if (selected) colors.onPrimary else colors.onSurface) { content(item) }
      }
    }
  }
}
