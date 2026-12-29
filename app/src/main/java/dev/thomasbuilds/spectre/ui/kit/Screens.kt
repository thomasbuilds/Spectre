package dev.thomasbuilds.spectre.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.plus
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.thomasbuilds.spectre.R
import java.io.Serializable

private const val STATUS_BAR_FADE_START = 0.7f

internal data class HelpText(val title: String, val text: String) : Serializable

/** Keeps what has the keyboard focus clear of the system bars. */
private class ClearOfBars(private val insets: WindowInsets, private val density: Density) : BringIntoViewSpec {
  override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
    val top = insets.getTop(density)
    return super.calculateScrollDistance(offset - top, size, containerSize - top - insets.getBottom(density))
  }
}

@Composable
internal fun ScreenSurface(title: String, content: @Composable () -> Unit) {
  val background = MaterialTheme.colorScheme.background
  val insets = WindowInsets.safeDrawing
  val density = LocalDensity.current

  Surface(Modifier.fillMaxSize().semantics { paneTitle = title }, color = background) {
    Box {
      CompositionLocalProvider(LocalBringIntoViewSpec provides remember(insets, density) { ClearOfBars(insets, density) }, content)
      Spacer(
        Modifier
          .fillMaxWidth()
          .windowInsetsTopHeight(WindowInsets.statusBars)
          .background(Brush.verticalGradient(STATUS_BAR_FADE_START to background, 1f to Color.Transparent))
      )
    }
  }
}

@Composable
internal fun SubScreen(title: String, onBack: () -> Unit, help: String? = null, content: LazyListScope.() -> Unit) {
  var showHelp by rememberSaveable { mutableStateOf(false) }
  val insets = WindowInsets.safeDrawing

  ScreenSurface(title) {
    Column {
      TopBar(
        title,
        onBack,
        Modifier.windowInsetsPadding(insets.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
        content = { if (help != null) InfoButton(title = title, onClick = { showHelp = true }) }
      )

      LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = insets.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal).asPaddingValues() +
          PaddingValues(start = PAGE_MARGIN, top = 8.dp, end = PAGE_MARGIN, bottom = 32.dp),
        content = content
      )
    }
  }

  if (showHelp && help != null) MessageDialog(title = title, text = help, onDismiss = { showHelp = false })
}

/** Without an arrow, the title lines up with the text in the cards. Buttons go into [content], at the end. */
@Composable
internal fun TopBar(
  title: String,
  onBack: (() -> Unit)?,
  modifier: Modifier = Modifier,
  subtitle: String? = null,
  content: @Composable () -> Unit = {}
) {
  Row(
    modifier
      .fillMaxWidth()
      .heightIn(min = 64.dp)
      .padding(start = if (onBack == null) PAGE_MARGIN + CARD_PADDING else 4.dp, end = PAGE_MARGIN),
    verticalAlignment = Alignment.CenterVertically
  ) {
    if (onBack != null) {
      IconButton(onClick = onBack) {
        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = "Back")
      }

      Spacer(Modifier.width(4.dp))
    }

    Column(Modifier.weight(1f)) {
      Text(
        title,
        Modifier.semantics { heading() },
        style = MaterialTheme.typography.titleLarge,
        overflow = TextOverflow.Ellipsis,
        maxLines = 3
      )

      if (!subtitle.isNullOrEmpty()) SmallText(subtitle)
    }

    content()
  }
}

@Composable
internal fun SmallText(
  text: String,
  modifier: Modifier = Modifier,
  color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
  fontFamily: FontFamily? = null
) = Text(text, modifier, color = color, fontFamily = fontFamily, style = MaterialTheme.typography.bodySmall)

@Composable
internal fun MessageDialog(
  title: String,
  text: String,
  onDismiss: () -> Unit,
  confirmLabel: String = "Got it",
  onConfirm: () -> Unit = onDismiss,
  dismissLabel: String? = null
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    confirmButton = { TextButton(onClick = onConfirm) { Text(confirmLabel) } },
    dismissButton = dismissLabel?.let { label -> { TextButton(onClick = onDismiss) { Text(label) } } },
    title = { Text(title) },
    text = {
      val scroll = rememberScrollState()

      // Focusable when it doesn't fit, so that a keyboard can scroll it.
      Text(text, Modifier.verticalScroll(scroll).focusable(enabled = scroll.maxValue > 0))
    }
  )
}
