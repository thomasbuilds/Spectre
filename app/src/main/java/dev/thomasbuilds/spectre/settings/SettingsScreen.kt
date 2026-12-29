package dev.thomasbuilds.spectre.settings

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.thomasbuilds.spectre.R
import dev.thomasbuilds.spectre.ui.kit.CARD_PADDING
import dev.thomasbuilds.spectre.ui.kit.GroupTitle
import dev.thomasbuilds.spectre.ui.kit.ROW_SPACING
import dev.thomasbuilds.spectre.ui.kit.SmallText
import dev.thomasbuilds.spectre.ui.kit.SubScreen
import dev.thomasbuilds.spectre.ui.kit.Tiles
import dev.thomasbuilds.spectre.ui.kit.copyToClipboard
import dev.thomasbuilds.spectre.ui.kit.rowShape
import dev.thomasbuilds.spectre.ui.kit.startFirstAvailable

private const val GITHUB_REPO_URL = "https://github.com/thomasbuilds/Spectre"
private const val BTC_ADDRESS = "bc1qphgd8leqsf06qlm6jjxpuw2rtq9f9hdjnhfluh"
private const val XMR_ADDRESS = "85fzziWM1pH77HWHNhE6aAN9uaHrLL7CMFA72rVecmMDR1fUjfv9YmS6GGeiV3hDEn7e9d8v4hfMSRmmEp171fpR4nipNfZ"

@Composable
fun SettingsScreen(viewModel: SettingsViewModel, onBack: () -> Unit, onOpenHelp: () -> Unit, onOpenReport: () -> Unit) {
  val settings by viewModel.settings.collectAsStateWithLifecycle()
  val context = LocalContext.current
  val version = remember(context) {
    context.packageManager
      .getPackageInfo(context.packageName, 0)
      .versionName
      .orEmpty()
  }

  SubScreen(title = "Settings", onBack = onBack) {
    item(key = "theme", contentType = "group") {
      GroupTitle("Theme")
      Tiles(
        ThemeMode.entries,
        isSelected = { it == settings?.themeMode },
        onSelect = viewModel::setThemeMode,
        role = Role.RadioButton
      ) {
        Text(it.label, style = MaterialTheme.typography.titleSmall)
      }
    }

    item(key = "help", contentType = "group") {
      GroupTitle("Help")
      Rows(
        { LinkRow("Help & glossary", "What the labels, acronyms, and readings mean", onOpenHelp, it) },
        { LinkRow("Report a problem", "Facts about your phone for a bug report", onOpenReport, it) }
      )
    }

    item(key = "sponsor", contentType = "group") {
      GroupTitle("Sponsor")
      Rows({ AddressRow("Bitcoin", BTC_ADDRESS, it) }, { AddressRow("Monero", XMR_ADDRESS, it) })
      SmallText(
        "Spectre is free, open-source, and ad-free. If you find it useful, you can support the project and my broader open-source work.",
        Modifier.padding(horizontal = CARD_PADDING, vertical = 8.dp)
      )
    }

    item(key = "about", contentType = "group") {
      GroupTitle("About")
      Rows(
        { GitHubRow(it) },
        { InfoRow("Version", version, it) },
        { InfoRow("Package", context.packageName, it) },
        { SettingsRow(it.clickable(onClick = viewModel::reset)) { Text("Reset to defaults") } }
      )

      SmallText(
        "Spectre is a radio frequency and local network scanner. It listens for cellular, Wi-Fi, Bluetooth, and GNSS signals nearby.",
        Modifier.padding(horizontal = CARD_PADDING, vertical = 8.dp)
      )
    }
  }
}

/** Each row gets its share of the card. */
@Composable
private fun Rows(vararg rows: @Composable (Modifier) -> Unit) {
  Column(verticalArrangement = Arrangement.spacedBy(ROW_SPACING)) {
    rows.forEachIndexed { index, row ->
      row(Modifier.fillMaxWidth().clip(rowShape(index, rows.size)).background(MaterialTheme.colorScheme.surface))
    }
  }
}

@Composable
private fun SettingsRow(modifier: Modifier, content: @Composable RowScope.() -> Unit) {
  Row(
    modifier.heightIn(min = 56.dp).padding(horizontal = CARD_PADDING, vertical = 10.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
    content = content
  )
}

@Composable
private fun LinkRow(title: String, description: String, onClick: () -> Unit, modifier: Modifier) {
  SettingsRow(modifier.clickable(onClick = onClick)) {
    Column(Modifier.weight(1f)) {
      Text(title, style = MaterialTheme.typography.titleMedium)
      SmallText(description)
    }

    Text(
      "›",
      Modifier.clearAndSetSemantics {},
      style = MaterialTheme.typography.titleLarge,
      color = MaterialTheme.colorScheme.onSurfaceVariant
    )
  }
}

@Composable
private fun InfoRow(label: String, value: String, modifier: Modifier) {
  SettingsRow(modifier.semantics(mergeDescendants = true) {}) {
    Text(label, Modifier.padding(end = 8.dp))
    Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
  }
}

@Composable
private fun GitHubRow(modifier: Modifier) {
  val context = LocalContext.current

  SettingsRow(modifier.clickable { context.startFirstAvailable(Intent(Intent.ACTION_VIEW, GITHUB_REPO_URL.toUri())) }) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Icon(painterResource(R.drawable.ic_github), contentDescription = null, modifier = Modifier.size(20.dp))
      Spacer(Modifier.width(12.dp))
      Text("GitHub repo")
    }

    Icon(
      painterResource(R.drawable.ic_open_in_new),
      contentDescription = "Opens in browser",
      modifier = Modifier.size(18.dp),
      tint = MaterialTheme.colorScheme.onSurfaceVariant
    )
  }
}

@Composable
private fun AddressRow(coin: String, address: String, modifier: Modifier) {
  val context = LocalContext.current

  Column(modifier.clickable { context.copyToClipboard("$coin address", address) }.padding(horizontal = CARD_PADDING, vertical = 10.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text(coin, style = MaterialTheme.typography.titleSmall)
      SmallText("  · tap to copy")
    }

    SmallText(address, Modifier.padding(top = 4.dp), fontFamily = FontFamily.Monospace)
  }
}
