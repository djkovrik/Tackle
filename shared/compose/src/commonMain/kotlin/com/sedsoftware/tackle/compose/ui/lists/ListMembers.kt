package com.sedsoftware.tackle.compose.ui.lists

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.MessageAction
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.layout.TackleScreenLayout
import com.sedsoftware.tackle.compose.designsystem.state.MulberryFailure
import com.sedsoftware.tackle.compose.designsystem.state.MulberryLoading
import com.sedsoftware.tackle.compose.designsystem.state.MulberryPageFailure
import com.sedsoftware.tackle.compose.designsystem.state.StatePlacement
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.ui.reactions.AccountIdentity
import com.sedsoftware.tackle.compose.ui.reactions.PreserveRowOffset
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.MastodonList
import com.sedsoftware.tackle.root.ListsComponent
import com.sedsoftware.tackle.root.ListsComponent.Model
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.lists_members
import tackle.shared.compose.generated.resources.lists_members_empty
import tackle.shared.compose.generated.resources.lists_members_failed
import tackle.shared.compose.generated.resources.members_hint
import tackle.shared.compose.generated.resources.members_loading
import tackle.shared.compose.generated.resources.members_more
import tackle.shared.compose.generated.resources.members_page_failed
import tackle.shared.compose.generated.resources.members_remove_named
import tackle.shared.compose.generated.resources.status_content_description_back

@Composable
internal fun Members(component: ListsComponent, model: Model, list: MastodonList, back: FocusRequester) = MulberryTheme {
    TackleScreenLayout(
        modifier = Modifier.onPreviewKeyEvent {
            if (it.key == Key.Escape && model.removal == null) {
                if (it.type == KeyEventType.KeyUp) component.onBack()
                true
            } else false
        },
        topBar = { MembersHeader(list, back, component::onBack) },
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            MemberRows(component, model, list, back)
        }
    }
    val removal = model.removal
    if (removal != null && removal.listId == list.id) {
        val target = model.members.firstOrNull { it.id == removal.accountId }
        if (target != null) key(removal) {
            MemberRemovalDialog(component, model, removal, list.title, target.address(model.localDomain))
        }
    }
}

private fun Account.address(domain: String): String {
    val handle = acct.removePrefix("@").ifBlank { username }
    return if ('@' in handle || domain.isBlank()) "@$handle" else "@$handle@$domain"
}

