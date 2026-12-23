package dev.thomasbuilds.spectre.ui.list

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.thomasbuilds.spectre.ui.theme.LocalStatusColors

private const val DIMMED_ALPHA = 0.5f

data class Detail(
  val label: String,
  val value: String
)

/** One detail per row, without the rows whose value is null. */
internal fun detailsOf(vararg rows: Pair<String, Any?>): List<Detail> =
  rows.mapNotNull { (label, value) -> value?.let { Detail(label, "$it") } }

enum class TagTone { BADGE, NEUTRAL, POSITIVE, OUTLINED, EMPHASIZED }

@Composable
internal fun Tag(
  text: String,
  modifier: Modifier = Modifier,
  tone: TagTone = TagTone.NEUTRAL,
  onClick: (() -> Unit)? = null
) {
  val colors = MaterialTheme.colorScheme
  val statusColors = LocalStatusColors.current
  val labelMedium = MaterialTheme.typography.labelMedium
  val shape = if (tone == TagTone.BADGE) RoundedCornerShape(6.dp) else CircleShape
  val decoration =
    when (tone) {
      TagTone.POSITIVE -> Modifier.background(statusColors.green.copy(alpha = 0.15f), shape)
      TagTone.OUTLINED -> Modifier.border(1.dp, colors.primary, shape)
      TagTone.NEUTRAL, TagTone.EMPHASIZED, TagTone.BADGE -> Modifier.background(colors.surfaceVariant, shape)
    }
  Text(
    text,
    modifier
      .then(if (onClick == null) Modifier else Modifier.clip(shape).clickable(role = Role.Button, onClick = onClick))
      .then(decoration)
      .padding(horizontal = if (tone == TagTone.BADGE) 6.dp else 10.dp, vertical = 2.dp),
    color =
      when (tone) {
        TagTone.NEUTRAL, TagTone.EMPHASIZED -> colors.onSurfaceVariant
        TagTone.POSITIVE -> statusColors.greenText
        TagTone.OUTLINED -> colors.primary
        TagTone.BADGE -> colors.onSurface
      },
    style =
      if (tone == TagTone.EMPHASIZED) {
        labelMedium.copy(fontWeight = FontWeight.Bold, fontSize = 10.sp, letterSpacing = 0.5.sp)
      } else {
        labelMedium
      }
  )
}

@Composable
private fun LabeledValue(
  label: String,
  value: String,
  modifier: Modifier = Modifier
) {
  Row(modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.SpaceBetween) {
    Text(
      label,
      Modifier.padding(end = 8.dp),
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Text(value, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
  }
}

@Composable
internal fun DetailTable(
  details: List<Detail>,
  modifier: Modifier = Modifier
) {
  if (details.isEmpty()) return
  SelectionContainer {
    Column(
      modifier
        .fillMaxWidth()
        .padding(vertical = 4.dp)
        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp))
        .padding(horizontal = 12.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
      details.forEach { LabeledValue(it.label, it.value) }
    }
  }
}

@Composable
internal fun SignalRowHeader(
  tag: String,
  title: String,
  subtitle: List<String>,
  modifier: Modifier = Modifier,
  content: @Composable RowScope.() -> Unit = {}
) {
  Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Tag(tag, tone = TagTone.BADGE)
    Spacer(Modifier.width(12.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
      Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.bodyMedium)
        Text(
          // A line may break between two values, but not between a value and its unit.
          subtitle.joinToString(" · ") { it.replace(' ', '\u00A0') },
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
      content()
    }
  }
}

@Composable
internal fun ExpandableRow(
  expanded: Boolean,
  onToggle: () -> Unit,
  header: @Composable () -> Unit,
  modifier: Modifier = Modifier,
  dimmed: Boolean = false,
  horizontalPadding: Dp = 16.dp,
  verticalPadding: Dp = 6.dp,
  details: @Composable ColumnScope.() -> Unit
) {
  val expansion = if (expanded) "Expanded" else "Collapsed"
  Column(modifier.fillMaxWidth().alpha(if (dimmed) DIMMED_ALPHA else 1f)) {
    Box(
      Modifier
        .clickable(onClickLabel = if (expanded) "Collapse" else "Expand", onClick = onToggle)
        .semantics { stateDescription = if (dimmed) "$expansion, no longer detected" else expansion }
        .padding(horizontal = horizontalPadding, vertical = verticalPadding)
    ) {
      header()
    }
    AnimatedVisibility(visible = expanded) {
      Column(Modifier.padding(start = horizontalPadding, end = horizontalPadding, bottom = verticalPadding), content = details)
    }
  }
}
