package dev.thomasbuilds.spectre.ui.kit

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

private val CORNER = 24.dp
private val INNER_CORNER = 6.dp

// Between a card and the edge of the screen.
internal val PAGE_MARGIN = 12.dp

// Between the edge of a card and its text. Text outside of cards lines up with it.
internal val CARD_PADDING = 16.dp

internal val ROW_SPACING = 3.dp
internal val CARD_SHAPE = RoundedCornerShape(CORNER)

/** Together, the rows of a group look like one card. */
internal fun rowShape(index: Int, count: Int): Shape {
  val top = if (index == 0) CORNER else INNER_CORNER
  val bottom = if (index == count - 1) CORNER else INNER_CORNER
  return RoundedCornerShape(topStart = top, topEnd = top, bottomEnd = bottom, bottomStart = bottom)
}

/** The same for things next to each other. */
internal fun columnShape(index: Int, count: Int): Shape {
  val start = if (index == 0) CORNER else INNER_CORNER
  val end = if (index == count - 1) CORNER else INNER_CORNER
  return RoundedCornerShape(topStart = start, topEnd = end, bottomEnd = end, bottomStart = start)
}

@Composable
internal fun GroupTitle(text: String, modifier: Modifier = Modifier) = Text(
  text,
  modifier.semantics { heading() }.padding(start = CARD_PADDING, top = 14.dp, end = CARD_PADDING, bottom = 6.dp),
  color = MaterialTheme.colorScheme.onSurfaceVariant,
  style = MaterialTheme.typography.titleSmall
)
