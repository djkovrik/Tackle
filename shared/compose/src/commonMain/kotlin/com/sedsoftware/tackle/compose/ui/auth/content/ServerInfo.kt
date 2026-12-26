package com.sedsoftware.tackle.compose.ui.auth.content

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.theme.TackleScreenPreview
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.auth_details
import tackle.shared.compose.generated.resources.auth_less

private const val SHORT_DESCRIPTION = 135

@Composable
internal fun ServerInfo(
    name: String,
    description: String,
    modifier: Modifier = Modifier,
    title: String = "",
) {
    var expanded by remember(description) { mutableStateOf(false) }
    val long = description.length > SHORT_DESCRIPTION || description.count { it == '\n' } > 2
    Column(modifier) {
        Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (title.isNotBlank() && !title.equals(name, ignoreCase = true)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (long) {
            MulberryButton(
                stringResource(if (expanded) Res.string.auth_less else Res.string.auth_details),
                onClick = { expanded = !expanded },
                priority = ButtonPriority.Text,
                trailingIcon = if (expanded) AtlasIcon.MATERIAL_EXPAND_LESS else AtlasIcon.MATERIAL_EXPAND_MORE,
            )
        }
        if (description.isNotBlank() && (!long || expanded)) {
            Text(
                description, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Preview
@Composable
private fun PreviewServerInfoLight() {
    TackleScreenPreview {
        ServerInfo(
            name = "Mastodon",
            description = "A general-purpose Mastodon server with a 500 character limit. All languages are welcome."
        )
    }
}

@Preview
@Composable
private fun PreviewServerInfoDark() {
    TackleScreenPreview(darkTheme = true) {
        ServerInfo(
            name = "Mastodon",
            description = "A general-purpose Mastodon server with a 500 character limit. All languages are welcome."
        )
    }
}
