package com.sedsoftware.tackle.compose.ui.inbox

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.extension.getSimplifiedDate
import com.sedsoftware.tackle.compose.ui.reactions.ProfileAvatar
import com.sedsoftware.tackle.compose.ui.reactions.handle
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.Conversation
import com.sedsoftware.tackle.inbox.InboxComponent
import com.sedsoftware.tackle.inbox.canOpenThread
import com.sedsoftware.tackle.inbox.filteredPreview
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.inbox_conversation
import tackle.shared.compose.generated.resources.inbox_others
import tackle.shared.compose.generated.resources.inbox_unavailable
import tackle.shared.compose.generated.resources.inbox_unread
import tackle.shared.compose.generated.resources.inbox_warning
import tackle.shared.compose.generated.resources.quotes_filtered
import tackle.shared.compose.generated.resources.quotes_open
import tackle.shared.compose.generated.resources.thread_open

@Composable
internal fun ConversationRow(
    component: InboxComponent,
    model: InboxComponent.Model,
    row: Conversation,
    focus: FocusRequester?,
    open: () -> Unit,
) {
    val names = row.accounts.joinToString { it.name() }.ifBlank { stringResource(Res.string.inbox_conversation) }
    Row(Modifier.fillMaxWidth()) {
        // Dispose the previous click target when pagination replaces a conversation's last post.
        key(row.lastStatus?.id) {
            val target = if (focus != null) Modifier.focusRequester(focus) else Modifier
            ConversationBody(row, names, model.removing == null, target.weight(1f), open)
        }
        Box(Modifier.padding(top = 8.dp, end = 4.dp).size(48.dp)) {
            ConversationMenu(component, model, row, names)
        }
    }
}

private fun Account.name() = displayName.ifBlank { username }.ifBlank { handle() }

@Composable
private fun ConversationBody(
    row: Conversation,
    names: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    open: () -> Unit,
) {
    val unread = stringResource(Res.string.inbox_unread)
    val preview = messagePreview(row)
    val date = row.lastStatus?.takeIf { it.id.isNotBlank() }?.createdAtShort?.getSimplifiedDate()
    val time = when {
        date == null -> ""
        date.first < 0 -> stringResource(date.second)
        else -> "${date.first}${stringResource(date.second)}"
    }
    val group = row.accounts.size > 1
    val handles = row.accounts.joinToString { it.handle() }
    var focused by remember { mutableStateOf(false) }
    val ring = if (focused) Modifier.border(2.dp, MaterialTheme.colorScheme.primary) else Modifier
    val action = if (row.canOpenThread && enabled) {
        Modifier.clickable(role = Role.Button, onClickLabel = stringResource(Res.string.thread_open), onClick = open)
    } else Modifier.focusable(enabled)
    BoxWithConstraints(
        modifier.fillMaxWidth().testTag("inbox-open-${row.id}").onFocusChanged { focused = it.isFocused }
            .semantics(mergeDescendants = true) {
                if (row.unread) stateDescription = unread
                if (group) contentDescription = listOf(names, handles, time, preview).filter { it.isNotBlank() }.joinToString(". ")
            }.then(action).then(ring).padding(start = 14.dp, top = 12.dp, end = 4.dp, bottom = 12.dp),
    ) {
        val compact = maxWidth <= 256.dp * LocalDensity.current.fontScale
        val muted = MaterialTheme.colorScheme.onSurfaceVariant
        Column {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Faces(row)
                Column(Modifier.weight(1f)) {
                    Text(
                        if (row.accounts.size > 2) row.accounts.take(2).joinToString { it.name() } else names,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (row.unread) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    if (!group && handles.isNotBlank()) {
                        Text(handles, color = muted, style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    } else if (row.accounts.size > 2) {
                        Text(stringResource(Res.string.inbox_others, row.accounts.size - 2), style = MaterialTheme.typography.bodyMedium)
                    }
                    if (compact && time.isNotEmpty()) Text(time, color = muted, style = MaterialTheme.typography.bodySmall)
                }
                if (!compact && time.isNotEmpty()) Text(time, color = muted, style = MaterialTheme.typography.bodySmall)
            }
            Text(
                preview, Modifier.padding(start = if (compact) 0.dp else 54.dp, top = 6.dp),
                style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                color = if (row.canOpenThread) MaterialTheme.colorScheme.onSurface else muted,
            )
        }
    }
}

@Composable
private fun Faces(row: Conversation) {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.size(44.dp)) {
        row.accounts.firstOrNull()?.let { ProfileAvatar(it, Modifier.size(if (row.accounts.size > 1) 30.dp else 44.dp)) }
        row.accounts.getOrNull(1)?.let {
            ProfileAvatar(it, Modifier.align(Alignment.BottomEnd).size(34.dp).border(2.dp, colors.surface, CircleShape).padding(2.dp))
        }
        if (row.unread) {
            Box(
                Modifier.align(Alignment.TopEnd).size(15.dp).border(2.dp, colors.surface, CircleShape)
                    .background(colors.primary, CircleShape)
            )
        }
    }
}

// Select one safe string before creating any Text or semantics node, including unmerged children.
@Composable
private fun messagePreview(row: Conversation): String {
    val status = row.lastStatus
    return when {
        status == null || status.id.isBlank() -> stringResource(Res.string.inbox_unavailable)
        row.filteredPreview -> stringResource(Res.string.quotes_filtered)
        status.spoilerText.isNotBlank() -> stringResource(Res.string.inbox_warning, status.spoilerText)
        status.sensitive || status.reblog != null || status.contentAsPlainText.isBlank() -> stringResource(Res.string.quotes_open)
        else -> status.contentAsPlainText
    }
}
