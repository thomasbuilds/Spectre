package dev.thomasbuilds.spectre.ui.list

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.thomasbuilds.spectre.core.Source
import dev.thomasbuilds.spectre.ui.kit.BigNumber
import dev.thomasbuilds.spectre.ui.kit.CARD_PADDING
import dev.thomasbuilds.spectre.ui.kit.Curve
import dev.thomasbuilds.spectre.ui.kit.GroupTitle
import dev.thomasbuilds.spectre.ui.kit.PAGE_MARGIN
import dev.thomasbuilds.spectre.ui.kit.ROW_SPACING
import dev.thomasbuilds.spectre.ui.kit.SmallText
import dev.thomasbuilds.spectre.ui.kit.TopBar
import dev.thomasbuilds.spectre.ui.kit.formatLevel
import dev.thomasbuilds.spectre.ui.kit.rowShape
import dev.thomasbuilds.spectre.ui.kit.unit

private val FIXED_BUTTON_MIN_HEIGHT = 480.dp

/**
 * One signal: how strong it is now and over the last minute, then everything known about it. A button goes into [content], at the bottom.
 * The detail is null for a moment.
 */
@Composable
internal fun SignalDetailPage(
  source: Source,
  detail: SignalDetail?,
  onBack: (() -> Unit)?,
  onOpen: (String) -> Unit,
  modifier: Modifier = Modifier,
  hasResults: Boolean = false,
  results: LazyListScope.() -> Unit = {},
  content: @Composable () -> Unit = {}
) {
  // On a low screen, the button would hide everything else.
  val isButtonFixed = LocalWindowInfo.current.containerDpSize.height >= FIXED_BUTTON_MIN_HEIGHT
  val listState = rememberLazyListState()
  var hadResults by remember { mutableStateOf(hasResults) }

  // They can come in above or below the screen.
  LaunchedEffect(hasResults) {
    if (hasResults && !hadResults) listState.animateScrollToItem(if (isButtonFixed) 1 else 2)
    hadResults = hasResults
  }

  Column(modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
    TopBar(detail?.title.orEmpty(), onBack, subtitle = detail?.subtitle)
    if (detail == null) return@Column
    LazyColumn(Modifier.weight(1f), listState, contentPadding = PaddingValues(bottom = PAGE_MARGIN)) {
      item(key = "level", contentType = "level") { Level(detail, source) }
      if (!isButtonFixed) item(key = "button", contentType = "button") { content() }
      results()
      items(detail.facts.filter { it.facts.isNotEmpty() }, key = { it.title }, contentType = { "facts" }) { FactGroupCard(it) }
      if (detail.related != null) {
        item(key = "related", contentType = "title") { GroupTitle(detail.related.title, Modifier.padding(horizontal = PAGE_MARGIN)) }
        itemsIndexed(detail.related.rows, key = { _, row -> row.key }, contentType = { _, _ -> "row" }) { index, row ->
          SignalRowCard(
            row,
            source,
            rowShape(index, detail.related.rows.size),
            isOpen = false,
            onClick = { onOpen(row.key) },
            Modifier.padding(start = PAGE_MARGIN, end = PAGE_MARGIN, bottom = ROW_SPACING)
          )
        }
      }
    }

    if (isButtonFixed) content()
  }
}

@Composable
private fun Level(detail: SignalDetail, source: Source) {
  val colors = MaterialTheme.colorScheme
  val color = if (detail.isGone) colors.onSurfaceVariant else colors.onSurface

  Column(Modifier.focusable()) {
    Column(Modifier.semantics(mergeDescendants = true) {}.padding(horizontal = PAGE_MARGIN + CARD_PADDING)) {
      if (detail.level != null) {
        BigNumber(detail.level.formatLevel(), MaterialTheme.typography.displayLarge, color = color) {
          Text(source.unit, color = colors.onSurfaceVariant)
        }
      }

      when {
        detail.isGone -> Text("No longer detected", style = MaterialTheme.typography.headlineSmall)
        detail.note == null -> {}
        detail.level != null -> Text(detail.note, style = MaterialTheme.typography.headlineSmall)
        else -> Text(detail.note, Modifier.padding(vertical = 8.dp), color = colors.onSurfaceVariant)
      }
    }

    if (detail.trace.points.isNotEmpty()) {
      Curve(detail.trace, source.unit, color, Modifier.padding(vertical = 8.dp).fillMaxWidth().height(96.dp))
      SmallText("Last minute", Modifier.clearAndSetSemantics {}.padding(horizontal = PAGE_MARGIN + CARD_PADDING))
    }
  }
}

/** Focusable, like [Level], so that a keyboard can scroll the page. */
@Composable
private fun FactGroupCard(group: FactGroup) {
  Column(Modifier.focusable().padding(horizontal = PAGE_MARGIN)) {
    GroupTitle(group.title)
    FactRows(group.facts)
  }
}

@Composable
internal fun FactRows(facts: List<Fact>) {
  SelectionContainer {
    Column(verticalArrangement = Arrangement.spacedBy(ROW_SPACING)) {
      facts.forEachIndexed { index, fact ->
        FactRow(fact, Modifier.background(MaterialTheme.colorScheme.surface, rowShape(index, facts.size)))
      }
    }
  }
}

/** A long value gets its own line. */
@Composable
private fun FactRow(fact: Fact, modifier: Modifier) {
  FlowRow(
    modifier
      .fillMaxWidth()
      .semantics(mergeDescendants = true) {}
      .heightIn(min = 48.dp)
      .padding(horizontal = CARD_PADDING, vertical = 10.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalArrangement = Arrangement.Center,
    itemVerticalAlignment = Alignment.CenterVertically
  ) {
    Text(fact.label, Modifier.padding(end = 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(fact.value)
  }
}
