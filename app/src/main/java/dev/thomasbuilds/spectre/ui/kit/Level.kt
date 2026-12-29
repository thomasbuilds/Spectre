package dev.thomasbuilds.spectre.ui.kit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import dev.thomasbuilds.spectre.core.Trace

private val LEVEL_BAR_HEIGHT = 5.dp

// Small changes should look small.
private const val MIN_CURVE_HEIGHT_DB = 30f

/** For text that has just enough room, such as a huge number. It doesn't grow with the font size. */
@Composable
internal fun TextStyle.unscaled(): TextStyle = with(LocalDensity.current) {
  copy(fontSize = fontSize.value.dp.toSp(), lineHeight = lineHeight.value.dp.toSp(), letterSpacing = letterSpacing.value.dp.toSp())
}

/** A huge number with [content] next to it, or below if there is no room. */
@Composable
internal fun BigNumber(
  number: String,
  style: TextStyle,
  modifier: Modifier = Modifier,
  color: Color = Color.Unspecified,
  content: @Composable ColumnScope.() -> Unit
) {
  FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Text(number, Modifier.alignByBaseline(), color = color, style = style.unscaled(), softWrap = false)

    // With the full width as a minimum, the row knows its height before it breaks.
    Column(Modifier.alignByBaseline().width(IntrinsicSize.Max), content = content)
  }
}

@Composable
internal fun LevelBar(fraction: Float, modifier: Modifier = Modifier) {
  Box(modifier.height(LEVEL_BAR_HEIGHT).background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)) {
    Box(
      Modifier
        .fillMaxHeight()
        .fillMaxWidth(fraction)
        .widthIn(min = LEVEL_BAR_HEIGHT)
        .background(MaterialTheme.colorScheme.onSurface, CircleShape)
    )
  }
}

/** The last minute, from the left edge to a dot for the latest level. */
@Composable
internal fun Curve(trace: Trace, unit: String, color: Color, modifier: Modifier = Modifier) {
  val levels = trace.points.map { it.level }
  if (levels.isEmpty()) return
  val range = listOf(levels.min(), levels.max()).distinct().joinToString(" to ") { it.formatLevel() }

  Canvas(modifier.semantics { contentDescription = "Last minute: $range $unit" }) {
    val last = trace.points.last()
    val dotRadius = 5.dp.toPx()
    val height = maxOf(MIN_CURVE_HEIGHT_DB, (levels.max() - levels.min()).toFloat())
    val top = (levels.max() + levels.min() + height) / 2
    val end = size.width - PAGE_MARGIN.toPx() - CARD_PADDING.toPx() - dotRadius
    val points = trace.points.map {
      Offset(
        x = end * (1 - ((last.time - it.time) / Trace.SPAN).toFloat()),
        y = dotRadius + (size.height - 2 * dotRadius) * (top - it.level) / height
      )
    }

    val line = Path().apply {
      moveTo(points.first().x, points.first().y)
      points.drop(1).forEach { lineTo(it.x, it.y) }
    }

    drawPath(line, color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawCircle(color, dotRadius, points.last())
  }
}
