package dev.thomasbuilds.spectre.help

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.thomasbuilds.spectre.ui.kit.SubScreen

@Composable
fun HelpScreen(onBack: () -> Unit) =
  SubScreen(title = "Help & Glossary", onBack = onBack) {
    item(key = "intro", contentType = "intro") {
      Text(
        "Plain-language definitions for the labels, acronyms, and readings shown across the app.",
        Modifier.padding(horizontal = 4.dp),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }
    glossary()
  }
