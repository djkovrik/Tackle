@file:OptIn(ExperimentalDecomposeApi::class)

package com.sedsoftware.tackle.compose.ui.thread

import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.domain.model.Status
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.CompositionLocalProvider
import com.sedsoftware.tackle.compose.designsystem.layout.TackleScreenDefaults
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.decompose.extensions.compose.lazyitems.ChildItemsLifecycleController
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.designsystem.layout.TackleScreenTemplate
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.ui.alternatetext.LocalMediaList
import com.sedsoftware.tackle.compose.ui.status.PostDeletionFocus
import com.sedsoftware.tackle.compose.ui.status.StatusContent
import com.sedsoftware.tackle.thread.ThreadComponent
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.status_content_description_back
import tackle.shared.compose.generated.resources.thread_error
import tackle.shared.compose.generated.resources.thread_focus
import tackle.shared.compose.generated.resources.thread_replies
import tackle.shared.compose.generated.resources.thread_title
import tackle.shared.compose.generated.resources.thread_unavailable

@Composable
internal fun ThreadContent(component: ThreadComponent, modifier: Modifier = Modifier) = MulberryTheme {
    val model by component.model.subscribeAsState()
    val focus = remember(component) { PostDeletionFocus(model.lastDeletedId) }
    TackleScreenTemplate(
        titleResource = Res.string.thread_title,
        navigationIcon = AtlasIcon.EDITOR_BACK,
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
                        MulberryButton(text = stringResource(Res.string.common_retry), onClick = component::onRetry)
                    }
                }
            }
        } else {
            key(model.statusId) { ThreadPosts(component, model, focus) }
        }
    }
}

@Composable
private fun ThreadPosts(component: ThreadComponent, model: ThreadComponent.Model, focus: PostDeletionFocus) {
    val children by component.items.subscribeAsState()
    if (children.items.isEmpty()) return
    val rows = children.items
    val state = rememberSaveable(saver = threadPosition(rows)) {
        LazyListState(model.focusIndex.coerceIn(rows.indices))
    }
    focus.Track(rows, model.lastDeletedId, state)
    LazyColumn(state = state, modifier = Modifier.fillMaxSize()) {
        itemsIndexed(rows, key = { _, post -> post.id }) { index, post ->
            // Keep one lazy item per Decompose child, including after filtering and deletion.
            if (rows.getOrNull(index - 1)?.id == model.statusId) RepliesHeading()
            val selected = post.id == model.statusId
            val modifier = focus.modifier(post.id, focusable = selected)
            CompositionLocalProvider(LocalMediaList provides state) {
                StatusContent(component.items[post], if (selected) modifier.selectedHeading() else modifier)
            }
            if (index < rows.lastIndex) {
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

// Keys preserve an attached list. The back stack can also change while this screen is disposed.
private fun threadPosition(rows: List<Status>) = listSaver<LazyListState, Any>(
    save = { list ->
        val index = list.firstVisibleItemIndex
        listOf(
            index, list.firstVisibleItemScrollOffset, rows.getOrNull(index)?.id.orEmpty(),
            rows.getOrNull(index + 1)?.id.orEmpty(), rows.getOrNull(index - 1)?.id.orEmpty(),
        )
    },
    restore = { saved ->
        val (index, offset, anchor) = saved
        val match = rows.indexOfFirst { it.id == anchor }
        if (match >= 0) {
            LazyListState(match, offset as Int)
        } else {
            val nearest = saved.takeLast(2).firstNotNullOfOrNull { id ->
                rows.indexOfFirst { it.id == id }.takeIf { it >= 0 }
            }
            LazyListState(nearest ?: (index as Int).coerceIn(rows.indices))
        }
    },
)

@Composable
private fun Modifier.selectedHeading(): Modifier {
    val label = AnnotatedString(stringResource(Res.string.thread_focus))
    return semantics {
        heading()
        text = label
    }
}

@Composable
private fun RepliesHeading() {
    Text(
        text = stringResource(Res.string.thread_replies),
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp).semantics { heading() },
    )
}
