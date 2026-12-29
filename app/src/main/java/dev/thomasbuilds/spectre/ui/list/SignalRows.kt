package dev.thomasbuilds.spectre.ui.list

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.thomasbuilds.spectre.core.Source
import dev.thomasbuilds.spectre.ui.kit.CARD_PADDING
import dev.thomasbuilds.spectre.ui.kit.LevelBar
import dev.thomasbuilds.spectre.ui.kit.SmallText
import dev.thomasbuilds.spectre.ui.kit.Tiles
import dev.thomasbuilds.spectre.ui.kit.formatLevel
import dev.thomasbuilds.spectre.ui.kit.fractionOf
import dev.thomasbuilds.spectre.ui.kit.unit
import dev.thomasbuilds.spectre.ui.theme.LocalStatusColors

private const val STALE_ALPHA = 0.5f
private const val MAX_FONT_SCALE_SIDE_BY_SIDE = 1.5f

@Composable
internal fun SignalRowCard(
  row: SignalRow,
  source: Source,
  shape: Shape,
  isOpen: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  val colors = MaterialTheme.colorScheme
  val cardModifier = modifier
    .fillMaxWidth()
    .heightIn(min = 56.dp)
    .clip(shape)
    .background(if (isOpen) colors.surfaceVariant else colors.surface)
    .clickable(onClickLabel = "Show details", onClick = onClick)
    .semantics { if (row.isStale) stateDescription = "No longer detected" }
    .alpha(if (row.isStale) STALE_ALPHA else 1f)
    .padding(horizontal = CARD_PADDING, vertical = 6.dp)

  // With a huge font, names would break in the middle of a word.
  if (LocalDensity.current.fontScale > MAX_FONT_SCALE_SIDE_BY_SIDE) {
    Column(cardModifier) {
      RowText(row)
      Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        RowLevel(row.level, source)
        if (row.level != null) LevelBar(source.fractionOf(row.level), Modifier.weight(1f))
      }
    }
  } else {
    Row(cardModifier, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
      RowText(row, Modifier.weight(1f))
      Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        RowLevel(row.level, source)
        if (row.level != null) LevelBar(source.fractionOf(row.level), Modifier.width(56.dp))
      }
    }
  }
}

@Composable
private fun RowText(row: SignalRow, modifier: Modifier = Modifier) {
  Column(modifier) {
    Text(row.title, style = MaterialTheme.typography.titleMedium, overflow = TextOverflow.Ellipsis, maxLines = 2)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      if (row.isInUse) InUseDot(Modifier.align(Alignment.Top))
      SmallText(row.subtitle)
    }
  }
}

/** Stays next to the first line of the text. */
@Composable
private fun InUseDot(modifier: Modifier) {
  val lineHeight = with(LocalDensity.current) { MaterialTheme.typography.bodySmall.lineHeight.toDp() }

  Box(modifier.height(lineHeight), contentAlignment = Alignment.Center) {
    Box(Modifier.size(8.dp).background(LocalStatusColors.current.green, CircleShape))
  }
}

@Composable
private fun RowLevel(level: Int?, source: Source) {
  Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
    Text(level?.formatLevel() ?: "–", Modifier.alignByBaseline(), style = MaterialTheme.typography.titleMedium)
    SmallText(source.unit, Modifier.alignByBaseline())
  }
}

/** How many signals are in each range. The rows of the selected one follow below. */
@Composable
internal fun RangeTiles(ranges: List<SignalGroup>, selected: SignalGroup, onSelect: (SignalGroup) -> Unit) = Tiles(
  ranges,
  isSelected = { it.title == selected.title },
  onSelect = onSelect,
  role = Role.Tab,
  isEnabled = { it.rows.isNotEmpty() }
) {
  Text("${it.liveCount}", style = MaterialTheme.typography.headlineSmall)
  Text(it.title, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall)
}
