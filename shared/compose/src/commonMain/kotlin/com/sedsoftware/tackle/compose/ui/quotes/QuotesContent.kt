package com.sedsoftware.tackle.compose.ui.quotes

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.TackleScreenTemplate
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.MenuCommand
import com.sedsoftware.tackle.compose.designsystem.control.MenuPopup
import com.sedsoftware.tackle.compose.designsystem.control.MenuTrigger
import com.sedsoftware.tackle.compose.designsystem.control.MessageAction
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.state.MulberryEmpty
import com.sedsoftware.tackle.compose.designsystem.state.MulberryFailure
import com.sedsoftware.tackle.compose.designsystem.state.MulberryLoading
import com.sedsoftware.tackle.compose.designsystem.state.MulberryPageFailure
import com.sedsoftware.tackle.compose.designsystem.state.StatePlacement
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalPostMenuPresentation
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.quotes.QuotesComponent
import com.sedsoftware.tackle.quotes.QuotesComponent.Model
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.a2_editor_back
import tackle.shared.compose.generated.resources.common_cancel
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.edit_saving
import tackle.shared.compose.generated.resources.quote_policy
import tackle.shared.compose.generated.resources.quote_policy_custom
import tackle.shared.compose.generated.resources.quote_policy_default
import tackle.shared.compose.generated.resources.quote_policy_followers
import tackle.shared.compose.generated.resources.quote_policy_nobody
import tackle.shared.compose.generated.resources.quote_policy_public
import tackle.shared.compose.generated.resources.quotes_actions
import tackle.shared.compose.generated.resources.quotes_check
import tackle.shared.compose.generated.resources.quotes_empty
import tackle.shared.compose.generated.resources.quotes_empty_hint
import tackle.shared.compose.generated.resources.quotes_error
import tackle.shared.compose.generated.resources.quotes_error_hint
import tackle.shared.compose.generated.resources.quotes_filtered
import tackle.shared.compose.generated.resources.quotes_loading
import tackle.shared.compose.generated.resources.quotes_open
import tackle.shared.compose.generated.resources.quotes_retry
import tackle.shared.compose.generated.resources.quotes_revoke
import tackle.shared.compose.generated.resources.quotes_revoke_failed
import tackle.shared.compose.generated.resources.quotes_revoke_text
import tackle.shared.compose.generated.resources.quotes_revoke_title
import tackle.shared.compose.generated.resources.quotes_title
import tackle.shared.compose.generated.resources.quotes_uncertain
import tackle.shared.compose.generated.resources.reactions_load_more
import tackle.shared.compose.generated.resources.status_content_description_back
import tackle.shared.compose.generated.resources.thread_open

private const val STACKED_POLICY_SCALE = 1.2f

private class ReturnFocus(val id: String, val index: Int) {
    val requester = FocusRequester()
}

@Composable
internal fun QuotesContent(component: QuotesComponent) = MulberryTheme {
    val model by component.model.subscribeAsState()
    val backFocus = remember { FocusRequester() }
    var pending by remember(component) { mutableStateOf<ReturnFocus?>(null) }
    val track: (String) -> Unit = { id -> pending = ReturnFocus(id, model.statuses.indexOfFirst { it.id == id }) }
    val focus = pending?.takeUnless { model.saving || model.confirmation != null }
    val target = focus?.let { request ->
        model.statuses.firstOrNull { it.id == request.id } ?: model.statuses.getOrNull(request.index) ?: model.statuses.lastOrNull()
    }
    if (focus != null && target == null) {
        LaunchedEffect(focus) {
            backFocus.requestFocus()
            pending = null
        }
    }
    TackleScreenTemplate(
        navigationModifier = Modifier.focusRequester(backFocus),
        titleResource = Res.string.quotes_title,
        navigationIcon = Res.drawable.a2_editor_back,
        navigationDescription = stringResource(Res.string.status_content_description_back),
        onNavigationClick = component::onBack,
    ) {
        if (model.statuses.isEmpty() && !model.canChangePolicy && !model.hasMore) {
            QuotesState(model, component)
        } else {
            QuotesList(model, component, track, target?.id, focus) { pending = null }
        }
    }
    val prompt = model.confirmation
    if (prompt != null && !model.saving && prompt.id !in model.busyIds) {
        val row = model.statuses.firstOrNull { it.id == prompt.id && model.canRevoke(it) } ?: return@MulberryTheme
        key(prompt) {
            val cancel = { component.onDismissRevoke(prompt) }
            Dialog(onDismissRequest = cancel) {
                RevokePrompt(row.account.acct, cancel) {
                    track(row.id)
                    component.onConfirmRevoke(prompt)
                }
            }
        }
    }
}

