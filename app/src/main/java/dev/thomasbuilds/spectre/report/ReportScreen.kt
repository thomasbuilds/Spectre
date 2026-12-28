package dev.thomasbuilds.spectre.report

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import dev.thomasbuilds.spectre.ui.kit.SmallText
import dev.thomasbuilds.spectre.ui.kit.SubScreen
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
        Modifier.padding(horizontal = 4.dp),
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

  Button(
    onClick = { if (report != null) context.copyToClipboard("Problem report", report.forGitHub()) },
    modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
    enabled = report != null
  ) {
    if (report == null) {
      CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
      Spacer(Modifier.width(8.dp))
      Text("Collecting…", color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else {
      Text("Copy report")
    }
  }
}

@Composable
private fun Section(text: String) {
  Surface(
    Modifier.fillMaxWidth().padding(vertical = 4.dp),
    shape = RoundedCornerShape(14.dp),
    color = MaterialTheme.colorScheme.surface
  ) {
    Column(Modifier.padding(12.dp)) {
      Text(
        text.substringBefore('\n'),
        Modifier.padding(bottom = 4.dp).semantics { heading() },
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary
      )

      SmallText(text.substringAfter('\n'), fontFamily = FontFamily.Monospace)
    }
  }
}

private fun String.forGitHub(): String = "<details><summary>Problem report</summary>\n\n```text\n$this\n```\n\n</details>"
