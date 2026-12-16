package com.sedsoftware.tackle.compose.ui.scheduled

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.TackleScreenDefaults
import com.sedsoftware.tackle.compose.TackleScreenTemplate
import com.sedsoftware.tackle.compose.widget.TackleButton
import com.sedsoftware.tackle.domain.model.ScheduledStatus
import com.sedsoftware.tackle.scheduled.ScheduledComponent
import com.sedsoftware.tackle.utils.DateTimeUtils
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.editor_back
import tackle.shared.compose.generated.resources.home_scheduled_posts
import tackle.shared.compose.generated.resources.scheduled_empty
import tackle.shared.compose.generated.resources.scheduled_error
import tackle.shared.compose.generated.resources.scheduled_hint
import tackle.shared.compose.generated.resources.scheduled_media
import tackle.shared.compose.generated.resources.scheduled_open
import tackle.shared.compose.generated.resources.scheduled_refresh
import tackle.shared.compose.generated.resources.status_content_description_back

@Composable
internal fun ScheduledContent(component: ScheduledComponent, modifier: Modifier = Modifier) {
    val model by component.model.subscribeAsState()
    val details by component.details.subscribeAsState()
    val listState = rememberLazyListState()
    val active = details.child?.instance
    if (active != null) {
        ScheduledDetailsContent(active, modifier)
        return
    }
    TackleScreenTemplate(
        titleResource = Res.string.home_scheduled_posts,
        navigationIcon = Res.drawable.editor_back,
        navigationDescription = stringResource(Res.string.status_content_description_back),
        onNavigationClick = component::onBack,
        actions = {
            IconButton(enabled = !model.loading, onClick = component::onRefresh) {
                Icon(painterResource(Res.drawable.scheduled_refresh), stringResource(Res.string.scheduled_refresh))
            }
        },
        colors = TackleScreenDefaults.colors(
            headerContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            headerContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        modifier = modifier,
    ) {
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
            items(model.items, key = { it.id }) { post ->
                val label = stringResource(Res.string.scheduled_open)
                Row(
                    modifier = Modifier.fillMaxWidth().clickable(onClickLabel = label) { component.onOpen(post.id) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ScheduledRow(post, Modifier.weight(1f))
                    Icon(
                        painterResource(Res.drawable.scheduled_open),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 12.dp),
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            item {
                val size = if (model.items.isEmpty()) Modifier.fillParentMaxSize() else Modifier.fillMaxWidth()
                Column(
                    modifier = size.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    when {
                        model.failed -> {
                            Text(stringResource(Res.string.scheduled_error), textAlign = TextAlign.Center)
                            TackleButton(text = stringResource(Res.string.common_retry), onClick = component::onRetry)
                        }
                        model.loading -> CircularProgressIndicator()
                        model.hasMore -> LaunchedEffect(model.pageRevision) { component.onLoadMore() }
                        model.items.isEmpty() -> EmptyQueue()
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyQueue() {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painterResource(Res.drawable.home_scheduled_posts),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(40.dp),
        )
        Text(stringResource(Res.string.scheduled_empty), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(
            stringResource(Res.string.scheduled_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun ScheduledRow(post: ScheduledStatus, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.fillMaxWidth().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painterResource(Res.drawable.home_scheduled_posts),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
            Text(
                DateTimeUtils.prettify(post.scheduledAt),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        val summary = post.params.spoilerText.ifBlank { post.params.text }
        Text(
            text = summary.ifBlank { stringResource(Res.string.scheduled_media) },
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}
