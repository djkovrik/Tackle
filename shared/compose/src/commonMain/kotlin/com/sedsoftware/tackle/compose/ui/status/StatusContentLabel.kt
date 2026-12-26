package com.sedsoftware.tackle.compose.ui.status

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.domain.model.Status
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.status_context_boost
import tackle.shared.compose.generated.resources.status_context_pinned
import tackle.shared.compose.generated.resources.status_context_reply
import tackle.shared.compose.generated.resources.status_context_thread

@Composable
internal fun StatusContentLabel(
    text: String,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
        Text(
            text = text,
            color = MaterialTheme.colorScheme.inverseOnSurface,
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .background(
                    color = MaterialTheme.colorScheme.inverseSurface.copy(
                        alpha = 0.75f
                    ),
                    shape = MaterialTheme.shapes.extraSmall,
                )
                .padding(all = 4.dp),
        )
    }
}

@Composable
internal fun StatusTopLabels(boostedBy: String, pinned: Boolean) {
    if (boostedBy.isNotBlank()) {
        ContextLabel(AtlasIcon.STATUS_REBLOG, stringResource(Res.string.status_context_boost, boostedBy))
    }
    if (pinned) {
        ContextLabel(AtlasIcon.STATUS_PINNED, stringResource(Res.string.status_context_pinned))
    }
}

@Composable
internal fun StatusReplyLabel(status: Status, expanded: Boolean) {
    val target = status.inReplyToAccountId
    if (target.isBlank() && status.inReplyToId.isBlank()) return

    val address = when {
        !expanded || target.isBlank() -> null
        target == status.account.id -> status.account.acct
        else -> status.mentions.singleOrNull { it.id == target }?.acct
    }
    val label = if (address.isNullOrBlank()) {
        stringResource(Res.string.status_context_thread)
    } else {
        stringResource(Res.string.status_context_reply, address)
    }
    ContextLabel(AtlasIcon.STATUS_REPLY, label)
}

@Composable
private fun ContextLabel(icon: AtlasIcon, text: String) {
    val pinned = icon == AtlasIcon.STATUS_PINNED
    val colors = MaterialTheme.colorScheme
    val color = if (pinned) colors.primary else colors.onSurfaceVariant
    val badge = if (pinned) {
        Modifier.background(color.copy(alpha = 0.08f), TackleShapes.control).padding(horizontal = 8.dp, vertical = 3.dp)
    } else {
        Modifier
    }
    Row(Modifier.padding(bottom = TackleSpacing.postBlock).then(badge), verticalAlignment = Alignment.CenterVertically) {
        AtlasGlyph(icon, Modifier.size(16.dp), tint = color)
        Text(text, Modifier.padding(start = 6.dp), color = color, style = MaterialTheme.typography.labelMedium)
    }
}
