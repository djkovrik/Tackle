package com.sedsoftware.tackle.compose.ui.inbox

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.TackleScreenTemplate
import com.sedsoftware.tackle.compose.ui.reactions.PreserveRowOffset
import com.sedsoftware.tackle.compose.widget.TackleAppBarButton
import com.sedsoftware.tackle.domain.model.Conversation
import com.sedsoftware.tackle.inbox.InboxComponent
import com.sedsoftware.tackle.inbox.InboxComponent.Model
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.editor_back
import tackle.shared.compose.generated.resources.editor_edit
import tackle.shared.compose.generated.resources.inbox_empty
import tackle.shared.compose.generated.resources.inbox_failed
import tackle.shared.compose.generated.resources.inbox_new
import tackle.shared.compose.generated.resources.inbox_title
import tackle.shared.compose.generated.resources.reactions_load_more
import tackle.shared.compose.generated.resources.scheduled_refresh
import tackle.shared.compose.generated.resources.status_content_description_back

@Composable
internal fun InboxContent(component: InboxComponent, modifier: Modifier = Modifier) {
    MulberryTheme {
        Surface(modifier.fillMaxSize()) { InboxScreen(component) }
    }
}

@Composable
private fun InboxScreen(component: InboxComponent) {
    val model = component.model.subscribeAsState().value
    val compose = remember { FocusRequester() }
    val dismiss = { component.ifCurrent(model) { onRemoveDismiss() } }
    TackleScreenTemplate(
        modifier = Modifier.onPreviewKeyEvent {
            if (model.removing != null && it.key == Key.Escape && it.type == KeyEventType.KeyDown) {
                dismiss()
                true
            } else false
        },
        titleResource = Res.string.inbox_title,
        navigationIcon = Res.drawable.editor_back,
        navigationDescription = stringResource(Res.string.status_content_description_back),
        onNavigationClick = {
            if (model.removing != null) dismiss() else component.onBackClick()
        },
        actions = {
            TackleAppBarButton(
                modifier = Modifier.focusRequester(compose),
                iconRes = Res.drawable.editor_edit,
                contentDescriptionRes = Res.string.inbox_new,
                enabled = model.available && model.removing == null,
                onClick = { component.ifCurrent(model) { onNewMessageClick() } },
            )
        },
    ) {
        if (!model.available) return@TackleScreenTemplate
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            ConversationList(component, model, compose, Modifier.weight(1f).widthIn(max = 640.dp).fillMaxWidth())
            if (model.removing != null) {
                ConfirmRemoval(dismiss) { component.ifCurrent(model) { onRemoveConfirm() } }
            }
        }
    }
}

private class InboxPress {
    var first: Pair<String?, Int>? = null
}

private fun LazyListState.firstRow(): Pair<String?, Int> {
    val first = layoutInfo.visibleItemsInfo.firstOrNull()
    return (first?.key as? String) to (first?.offset?.unaryMinus() ?: 0)
}

