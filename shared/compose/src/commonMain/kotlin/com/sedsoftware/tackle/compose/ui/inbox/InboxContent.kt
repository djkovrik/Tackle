package com.sedsoftware.tackle.compose.ui.inbox

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.TackleScreenTemplate
import com.sedsoftware.tackle.compose.ui.reactions.Retry
import com.sedsoftware.tackle.compose.widget.TackleAppBarButton
import com.sedsoftware.tackle.compose.widget.TackleButton
import com.sedsoftware.tackle.domain.model.Conversation
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.inbox.InboxComponent
import com.sedsoftware.tackle.inbox.InboxComponent.Model
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_cancel
import tackle.shared.compose.generated.resources.editor_back
import tackle.shared.compose.generated.resources.inbox_confirm
import tackle.shared.compose.generated.resources.inbox_conversation
import tackle.shared.compose.generated.resources.inbox_empty
import tackle.shared.compose.generated.resources.inbox_failed
import tackle.shared.compose.generated.resources.inbox_new
import tackle.shared.compose.generated.resources.inbox_read
import tackle.shared.compose.generated.resources.inbox_remove
import tackle.shared.compose.generated.resources.inbox_remove_prompt
import tackle.shared.compose.generated.resources.inbox_title
import tackle.shared.compose.generated.resources.inbox_unavailable
import tackle.shared.compose.generated.resources.inbox_unread
import tackle.shared.compose.generated.resources.quotes_filtered
import tackle.shared.compose.generated.resources.quotes_open
import tackle.shared.compose.generated.resources.reactions_load_more
import tackle.shared.compose.generated.resources.scheduled_refresh
import tackle.shared.compose.generated.resources.status_content_description_back
import tackle.shared.compose.generated.resources.thread_open

@Composable
internal fun InboxContent(component: InboxComponent, modifier: Modifier = Modifier) {
    val model by component.model.subscribeAsState()
    val idle = !model.loading && model.busyId == null && model.removing == null
    TackleScreenTemplate(
        modifier = modifier,
        titleResource = Res.string.inbox_title,
        navigationIcon = Res.drawable.editor_back,
        navigationDescription = stringResource(Res.string.status_content_description_back),
        onNavigationClick = component::onBackClick,
        actions = {
            TackleAppBarButton(
                iconRes = Res.drawable.scheduled_refresh,
                contentDescriptionRes = Res.string.scheduled_refresh,
                enabled = idle,
                onClick = component::refresh,
            )
        },
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                TackleButton(
                    text = stringResource(Res.string.inbox_new),
                    modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(),
                    enabled = model.removing == null,
                    onClick = component::onNewMessageClick,
                )
            }
            items(model.conversations, key = { it.id }) { conversation ->
                ConversationRow(component, conversation, model, idle)
            }
            item {
                when {
                    model.loading -> CircularProgressIndicator(Modifier.padding(16.dp))
                    model.failed -> Retry(stringResource(Res.string.inbox_failed), component::onRetryClick, enabled = idle)
                    model.hasMore -> TextButton(onClick = component::onLoadMore, enabled = idle) {
                        Text(stringResource(Res.string.reactions_load_more))
                    }
                    model.conversations.isEmpty() -> Text(stringResource(Res.string.inbox_empty), Modifier.padding(16.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConversationRow(component: InboxComponent, conversation: Conversation, model: Model, idle: Boolean) {
    val status = conversation.lastStatus?.takeIf { it.id.isNotBlank() }
    val open = if (status == null || model.removing != null) Modifier else Modifier.clickable(
        role = Role.Button,
        onClickLabel = stringResource(Res.string.thread_open),
    ) { component.onConversationClick(conversation.id) }
    OutlinedCard(Modifier.widthIn(max = 560.dp).fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().then(open).padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)) {
            if (conversation.unread) {
                Text(
                    text = stringResource(Res.string.inbox_unread),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            Text(
                text = conversation.accounts.joinToString { "@" + it.acct.removePrefix("@") }
                    .ifBlank { stringResource(Res.string.inbox_conversation) },
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = messagePreview(status),
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        if (model.busyId == conversation.id) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (model.removing?.id == conversation.id) {
            ConfirmRemoval(component)
        } else {
            FlowRow(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                if (conversation.unread) {
                    TextButton(onClick = { component.onReadClick(conversation.id) }, enabled = idle) {
                        Text(stringResource(Res.string.inbox_read))
                    }
                }
                TextButton(onClick = { component.onRemoveClick(conversation.id) }, enabled = idle) {
                    Text(stringResource(Res.string.inbox_remove))
                }
            }
        }
    }
}

@Composable
private fun messagePreview(status: Status?): String = when {
    status == null -> stringResource(Res.string.inbox_unavailable)
    status.filtered.isNotEmpty() -> stringResource(Res.string.quotes_filtered)
    status.spoilerText.isNotBlank() -> status.spoilerText
    status.sensitive || status.contentAsPlainText.isBlank() -> stringResource(Res.string.quotes_open)
    else -> status.contentAsPlainText
}

@Composable
private fun ConfirmRemoval(component: InboxComponent) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(stringResource(Res.string.inbox_remove_prompt), style = MaterialTheme.typography.bodyMedium)
        Row(Modifier.align(Alignment.End)) {
            TextButton(onClick = component::onRemoveDismiss) {
                Text(stringResource(Res.string.common_cancel))
            }
            TextButton(
                onClick = component::onRemoveConfirm,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) {
                Text(stringResource(Res.string.inbox_confirm))
            }
        }
    }
}
