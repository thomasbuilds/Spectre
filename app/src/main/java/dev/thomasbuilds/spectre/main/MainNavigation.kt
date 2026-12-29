package dev.thomasbuilds.spectre.main

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import dev.thomasbuilds.spectre.R
import dev.thomasbuilds.spectre.core.Source
import dev.thomasbuilds.spectre.ui.kit.icon
import dev.thomasbuilds.spectre.ui.kit.unscaled

private val RAIL_MIN_WIDTH = 600.dp
private val LABELED_RAIL_MIN_HEIGHT = 360.dp
private val BAR_HEIGHT = 64.dp
private val BAR_MARGIN = 6.dp

private class Tab(val source: Source?, val title: String, @DrawableRes val icon: Int)

private val TABS = listOf(Tab(null, "Overview", R.drawable.ic_logo)) + Source.entries.map { Tab(it, it.title, it.icon) }

/**
 * Puts the tabs below the pages, or next to them if there is room. It's one layout, so that a page keeps its state when the phone turns.
 * The pages get the space of the bar as insets, because one that fades out still needs it when the next page has no bar.
 */
@Composable
internal fun WithTabs(
  selected: Source?,
  hasBar: Boolean,
  onSelect: (Source?) -> Unit,
  pages: @Composable (barInsets: WindowInsets) -> Unit
) {
  val hasRail = LocalWindowInfo.current.containerDpSize.width >= RAIL_MIN_WIDTH
  val railInsets = if (hasRail) WindowInsets.safeDrawing.only(WindowInsetsSides.Start) else WindowInsets()
  val barInsets = if (hasRail) WindowInsets() else WindowInsets.navigationBars.add(WindowInsets(bottom = BAR_HEIGHT + BAR_MARGIN))

  // The keyboard would push the bar up.
  val isKeyboardOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0

  Row {
    if (hasRail) TabRail(selected, onSelect)
    Box(Modifier.weight(1f).consumeWindowInsets(railInsets)) {
      pages(barInsets)
      if (hasBar && !hasRail && !isKeyboardOpen) TabBar(selected, onSelect, Modifier.align(Alignment.BottomCenter))
    }
  }
}

@Composable
private fun TabBar(selected: Source?, onSelect: (Source?) -> Unit, modifier: Modifier) {
  ShortNavigationBar(
    modifier
      .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
      .padding(start = 8.dp, end = 8.dp, bottom = BAR_MARGIN)
      .height(BAR_HEIGHT)
      .clip(CircleShape),
    windowInsets = WindowInsets(left = 6.dp, right = 6.dp)
  ) {
    TABS.forEach { tab ->
      ShortNavigationBarItem(
        selected = tab.source == selected,
        onClick = { onSelect(tab.source) },
        icon = { TabIcon(tab) },
        label = { TabLabel(tab) }
      )
    }
  }
}

@Composable
private fun TabRail(selected: Source?, onSelect: (Source?) -> Unit) {
  val hasLabels = LocalWindowInfo.current.containerDpSize.height >= LABELED_RAIL_MIN_HEIGHT

  NavigationRail(Modifier.verticalScroll(rememberScrollState()), containerColor = MaterialTheme.colorScheme.background) {
    TABS.forEach { tab ->
      NavigationRailItem(
        selected = tab.source == selected,
        onClick = { onSelect(tab.source) },
        icon = { TabIcon(tab, description = if (hasLabels) null else tab.title) },
        label = if (hasLabels) ({ TabLabel(tab) }) else null
      )
    }
  }
}

@Composable
private fun TabIcon(tab: Tab, description: String? = null) = Icon(painterResource(tab.icon), description, Modifier.size(24.dp))

/** Has only as much room as the longest title needs. */
@Composable
private fun TabLabel(tab: Tab) = Text(tab.title, style = MaterialTheme.typography.labelMedium.unscaled(), softWrap = false, maxLines = 1)