// The index alone can point at a different conversation after a safety update off screen.
private fun inboxPosition(rows: List<Conversation>) = listSaver<LazyListState, Any>(
    save = {
        val index = it.firstVisibleItemIndex
        val key = it.layoutInfo.visibleItemsInfo.firstOrNull()?.key as? String
        listOf(key ?: rows.getOrNull(index)?.id.orEmpty(), index, it.firstVisibleItemScrollOffset)
    },
    restore = { saved ->
        val index = rows.indexOfFirst { it.id == saved[0] }
        LazyListState(if (index >= 0) index else saved[1] as Int, saved[2] as Int)
    },
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ConversationList(component: InboxComponent, model: Model, compose: FocusRequester, modifier: Modifier = Modifier) {
    val rows = model.conversations
    val state = rememberSaveable(saver = inboxPosition(rows)) { LazyListState() }
    val press = remember { InboxPress() }
    var origin by rememberSaveable { mutableStateOf<String?>(null) }
    var anchor by rememberSaveable { mutableStateOf<String?>(null) }
    var offset by rememberSaveable { mutableIntStateOf(0) }
    var returning by remember { mutableStateOf(origin) }
    val focus = remember { FocusRequester() }
    var removal by remember { mutableStateOf<Pair<String, Int>?>(null) }
    var retryFirst by remember { mutableStateOf(false) }
    LaunchedEffect(model.removing, model.busyId, rows, model.failed, model.loading) {
        val removing = model.removing
        val previous = removal
        if (removing != null) {
            removal = removing.id to rows.indexOfFirst { it.id == removing.id }
        } else if (previous != null && model.busyId == null) {
            removal = null
            if (rows.none { it.id == previous.first }) {
                if (rows.isEmpty()) compose.requestFocus()
                else returning = rows[previous.second.coerceIn(rows.indices)].id
            }
        }
        if (retryFirst && !model.loading && !model.failed) {
            retryFirst = false
            returning = rows.firstOrNull()?.id
        }
    }
    val policy = if (returning != null) PreserveRowOffset else LocalBringIntoViewSpec.current
    CompositionLocalProvider(LocalBringIntoViewSpec provides policy) {
        LazyColumn(
            modifier.testTag("inbox-list").pointerInput(state) {
                awaitEachGesture {
                    // Desktop focuses a clipped button on press, before the click is delivered.
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    press.first = state.firstRow()
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Final)
                    } while (event.changes.any { it.pressed })
                    press.first = null
                }
            },
            state = state,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            items(rows, key = { it.id }) { row ->
                Column(Modifier.fillMaxWidth().testTag("inbox-row-${row.id}")) {
                    val target = focus.takeIf { returning == row.id }
                    ConversationRow(component, model, row, target) {
                        component.ifCurrent(model) {
                            val first = press.first ?: state.firstRow()
                            anchor = first.first
                            offset = first.second
                            origin = row.id
                            onConversationClick(row.id)
                        }
                    }
                    HorizontalDivider()
                }
            }
            item { InboxFooter(component, model) { retryFirst = rows.isEmpty() } }
        }
    }
    LaunchedEffect(returning) {
        val target = returning ?: return@LaunchedEffect
        withFrameNanos { }
        val index = rows.indexOfFirst { it.id == target }
        val saved = rows.indexOfFirst { it.id == anchor }
        if (saved >= 0) state.scrollToItem(saved, offset)
        if (index >= 0) {
            withFrameNanos { }
            if (state.layoutInfo.visibleItemsInfo.none { it.key == target }) state.scrollToItem(index)
            withFrameNanos { }
            if (state.layoutInfo.visibleItemsInfo.any { it.key == target }) {
                focus.requestFocus()
                withFrameNanos { }
                if (saved >= 0 && state.firstVisibleItemIndex == saved) state.scrollToItem(saved, offset)
            }
        } else compose.requestFocus()
        anchor = null
        origin = null
        returning = null
    }
}

@Composable
private fun InboxFooter(component: InboxComponent, model: Model, retry: () -> Unit) {
    val empty = model.conversations.isEmpty()
    val label = when {
        model.failed -> Res.string.common_retry
        model.hasMore -> Res.string.reactions_load_more
        else -> Res.string.scheduled_refresh
    }
    val action: InboxComponent.() -> Unit = when {
        model.failed -> {
            {
                retry()
                onRetryClick()
            }
        }
        model.hasMore -> InboxComponent::onLoadMore
        else -> InboxComponent::refresh
    }
    Column(Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (model.failed) {
            Text(stringResource(Res.string.inbox_failed), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        } else if (empty && !model.hasMore && !model.loading) {
            Text(stringResource(Res.string.inbox_empty))
        }
        // Keep the keyboard target mounted while a page is pending or fails.
        TextButton(
            modifier = Modifier.testTag("inbox-page"),
            enabled = model.busyId == null && model.removing == null,
            onClick = { if (!model.loading) component.ifCurrent(model, action) },
        ) {
            if (model.loading) CircularProgressIndicator() else Text(stringResource(label))
        }
    }
}
