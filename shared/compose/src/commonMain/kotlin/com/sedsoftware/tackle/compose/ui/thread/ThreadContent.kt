@file:OptIn(ExperimentalDecomposeApi::class)

package com.sedsoftware.tackle.compose.ui.thread

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.decompose.extensions.compose.lazyitems.ChildItemsLifecycleController
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.TackleScreenDefaults
import com.sedsoftware.tackle.compose.TackleScreenTemplate
import com.sedsoftware.tackle.compose.ui.status.PostDeletionFocus
import com.sedsoftware.tackle.compose.ui.status.StatusContent
import com.sedsoftware.tackle.compose.widget.TackleButton
import com.sedsoftware.tackle.thread.ThreadComponent
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.editor_back
import tackle.shared.compose.generated.resources.status_content_description_back
import tackle.shared.compose.generated.resources.thread_error
import tackle.shared.compose.generated.resources.thread_focus
import tackle.shared.compose.generated.resources.thread_title
import tackle.shared.compose.generated.resources.thread_unavailable

@Composable
internal fun ThreadContent(component: ThreadComponent, modifier: Modifier = Modifier) {
    val model by component.model.subscribeAsState()
    val focus = remember(component) { PostDeletionFocus(model.lastDeletedId) }
    TackleScreenTemplate(
        titleResource = Res.string.thread_title,
        navigationIcon = Res.drawable.editor_back,
        navigationDescription = stringResource(Res.string.status_content_description_back),
        onNavigationClick = component::onBack,
        colors = TackleScreenDefaults.colors(
            headerContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            headerContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
        modifier = modifier,
    ) {
        if (model.loading || model.failed || model.unavailable) {
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            ) {
                when {
                    model.loading -> CircularProgressIndicator()
                    model.unavailable -> {
                        focus.Track(emptyList(), model.lastDeletedId)
                        Text(
                            stringResource(Res.string.thread_unavailable),
                            modifier = focus.modifier(focusable = true).semantics { heading() },
                            textAlign = TextAlign.Center,
                        )
                    }
                    else -> {
                        Text(stringResource(Res.string.thread_error), textAlign = TextAlign.Center)
                        TackleButton(text = stringResource(Res.string.common_retry), onClick = component::onRetry)
                    }
                }
            }
        } else {
            ThreadPosts(component, model, focus)
        }
    }
}

@Composable
private fun ThreadPosts(component: ThreadComponent, model: ThreadComponent.Model, focus: PostDeletionFocus) {
    val children by component.items.subscribeAsState()
    if (children.items.isEmpty()) return
    val state = rememberLazyListState(initialFirstVisibleItemIndex = model.focusIndex.coerceAtLeast(0))
    focus.Track(children.items, model.lastDeletedId, state)
    LazyColumn(state = state, modifier = Modifier.fillMaxSize()) {
        itemsIndexed(children.items, key = { _, post -> post.id }) { index, post ->
            if (post.id == model.statusId) {
                Column(Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.07f))) {
                    Text(
                        text = stringResource(Res.string.thread_focus),
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(start = 16.dp, top = 12.dp).semantics { heading() },
                    )
                    StatusContent(component.items[post], focus.modifier(post.id, focusable = true))
                }
            } else {
                StatusContent(component.items[post], focus.modifier(post.id))
            }
            if (index < children.items.lastIndex) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
            }
        }
    }
    ChildItemsLifecycleController(
        items = component.items,
        lazyListState = state,
        forwardPreloadCount = 1,
        backwardPreloadCount = 1,
        itemIndexConverter = { it },
    )
}
