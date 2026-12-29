package dev.thomasbuilds.spectre.help

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.thomasbuilds.spectre.ui.kit.CARD_PADDING
import dev.thomasbuilds.spectre.ui.kit.SubScreen

@Composable
fun HelpScreen(onBack: () -> Unit) = SubScreen(title = "Help & glossary", onBack = onBack) {
  item(key = "intro", contentType = "intro") {
    Text(
      "Plain-language definitions for the labels, acronyms, and readings shown across the app.",
      Modifier.padding(horizontal = CARD_PADDING),
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant
    )
  }

  glossary()
}
