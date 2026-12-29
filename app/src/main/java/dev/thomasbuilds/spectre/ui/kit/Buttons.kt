package dev.thomasbuilds.spectre.ui.kit

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.thomasbuilds.spectre.R

/** The one thing to do on a page. While it's busy, it says how far it is. */
@Composable
internal fun WideButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  isBusy: Boolean = false
) {
  val colors = MaterialTheme.colorScheme

  Button(
    onClick = onClick,
    modifier = modifier.fillMaxWidth().heightIn(min = 56.dp),
    enabled = enabled && !isBusy,
    colors = ButtonDefaults.buttonColors(
      disabledContainerColor = colors.surface,
      disabledContentColor = colors.onSurfaceVariant
    )
  ) {
    if (isBusy) {
      CircularProgressIndicator(Modifier.size(16.dp), color = colors.onSurfaceVariant, strokeWidth = 2.dp)
      Spacer(Modifier.width(10.dp))
    }

    Text(text, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
  }
}

@Composable
internal fun InfoButton(title: String, onClick: () -> Unit) {
  IconButton(onClick = onClick) {
    Icon(
      painterResource(R.drawable.ic_info),
      contentDescription = "Help: $title",
      modifier = Modifier.size(20.dp),
      tint = MaterialTheme.colorScheme.onSurfaceVariant
    )
  }
}