@Composable
private fun QuotesState(model: Model, component: QuotesComponent) {
    when {
        model.loading -> MulberryLoading(stringResource(Res.string.quotes_loading), StatePlacement.Screen)
        model.failed -> MulberryFailure(
            stringResource(Res.string.quotes_error), stringResource(Res.string.quotes_error_hint),
            MessageAction(stringResource(Res.string.common_retry), component::onRetry), StatePlacement.Screen,
        )
        else -> MulberryEmpty(
            stringResource(Res.string.quotes_empty), stringResource(Res.string.quotes_empty_hint),
            StatePlacement.Screen, icon = AtlasIcon.STATUS_QUOTE,
        )
    }
}

@Composable
private fun QuotesList(
    model: Model,
    component: QuotesComponent,
    track: (String) -> Unit,
    target: String?,
    focus: ReturnFocus?,
    focused: () -> Unit,
) {
    val enabled = !model.saving && model.confirmation == null
    val state = rememberSaveable(saver = quotePosition(model)) { LazyListState() }
    LaunchedEffect(focus, target, focused) {
        if (focus != null && target != null) {
            if (state.layoutInfo.visibleItemsInfo.none { it.key == target }) {
                val index = model.statuses.indexOfFirst { it.id == target }
                state.scrollToItem(index + if (model.canChangePolicy) 1 else 0)
            }
            androidx.compose.runtime.withFrameNanos { }
            focus.requester.requestFocus()
            focused()
        }
    }
    LazyColumn(
        state = state,
        modifier = Modifier.fillMaxSize().testTag("quotes.list"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (model.canChangePolicy) {
            item {
                QuotePolicyPicker(model.policy, allowDefault = false, enabled = enabled) { policy ->
                    policy?.let(component::onPolicyChange)
                }
                if (model.saving && model.busyIds.isEmpty()) {
                    MulberryLoading(stringResource(Res.string.edit_saving), StatePlacement.Embedded)
                }
                HorizontalDivider()
            }
        }
        items(model.statuses, key = { it.id }) { status ->
            QuotingPost(status, model, component, track, focus?.takeIf { status.id == target })
            HorizontalDivider()
        }
        val pagination = model.loading || model.failed || model.hasMore
        if (pagination || model.statuses.isEmpty()) {
            item { QuotesFooter(model, component, enabled) }
        }
    }
}

@Composable
private fun QuotesFooter(model: Model, component: QuotesComponent, enabled: Boolean) {
    // Reserve the load button's space so a shorter spinner cannot shift the last rows.
    Box(Modifier.heightIn(min = 72.dp), contentAlignment = Alignment.Center) {
        when {
            model.loading -> MulberryLoading(stringResource(Res.string.quotes_loading), StatePlacement.Embedded)
            model.failed -> MulberryPageFailure(
                stringResource(Res.string.quotes_error), MessageAction(stringResource(Res.string.common_retry), component::onRetry),
            )
            model.hasMore -> MulberryButton(
                stringResource(Res.string.reactions_load_more), component::onLoadMore, Modifier.padding(12.dp),
                priority = ButtonPriority.Text, enabled = enabled,
            )
            model.statuses.isEmpty() -> Text(stringResource(Res.string.quotes_empty), Modifier.padding(20.dp))
        }
    }
}

// An earlier row can disappear while a thread is on top of the back stack.
private fun quotePosition(model: Model) = listSaver<LazyListState, Any>(
    save = { list ->
        val index = list.firstVisibleItemIndex
        val row = index - if (model.canChangePolicy) 1 else 0
        listOf(index, list.firstVisibleItemScrollOffset, model.statuses.getOrNull(row)?.id.orEmpty())
    },
    restore = { saved ->
        val row = model.statuses.indexOfFirst { it.id == saved[2] }
        val index = if (row < 0) saved[0] as Int else row + if (model.canChangePolicy) 1 else 0
        LazyListState(index, saved[1] as Int)
    },
)

@Composable
private fun QuotingPost(
    status: Status,
    model: Model,
    component: QuotesComponent,
    track: (String) -> Unit,
    focus: ReturnFocus?,
) {
    val id = status.id
    val busy = id in model.busyIds
    val allowed = model.canRevoke(status)
    val failure = model.revokeFailures[id]?.takeIf { allowed && !busy }
    val request = if (focus != null) Modifier.focusRequester(focus.requester) else Modifier
    val open = { component.onStatusClick(id) }
    Box(Modifier.fillMaxWidth()) {
        Column(
            Modifier.then(if (failure == null) request else Modifier).fillMaxWidth().testTag("quotes.row.$id").clickable(
                enabled = !model.saving && model.confirmation == null,
                role = Role.Button,
                onClickLabel = stringResource(Res.string.thread_open),
                onClick = open,
            ).padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            QuoteAuthor(status.account, model.isOwn)
            val summary = when {
                model.warnsAboutText(status) -> stringResource(Res.string.quotes_filtered)
                status.spoilerText.isNotBlank() -> status.spoilerText
                status.contentAsPlainText.isBlank() -> stringResource(Res.string.quotes_open)
                else -> null
            }
            Text(
                text = summary ?: status.contentAsPlainText,
                color = if (summary == null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 5,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        val available = !busy && !model.saving
        if (allowed && failure == null && available) {
            Box(Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 8.dp)) {
                QuoteActions(status, model.confirmation?.id, open) { component.onRevoke(id) }
            }
        }
    }
    if (busy) MulberryLoading(stringResource(Res.string.edit_saving), StatePlacement.Embedded)
    if (failure != null) {
        RevokeFailure(failure, !model.saving && model.confirmation == null, focus?.requester) {
            track(id)
            component.onRetryRevoke(failure)
        }
    }
}

@Composable
private fun QuoteAuthor(account: Account, owner: Boolean) {
    val name = account.displayName.ifBlank { account.username }
    Row(
        Modifier.fillMaxWidth().padding(end = if (owner) 40.dp else 0.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(36.dp).background(MaterialTheme.colorScheme.secondaryContainer, TackleShapes.avatar)
                .clearAndSetSemantics {},
            contentAlignment = Alignment.Center,
        ) {
            Text(name.take(1), style = MaterialTheme.typography.titleMedium, maxLines = 1)
        }
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                "@${account.acct}", color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun QuoteActions(status: Status, confirming: String?, open: () -> Unit, revoke: () -> Unit) {
    val trigger = remember { FocusRequester() }
    val label = stringResource(Res.string.quotes_actions, status.account.acct)
    val presentation = LocalPostMenuPresentation.current
    var expanded by remember { mutableStateOf(false) }
    var restore by remember { mutableStateOf(false) }
    val dismiss = {
        expanded = false
        restore = true
    }
    MenuTrigger(
        label, presentation, { expanded = true },
        Modifier.testTag("quotes.actions.${status.id}").focusRequester(trigger), expanded = expanded,
    )
    if (expanded) {
        MenuPopup(label, quoteCommands(open, revoke, dismiss), presentation, dismiss, choose = { command ->
            if (expanded) {
                dismiss()
                command.onClick()
            }
        })
    } else if (restore && confirming == null) {
        LaunchedEffect(Unit) {
            trigger.requestFocus()
            restore = false
        }
    }
}

@Composable
internal fun quoteCommands(open: () -> Unit, revoke: () -> Unit, cancel: () -> Unit) = listOf(
    listOf(
        MenuCommand(stringResource(Res.string.quotes_open), AtlasIcon.MATERIAL_OPEN_IN_NEW, onClick = open),
        MenuCommand(stringResource(Res.string.quotes_revoke), AtlasIcon.STATUS_QUOTE, destructive = true, onClick = revoke),
    ),
    listOf(MenuCommand(stringResource(Res.string.common_cancel), AtlasIcon.ATTACHMENT_CANCEL, onClick = cancel)),
)

@Composable
private fun RevokeFailure(failure: QuotesComponent.Failure, enabled: Boolean, requester: FocusRequester?, retry: () -> Unit) {
    val tag = if (failure.uncertain) "quotes.check" else "quotes.retry"
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(
            stringResource(if (failure.uncertain) Res.string.quotes_uncertain else Res.string.quotes_revoke_failed),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
        )
        MulberryButton(
            stringResource(if (failure.uncertain) Res.string.quotes_check else Res.string.quotes_retry), retry,
            (if (requester == null) Modifier else Modifier.focusRequester(requester)).testTag("$tag.${failure.id}").align(Alignment.End),
            priority = ButtonPriority.Secondary, enabled = enabled,
        )
    }
}

@Composable
internal fun RevokePrompt(acct: String, cancel: () -> Unit, confirm: () -> Unit) {
    val initial = remember { FocusRequester() }
    val title = stringResource(Res.string.quotes_revoke_title)
    Surface(
        shape = TackleShapes.media,
        modifier = Modifier.semantics { paneTitle = title }.onPreviewKeyEvent {
            if (it.type == KeyEventType.KeyDown && (it.key == Key.Escape || it.key == Key.Back)) {
                cancel()
                true
            } else false
        },
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            Text(stringResource(Res.string.quotes_revoke_text, acct), style = MaterialTheme.typography.bodyLarge)
            MulberryButton(
                stringResource(Res.string.common_cancel), cancel,
                Modifier.fillMaxWidth().testTag("quotes.cancel").focusRequester(initial), priority = ButtonPriority.Secondary,
            )
            MulberryButton(
                stringResource(Res.string.quotes_revoke), confirm,
                Modifier.fillMaxWidth().testTag("quotes.confirm"), priority = ButtonPriority.DestructiveText,
            )
        }
    }
    LaunchedEffect(Unit) { initial.requestFocus() }
}

@Composable
internal fun QuotePolicyPicker(current: String?, allowDefault: Boolean, enabled: Boolean, onSelect: (String?) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        val button = (if (allowDefault) Modifier else Modifier.testTag("quotes.policy"))
            .fillMaxWidth().heightIn(min = 48.dp)
            .clickable(enabled = enabled, role = Role.Button) { expanded = true }
            .padding(horizontal = 16.dp, vertical = 8.dp)
        if (!allowDefault && LocalDensity.current.fontScale > STACKED_POLICY_SCALE) {
            Column(button, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(Res.string.quote_policy), style = MaterialTheme.typography.bodyMedium)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(policyLabel(current, false)),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    AtlasGlyph(AtlasIcon.MATERIAL_EXPAND_MORE, Modifier.size(20.dp), MaterialTheme.colorScheme.primary)
                }
            }
        } else Row(
            modifier = button,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                stringResource(Res.string.quote_policy),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            Text(
                stringResource(policyLabel(current, allowDefault)),
                style = MaterialTheme.typography.labelLarge,
                modifier = if (allowDefault) Modifier else Modifier.weight(1f),
                textAlign = if (allowDefault) TextAlign.Unspecified else TextAlign.End,
                color = MaterialTheme.colorScheme.primary,
            )
            if (!allowDefault) AtlasGlyph(AtlasIcon.MATERIAL_EXPAND_MORE, Modifier.size(20.dp), MaterialTheme.colorScheme.primary)
        }
        DropdownMenu(expanded = expanded && enabled, onDismissRequest = { expanded = false }) {
            listOf(null, "public", "followers", "nobody").forEach { policy ->
                if (policy != null || allowDefault) {
                    DropdownMenuItem(
                        text = { Text(stringResource(policyLabel(policy, allowDefault))) },
                        leadingIcon = { RadioButton(selected = current == policy, onClick = null) },
                        onClick = {
                            expanded = false
                            onSelect(policy)
                        },
                    )
                }
            }
        }
    }
}

internal fun policyLabel(policy: String?, allowDefault: Boolean) = when (policy) {
    "public" -> Res.string.quote_policy_public
    "followers" -> Res.string.quote_policy_followers
    "nobody" -> Res.string.quote_policy_nobody
    else -> if (allowDefault) Res.string.quote_policy_default else Res.string.quote_policy_custom
}
