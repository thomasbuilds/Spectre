package dev.thomasbuilds.spectre.overview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import dev.thomasbuilds.spectre.R
import dev.thomasbuilds.spectre.core.Source
import dev.thomasbuilds.spectre.core.SourceStatus
import dev.thomasbuilds.spectre.monitor.ScanState
import dev.thomasbuilds.spectre.ui.kit.CARD_PADDING
import dev.thomasbuilds.spectre.ui.kit.GroupTitle
import dev.thomasbuilds.spectre.ui.kit.PAGE_MARGIN
import dev.thomasbuilds.spectre.ui.kit.ROW_SPACING
import dev.thomasbuilds.spectre.ui.kit.SmallText
import dev.thomasbuilds.spectre.ui.kit.TopBar
import dev.thomasbuilds.spectre.ui.kit.WideButton
import dev.thomasbuilds.spectre.ui.kit.rowShape

private val SIDE_BY_SIDE_MIN_WIDTH = 520.dp

@Composable
internal fun OverviewPage(
  state: ScanState,
  onOpen: (Source) -> Unit,
  onFix: (Source, SourceStatus) -> Unit,
  onOpenRecon: () -> Unit,
  onOpenSettings: () -> Unit
) {
  Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
    TopBar("Spectre", onBack = null) {
      IconButton(onClick = onOpenRecon) {
        Icon(painterResource(R.drawable.ic_lan), contentDescription = "Local network scan")
      }

      IconButton(onClick = onOpenSettings) {
        Icon(painterResource(R.drawable.ic_settings), contentDescription = "Settings")
      }
    }

    BoxWithConstraints(Modifier.weight(1f)) {
      if (maxWidth < SIDE_BY_SIDE_MIN_WIDTH) {
        // The curve takes the space that is left. If that is too little, the page scrolls.
        Column(Modifier.verticalScroll(rememberScrollState()).heightIn(min = maxHeight).height(IntrinsicSize.Max)) {
          ExposureSummary(state.exposure, Modifier.weight(1f))
          Sources(state, onOpen, onFix)
        }
      } else {
        Row {
          ExposureSummary(state.exposure, Modifier.weight(1f))
          Sources(state, onOpen, onFix, Modifier.weight(1f).verticalScroll(rememberScrollState()))
        }
      }
    }
  }
}

@Composable
private fun Sources(state: ScanState, onOpen: (Source) -> Unit, onFix: (Source, SourceStatus) -> Unit, modifier: Modifier = Modifier) {
  Column(modifier.padding(start = PAGE_MARGIN, end = PAGE_MARGIN, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(ROW_SPACING)) {
    GroupTitle("Where it comes from")
    Source.entries.forEachIndexed { index, source ->
      val status = state[source].status

      SourceRow(
        source,
        state,
        rowShape(index, Source.entries.size),
        onClick = { if (status == SourceStatus.OK) onOpen(source) else onFix(source, status) }
      )
    }

    if (state.isLocationOff) {
      SmallText("Android hides all these signals while Location is off.", Modifier.padding(horizontal = CARD_PADDING, vertical = 8.dp))
      WideButton("Turn on Location", onClick = { onFix(Source.WIFI, SourceStatus.LOCATION_OFF) })
    }
  }
}
