package dev.thomasbuilds.spectre.report

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import dev.thomasbuilds.spectre.ui.kit.CARD_PADDING
import dev.thomasbuilds.spectre.ui.kit.CARD_SHAPE
import dev.thomasbuilds.spectre.ui.kit.GroupTitle
import dev.thomasbuilds.spectre.ui.kit.SmallText
import dev.thomasbuilds.spectre.ui.kit.SubScreen
import dev.thomasbuilds.spectre.ui.kit.WideButton
import dev.thomasbuilds.spectre.ui.kit.copyToClipboard

private const val INTRO =
  "Paste this report into an issue on GitHub and write what went wrong. It has no names, addresses, or cell IDs, but the channels can show your region and carrier."

@Composable
fun ReportScreen(createReport: suspend () -> String, onBack: () -> Unit) {
  var report by rememberSaveable { mutableStateOf<String?>(null) }

  LaunchedEffect(Unit) {
    if (report == null) report = createReport()
  }

  SubScreen(title = "Report a problem", onBack = onBack) {
    item(key = "intro", contentType = "intro") {
      Text(
        INTRO,
        Modifier.padding(horizontal = CARD_PADDING),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }

    item(key = "copy", contentType = "copy") { CopyButton(report) }
    items(report?.split("\n\n").orEmpty(), contentType = { "section" }) { Section(it) }
  }
}

@Composable
private fun CopyButton(report: String?) {
  val context = LocalContext.current

  WideButton(
    if (report == null) "Collecting…" else "Copy report",
    onClick = { if (report != null) context.copyToClipboard("Problem report", report.forGitHub()) },
    Modifier.padding(top = 16.dp),
    isBusy = report == null
  )
}

@Composable
private fun Section(text: String) {
  GroupTitle(text.substringBefore('\n'))
  SmallText(
    text.substringAfter('\n'),
    Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, CARD_SHAPE).padding(CARD_PADDING),
    fontFamily = FontFamily.Monospace
  )
}

private fun String.forGitHub(): String = "<details><summary>Problem report</summary>\n\n```text\n$this\n```\n\n</details>"
