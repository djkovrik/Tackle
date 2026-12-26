package com.sedsoftware.tackle.compose.ui.notifications

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.ButtonSize
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.ui.reactions.Identity
import com.sedsoftware.tackle.compose.ui.reactions.featureBack
import com.sedsoftware.tackle.notifications.FollowAction
import com.sedsoftware.tackle.notifications.FollowRequestsComponent
import com.sedsoftware.tackle.notifications.NotificationsTabComponent.Model
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.reactions_load_more
import tackle.shared.compose.generated.resources.requests_empty
import tackle.shared.compose.generated.resources.requests_error
import tackle.shared.compose.generated.resources.requests_from_notifications
import tackle.shared.compose.generated.resources.requests_incoming
import tackle.shared.compose.generated.resources.requests_notifications_empty
import tackle.shared.compose.generated.resources.requests_title

private const val HEADER_FRACTION = 0.45f
internal val Model.followEnabled get() = !loading && busyId == null && confirmation == null && uncertainId == null

private class FollowFocus {
    var source by mutableStateOf(false)
    var nextRow by mutableStateOf<Int?>(null)
}

@Composable
internal fun FollowRequestsContent(component: FollowRequestsComponent) = key(component) {
    val model = component.model.subscribeAsState().value
    val focus = remember { FollowFocus() }
    // A retained component may be visible again with the same revision but a different screen instance.
    var attached by remember { mutableStateOf(true) }
    DisposableEffect(Unit) { onDispose { attached = false } }
    val act: (FollowAction) -> Boolean = { action ->
        if (attached && component.model.value.revision == model.revision) {
            if (action is FollowAction.Source) {
                focus.nextRow = null
                focus.source = true
            }
            component.onFollow(model.revision, action)
            component.model.value.revision != model.revision
        } else false
    }
    val back: () -> Unit = { act(FollowAction.Back) }
    MulberryTheme {
        BoxWithConstraints(Modifier.fillMaxSize().featureBack(back).padding(horizontal = 12.dp)) {
            val header = Modifier.fillMaxWidth().heightIn(max = maxHeight * HEADER_FRACTION)
            Column(Modifier.fillMaxSize()) {
                Column(header.verticalScroll(rememberScrollState())) {
                    RequestsHeading(Res.string.requests_title, model.followEnabled, back) { act(FollowAction.Refresh) }
                    key(model.revision) { Sources(model, focus, act) }
                }
                key(model.notifications) { FollowList(model, focus, act) }
            }
        }
        model.confirmation?.let { prompt ->
            val account = model.items.firstOrNull { it.id == prompt.id }
            if (account != null) key(prompt) {
                RejectDialog(account, { act(FollowAction.Cancel(prompt)) }, { act(FollowAction.Confirm(prompt)) })
            }
        }
    }
}

@Composable
private fun Sources(model: Model, focus: FollowFocus, act: (FollowAction) -> Boolean) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).selectableGroup()) {
        listOf(false, true).forEach { notifications ->
            val selected = notifications == model.notifications
            val target = remember { FocusRequester() }
            val tag = if (notifications) "follow-notifications" else "follow-incoming"
            Box(
                Modifier.weight(1f).fillMaxHeight().testTag(tag).focusRequester(target).onPreviewKeyEvent {
                    if (!model.followEnabled || it.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    val next = when (it.key) {
                        Key.DirectionLeft, Key.DirectionRight -> !notifications
                        Key.MoveHome -> false
                        Key.MoveEnd -> true
                        else -> return@onPreviewKeyEvent false
                    }
                    act(FollowAction.Source(next))
                    true
                }.selectable(selected, enabled = model.followEnabled, role = Role.Tab) {
                    act(FollowAction.Source(notifications))
                }.heightIn(min = 48.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(if (notifications) Res.string.requests_from_notifications else Res.string.requests_incoming),
                    Modifier.padding(6.dp), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center,
                    color = if (selected) colors.primary else colors.onSurfaceVariant,
                )
                if (selected) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp).background(colors.primary))
            }
            if (selected && focus.source && model.followEnabled) LaunchedEffect(Unit) {
                target.requestFocus()
                focus.source = false
            }
        }
    }
    HorizontalDivider()
}

@Composable
private fun FollowList(model: Model, focus: FollowFocus, act: (FollowAction) -> Boolean) {
    val state = rememberLazyListState()
    var anchor by rememberSaveable { mutableStateOf<String?>(null) }
    var offset by rememberSaveable { mutableIntStateOf(0) }
    AlertReturnScope(afterFocus = {
        val index = model.items.indexOfFirst { it.id == anchor }
        if (index >= 0) state.scrollToItem(index, offset)
        anchor = null
    }) { navigation ->
        LazyColumn(
            state = state, modifier = Modifier.fillMaxSize().testTag("follow-requests"),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            itemsIndexed(model.items, key = { _, account -> account.id }) { index, account ->
                val id = account.id
                val actor = "follow-actor-$id"
                val target = remember { FocusRequester() }
                Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Identity(
                        account,
                        Modifier.fillMaxWidth().focusRequester(target).then(navigation.control(id, actor))
                            .clickable(role = Role.Button) {
                                anchor = model.items.getOrNull(state.firstVisibleItemIndex)?.id
                                offset = state.firstVisibleItemScrollOffset
                                navigation.origin = listOf(id, actor)
                                act(FollowAction.Profile(id))
                            },
                    )
                    RequestActions(account, model, target, act)
                }
                if (focus.nextRow == index && !model.loading) LaunchedEffect(Unit) {
                    target.requestFocus()
                    focus.nextRow = null
                }
                HorizontalDivider()
            }
            item { FollowFooter(model, focus, act) }
        }
    }
}

@Composable
private fun FollowFooter(model: Model, focus: FollowFocus, act: (FollowAction) -> Boolean) {
    val retry = remember { FocusRequester() }
    when {
        model.loading -> CircularProgressIndicator(Modifier.padding(16.dp))
        model.failed -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(Res.string.requests_error), color = MaterialTheme.colorScheme.error)
            MulberryButton(
                stringResource(Res.string.common_retry), {
                    focus.nextRow = model.items.size
                    act(FollowAction.Retry)
                },
                Modifier.testTag("follow-retry").focusRequester(retry), ButtonSize.Compact, ButtonPriority.Secondary,
                model.followEnabled,
            )
            if (model.followEnabled && focus.nextRow != null) LaunchedEffect(Unit) {
                retry.requestFocus()
                focus.nextRow = null
            }
        }
        model.hasMore -> MulberryButton(
            stringResource(Res.string.reactions_load_more), {
                focus.nextRow = model.items.size
                act(FollowAction.More)
            },
            Modifier.testTag("follow-more"), ButtonSize.Compact, ButtonPriority.Secondary, model.followEnabled,
        )
        model.items.isEmpty() -> Text(
            stringResource(if (model.notifications) Res.string.requests_notifications_empty else Res.string.requests_empty),
            Modifier.padding(16.dp), textAlign = TextAlign.Center,
        )
    }
}