@Composable
private fun MembersHeader(list: MastodonList, back: FocusRequester, close: () -> Unit) {
    val label = stringResource(Res.string.status_content_description_back)
    Column(Modifier.fillMaxWidth().statusBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                close, Modifier.focusRequester(back).testTag("lists-back").size(48.dp).semantics { contentDescription = label },
            ) {
                AtlasGlyph(AtlasIcon.EDITOR_BACK)
            }
            Column(Modifier.padding(start = 6.dp).heightIn(max = 160.dp).verticalScroll(rememberScrollState())) {
                Text(
                    stringResource(Res.string.lists_members), Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    list.title, Modifier.testTag("members-list-title"), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

// One hint precedes the keyed rows. Cancellation returns to the same index, removal to its successor or the last survivor.
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MemberRows(component: ListsComponent, model: Model, list: MastodonList, back: FocusRequester) {
    val state = rememberLazyListState()
    var origin by rememberSaveable { mutableIntStateOf(-1) }
    var first by rememberSaveable { mutableIntStateOf(0) }
    var clip by rememberSaveable { mutableIntStateOf(0) }
    var positioned by remember { mutableStateOf(false) }
    val restoring = model.removal == null && origin >= 0
    val target = model.members.getOrNull(origin.coerceAtMost(model.members.lastIndex))
    LaunchedEffect(model.removal) {
        val removal = model.removal
        if (removal != null) {
            origin = model.members.indexOfFirst { it.id == removal.accountId }
            first = state.firstVisibleItemIndex
            clip = state.firstVisibleItemScrollOffset
            positioned = false
        } else if (restoring) {
            withFrameNanos { }
            if (target != null) {
                state.restoreMember(first, clip, target.id, origin.coerceAtMost(model.members.lastIndex) + 1)
                positioned = true
            } else if (model.hasMore) {
                state.scrollToItem(1)
                positioned = true
            } else {
                back.requestFocus()
                origin = -1
            }
        } else {
            withFrameNanos { }
            back.requestFocus()
        }
    }
    val reveal = if (origin >= 0) PreserveRowOffset else LocalBringIntoViewSpec.current
    CompositionLocalProvider(LocalBringIntoViewSpec provides reveal) {
        LazyColumn(
            Modifier.widthIn(max = 640.dp).fillMaxSize().testTag("members-rows"), state,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                Text(
                    stringResource(Res.string.members_hint), Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(model.members, key = { it.id }) { account ->
                val focus = memberFocus(restoring && positioned && account.id == target?.id) { origin = -1 }
                MemberRow(model, account, focus) {
                    if (component.model.value === model) component.onRequestRemoval(list.id, account.id)
                }
            }
            item {
                val focus = memberFocus(restoring && positioned && target == null) { origin = -1 }
                MemberFooter(component, model, focus)
            }
        }
    }
}

private suspend fun LazyListState.restoreMember(first: Int, clip: Int, id: String, index: Int) {
    // A shorter successor can only be clipped up to its last visible pixel.
    scrollToItem(minOf(first, index))
    val size = layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: 1
    scrollToItem(minOf(first, index), clip.coerceAtMost((size - 1).coerceAtLeast(0)))
    if (layoutInfo.visibleItemsInfo.none { it.key == id }) scrollToItem(index)
}

@Composable
private fun memberFocus(restore: Boolean, complete: () -> Unit): FocusRequester {
    val onComplete by androidx.compose.runtime.rememberUpdatedState(complete)
    val focus = remember { FocusRequester() }
    if (restore) LaunchedEffect(Unit) {
        focus.requestFocus()
        withFrameNanos { }
        onComplete()
    }
    return focus
}

@Composable
private fun MemberRow(model: Model, account: Account, focus: FocusRequester, request: () -> Unit) {
    val label = stringResource(Res.string.members_remove_named, account.address(model.localDomain))
    val enabled = !model.busy && !model.failed && !model.loading && model.removal == null
    Box(Modifier.testTag("member-row-${account.id}")) {
        AccountIdentity(account) {
            IconButton(
                request,
                Modifier.focusRequester(focus).testTag("member-remove-${account.id}").size(48.dp)
                    .semantics { contentDescription = label },
                enabled = enabled,
            ) {
                val colors = MaterialTheme.colorScheme
                AtlasGlyph(AtlasIcon.LIST_REMOVE, tint = if (enabled) colors.primary else colors.outline)
            }
        }
        HorizontalDivider(Modifier.align(Alignment.BottomStart).padding(start = 64.dp), thickness = 1.dp)
    }
}

@Composable
private fun MemberFooter(component: ListsComponent, model: Model, focus: FocusRequester) {
    when {
        model.loading -> MulberryLoading(stringResource(Res.string.members_loading), StatePlacement.Embedded)
        model.failed -> key(model.failureId) {
            val retry = MessageAction(stringResource(Res.string.common_retry)) { component.onRetryRead(model.failureId) }
            if (model.members.isEmpty()) {
                MulberryFailure(
                    stringResource(Res.string.lists_members), stringResource(Res.string.lists_members_failed),
                    retry, StatePlacement.Embedded,
                )
            } else MulberryPageFailure(stringResource(Res.string.members_page_failed), retry)
        }
        model.hasMore -> MulberryButton(
            stringResource(Res.string.members_more), { if (component.model.value === model) component.onLoadMore() },
            Modifier.focusRequester(focus).testTag("members-more"),
            priority = ButtonPriority.Text, enabled = !model.busy && model.removal == null,
        )
        model.members.isEmpty() -> Text(stringResource(Res.string.lists_members_empty), Modifier.testTag("members-empty").padding(16.dp))
    }
}
