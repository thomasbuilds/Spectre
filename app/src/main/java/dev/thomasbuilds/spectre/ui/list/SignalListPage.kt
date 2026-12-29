package dev.thomasbuilds.spectre.ui.list

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import dev.thomasbuilds.spectre.R
import dev.thomasbuilds.spectre.core.Source
import dev.thomasbuilds.spectre.ui.kit.BigNumber
import dev.thomasbuilds.spectre.ui.kit.CARD_PADDING
import dev.thomasbuilds.spectre.ui.kit.GroupTitle
import dev.thomasbuilds.spectre.ui.kit.HelpText
import dev.thomasbuilds.spectre.ui.kit.PAGE_MARGIN
import dev.thomasbuilds.spectre.ui.kit.ROW_SPACING
import dev.thomasbuilds.spectre.ui.kit.SmallText
import dev.thomasbuilds.spectre.ui.kit.noun
import dev.thomasbuilds.spectre.ui.kit.rowShape

/** What narrows a list down. The query is null while no one searches. */
internal class ListTools(val query: String?, val onQueryChange: (String?) -> Unit, val isFiltered: Boolean, val onOpenFilters: () -> Unit)

/** What the page shows below its header, one below the other. */
private sealed class ListItem(val key: String) {
  data class Row(val row: SignalRow, val shape: Shape) : ListItem(row.key)

  data class Title(val text: String) : ListItem(text)

  data class Note(val note: ListNote) : ListItem("note")

  data class Ranges(val all: List<SignalGroup>, val selected: SignalGroup) : ListItem("ranges")

  data object Empty : ListItem("empty")
}

/** A crowded list shows only one [range] at a time. */
private fun SignalList.items(range: SignalGroup?): List<ListItem> = buildList {
  fun addRows(rows: List<SignalRow>) = rows.forEachIndexed { index, row -> add(ListItem.Row(row, rowShape(index, rows.size))) }

  fun addGroup(title: String, rows: List<SignalRow>) {
    add(ListItem.Title(title))
    addRows(rows)
  }

  if (note != null) add(ListItem.Note(note))
  if (isEmpty) add(ListItem.Empty)
  groups.forEach { addGroup(it.title, it.rows) }
  if (range != null) {
    add(ListItem.Ranges(ranges, range))
    addRows(range.rows)
  } else {
    ranges.filter { it.rows.isNotEmpty() }.forEach { addGroup("Roughly ${it.title.replaceFirstChar(Char::lowercase)} away", it.rows) }
  }
}

/** By default, a list follows its top row, even if only that one moves. This keeps most rows in place, or the list at its top. */
@Composable
private fun LazyListState.KeepInPlace(items: List<ListItem>) = SideEffect {
  if (isScrollInProgress) return@SideEffect
  val indexes = items.withIndex().associate { (index, item) -> item.key to index }
  val moves = layoutInfo.visibleItemsInfo.mapNotNull { item -> indexes[item.key]?.minus(item.index) }
  val move = moves.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: 0
  val index = if (firstVisibleItemIndex == 0) 0 else (firstVisibleItemIndex + move).coerceAtLeast(0)
  requestScrollToItem(index, firstVisibleItemScrollOffset)
}

/** The list is null for a moment. */
@Composable
internal fun SignalListPage(
  source: Source,
  list: SignalList?,
  isReady: Boolean,
  tools: ListTools?,
  openKey: String?,
  onOpen: (String) -> Unit,
  onShowHelp: (HelpText) -> Unit,
  modifier: Modifier = Modifier
) {
  val listState = rememberLazyListState()
  var selectedRange by rememberSaveable { mutableStateOf<String?>(null) }
  var lastQuery by rememberSaveable { mutableStateOf(tools?.query) }

  LaunchedEffect(tools?.query) {
    if (tools?.query != lastQuery) listState.scrollToItem(0)
    lastQuery = tools?.query
  }

  // The nearest range with something in it, until the user chooses. While they look at it, it stays, even if it's empty for a moment.
  LaunchedEffect(list?.isCrowded) {
    if (list?.isCrowded == true && list.ranges.none { it.title == selectedRange && it.rows.isNotEmpty() }) {
      selectedRange = list.nearestRange.title
    }
  }

  Column(modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
    if (tools?.query == null) ListHeader(source, list, tools) else SearchField(tools.query, tools.onQueryChange)
    if (list == null) return@Column
    val range = if (list.isCrowded) list.ranges.find { it.title == selectedRange } ?: list.nearestRange else null
    val items = remember(list, range) { list.items(range) }
    listState.KeepInPlace(items)
    LazyColumn(
      Modifier.weight(1f),
      listState,
      contentPadding = PaddingValues(start = PAGE_MARGIN, end = PAGE_MARGIN, bottom = PAGE_MARGIN),
      verticalArrangement = Arrangement.spacedBy(ROW_SPACING)
    ) {
      items(items, key = { it.key }, contentType = { it::class }) { item ->
        when (item) {
          is ListItem.Row -> {
            SignalRowCard(
              item.row,
              source,
              item.shape,
              isOpen = openKey in item.row.signals,
              onClick = { onOpen(item.row.signals.first()) },
              Modifier.animateItem()
            )
          }

          is ListItem.Title -> {
            GroupTitle(item.text)
          }

          is ListItem.Note -> {
            Note(item.note, onShowHelp)
          }

          is ListItem.Ranges -> {
            Column {
              GroupTitle("${item.all.sumOf { it.liveCount }} others, by rough distance")
              RangeTiles(item.all, item.selected, onSelect = { selectedRange = it.title })
            }
          }

          ListItem.Empty -> {
            EmptyMessage(source, list, isReady)
          }
        }
      }
    }
  }
}

