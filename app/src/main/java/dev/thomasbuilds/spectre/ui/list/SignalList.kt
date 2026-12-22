package dev.thomasbuilds.spectre.ui.list

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.thomasbuilds.spectre.core.Signal
import dev.thomasbuilds.spectre.ui.kit.InfoButton

private val TOP_CORNERS = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp)
private val BOTTOM_CORNERS = RoundedCornerShape(bottomStart = 14.dp, bottomEnd = 14.dp)

internal fun <T : Signal> LazyListScope.signalList(
  title: String,
  rows: ListRows<T>,
  ready: Boolean,
  expandedKey: String?,
  onToggle: (String) -> Unit,
  header: @Composable (T) -> Unit,
  details: @Composable ColumnScope.(T) -> Unit,
  onHelp: (() -> Unit)? = null,
  helpTitle: String = title,
  isFiltered: Boolean = false,
  filteredEmptyText: String = "Nothing matches the current filter",
  subtitle: String? = null,
  actions: @Composable RowScope.() -> Unit = {}
) {
  item(key = "list-header", contentType = "listHeader") {
    Column(
      Modifier
        .padding(top = 24.dp)
        .fillMaxWidth()
        .background(MaterialTheme.colorScheme.surface, TOP_CORNERS)
        .padding(start = 16.dp, top = 16.dp, end = 16.dp)
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
          Text(title, Modifier.weight(1f, fill = false).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
          if (onHelp != null) InfoButton(title = helpTitle, onClick = onHelp, buttonSize = 20.dp, iconSize = 14.dp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically, content = actions)
      }
      if (subtitle != null) {
        Text(
          subtitle,
          Modifier.padding(top = 4.dp),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.primary
        )
      }
      HorizontalDivider(Modifier.padding(vertical = 10.dp))
      if (isFiltered) {
        Text(
          "Showing ${rows.signals.size - rows.departed.size} of ${rows.detected}",
          Modifier.padding(bottom = 8.dp),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
    }
  }
  if (rows.signals.isEmpty()) {
    item(key = "list-empty", contentType = "listEmpty") {
      Text(
        when {
          rows.detected > 0 -> filteredEmptyText
          ready -> "Nothing detected"
          else -> "Measuring…"
        },
        Modifier
          .fillMaxWidth()
          .background(MaterialTheme.colorScheme.surface, BOTTOM_CORNERS)
          .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }
    return
  }
  items(rows.signals, key = { it.key }, contentType = { "listRow" }) { row ->
    ExpandableRow(
      expanded = expandedKey == row.key,
      onToggle = { onToggle(row.key) },
      header = { header(row) },
      modifier = Modifier.background(MaterialTheme.colorScheme.surface),
      dimmed = row.isStale || row.key in rows.departed,
      details = { details(row) }
    )
  }
  item(key = "list-footer", contentType = "listFooter") {
    Box(Modifier.fillMaxWidth().height(16.dp).background(MaterialTheme.colorScheme.surface, BOTTOM_CORNERS))
  }
}
