package com.sedsoftware.tackle.compose.ui.reactions

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.ui.instance.documentHost
import com.sedsoftware.tackle.domain.model.Field
import com.sedsoftware.tackle.utils.StringUtils
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.instance_link_failed

@Composable
internal fun PublicProfileField(field: Field) {
    val value = remember(field.value) { StringUtils.decodeHtml(field.value) }
    if (field.name.isBlank() && value.isBlank()) return

    // Only open a complete URL the reader can see, never a hidden HTML target.
    val isLink = remember(value) { documentHost(value) != null }
    val handler = LocalUriHandler.current
    var failed by remember(field) { mutableStateOf(false) }
    val action = if (!isLink) Modifier else Modifier.clickable {
        failed = runCatching { handler.openUri(value) }.isFailure
    }.heightIn(min = 48.dp)
    Column(Modifier.fillMaxWidth().then(action).semantics(mergeDescendants = true) {}) {
        if (field.name.isNotBlank()) {
            Text(field.name, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (value.isNotBlank()) {
            Text(
                value, style = MaterialTheme.typography.bodyLarge,
                color = if (isLink) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                textDecoration = if (isLink) TextDecoration.Underline else null,
            )
        }
        if (failed) {
            Text(
                stringResource(Res.string.instance_link_failed),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}