@Composable
private fun ListHeader(source: Source, list: SignalList?, tools: ListTools?) {
  Row(
    Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = PAGE_MARGIN + CARD_PADDING, end = PAGE_MARGIN),
    verticalAlignment = Alignment.CenterVertically
  ) {
    Box(Modifier.weight(1f)) {
      if (list != null) {
        BigNumber(
          "${list.count}",
          MaterialTheme.typography.displayMedium,
          Modifier.semantics(mergeDescendants = true) { heading() }
        ) {
          SmallText(if (list.count < list.detected) "of ${list.detected} ${source.title}" else source.title)
          SmallText(if (list.count == 1) source.noun else "${source.noun}s")
        }
      }
    }

    if (tools != null) {
      IconButton(onClick = { tools.onQueryChange("") }) {
        Icon(painterResource(R.drawable.ic_search), contentDescription = "Search")
      }

      val colors = MaterialTheme.colorScheme

      IconButton(
        onClick = tools.onOpenFilters,
        colors = if (tools.isFiltered) {
          IconButtonDefaults.iconButtonColors(colors.primary, colors.onPrimary)
        } else {
          IconButtonDefaults.iconButtonColors()
        }
      ) {
        Icon(painterResource(R.drawable.ic_tune), contentDescription = if (tools.isFiltered) "Filters, active" else "Filters")
      }
    }
  }
}

@Composable
private fun SearchField(query: String, onQueryChange: (String?) -> Unit) {
  // Not saved with the list, because the query is gone once the user leaves it.
  val state = remember { TextFieldState(query) }
  val focus = remember { FocusRequester() }
  val keyboard = LocalSoftwareKeyboardController.current
  val currentOnQueryChange by rememberUpdatedState(onQueryChange)
  LaunchedEffect(state) { snapshotFlow { state.text.toString() }.collect { currentOnQueryChange(it) } }
  LaunchedEffect(focus) {
    if (query.isEmpty()) focus.requestFocus()
  }

  BackHandler { onQueryChange(null) }
  TextField(
    state,
    Modifier.fillMaxWidth().padding(horizontal = PAGE_MARGIN, vertical = 4.dp).focusRequester(focus),
    placeholder = { Text("Name, maker, or address") },
    leadingIcon = {
      IconButton(onClick = { onQueryChange(null) }) {
        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = "Close search")
      }
    },
    trailingIcon = {
      if (state.text.isNotEmpty()) {
        IconButton(onClick = { state.clearText() }) {
          Icon(painterResource(R.drawable.ic_close), contentDescription = "Clear")
        }
      }
    },
    lineLimits = TextFieldLineLimits.SingleLine,
    keyboardOptions = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = ImeAction.Search),
    onKeyboardAction = { keyboard?.hide() },
    shape = CircleShape,
    colors = TextFieldDefaults.colors(
      focusedContainerColor = MaterialTheme.colorScheme.surface,
      unfocusedContainerColor = MaterialTheme.colorScheme.surface,
      focusedIndicatorColor = Color.Transparent,
      unfocusedIndicatorColor = Color.Transparent
    )
  )
}

@Composable
private fun Note(note: ListNote, onShowHelp: (HelpText) -> Unit) {
  Row(
    Modifier
      .clip(CircleShape)
      .clickable(onClickLabel = "Explain") { onShowHelp(note.help) }
      .padding(horizontal = CARD_PADDING, vertical = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalAlignment = Alignment.CenterVertically
  ) {
    SmallText(note.text, Modifier.weight(1f, fill = false))
    Icon(
      painterResource(R.drawable.ic_info),
      contentDescription = null,
      modifier = Modifier.size(16.dp),
      tint = MaterialTheme.colorScheme.onSurfaceVariant
    )
  }
}

@Composable
private fun EmptyMessage(source: Source, list: SignalList, isReady: Boolean) = Text(
  when {
    list.detected > 0 -> "Nothing matches"
    isReady -> "No ${source.noun}s detected"
    else -> "Measuring…"
  },
  Modifier.padding(horizontal = CARD_PADDING, vertical = 24.dp),
  color = MaterialTheme.colorScheme.onSurfaceVariant
)
