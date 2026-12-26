package com.sedsoftware.tackle.compose.ui.notifications

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.ButtonSize
import com.sedsoftware.tackle.compose.designsystem.control.MenuCommand
import com.sedsoftware.tackle.compose.designsystem.control.MenuPopup
import com.sedsoftware.tackle.compose.designsystem.control.MenuTrigger
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalPostMenuPresentation
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.ui.reactions.featureBack
import com.sedsoftware.tackle.notifications.AlertsComponent.Model
import com.sedsoftware.tackle.notifications.NotificationsTabComponent
import com.sedsoftware.tackle.notifications.NotificationsTabComponent.Section
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.alerts_clear
import tackle.shared.compose.generated.resources.alerts_clear_prompt
import tackle.shared.compose.generated.resources.alerts_clear_title
import tackle.shared.compose.generated.resources.alerts_mark
import tackle.shared.compose.generated.resources.alerts_menu
import tackle.shared.compose.generated.resources.alerts_policy
import tackle.shared.compose.generated.resources.alerts_queues
import tackle.shared.compose.generated.resources.alerts_requests_title
import tackle.shared.compose.generated.resources.alerts_type
import tackle.shared.compose.generated.resources.alerts_unread
import tackle.shared.compose.generated.resources.common_cancel
import tackle.shared.compose.generated.resources.main_tab_notifications
import tackle.shared.compose.generated.resources.push_title
import tackle.shared.compose.generated.resources.requests_title
import tackle.shared.compose.generated.resources.scheduled_refresh
import tackle.shared.compose.generated.resources.search_back

@Composable
internal fun AlertsBack(back: () -> Unit, focus: FocusRequester = remember { FocusRequester() }) {
    val label = stringResource(Res.string.search_back)
    IconButton(back, Modifier.testTag("alerts-feed-tab").focusRequester(focus).semantics { contentDescription = label }) {
        AtlasGlyph(AtlasIcon.EDITOR_BACK, Modifier.size(24.dp))
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AlertsToolbar(component: NotificationsTabComponent, model: Model, hasRows: Boolean, previous: Section) {
    val queues = remember { FocusRequester() }
    val more = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        when (previous) {
            Section.POLICY -> more.requestFocus()
            Section.FOLLOW, Section.REQUESTS -> queues.requestFocus()
            Section.ALERTS -> Unit
        }
    }
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(Res.string.main_tab_notifications), Modifier.weight(1f, fill = false).semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                )
                model.unread?.takeIf { it > 0 }?.let { count ->
                    val label = stringResource(Res.string.alerts_unread, count)
                    Text(
                        count.toString(), Modifier.padding(start = 8.dp).testTag("alerts-unread").semantics { contentDescription = label }
                            .background(MaterialTheme.colorScheme.primary, TackleShapes.control)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
            AlertActions(component, model, hasRows, more)
        }
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val types = alertTypeLabels.map { (type, res) ->
                MenuCommand(stringResource(res), AtlasIcon.TAB_NOTIFICATIONS, checked = type == model.type) {
                    component.alerts.onTypeClick(type)
                }
            }
            AlertMenu(stringResource(Res.string.alerts_type), listOf(types)) { open, _, focus ->
                Selector(stringResource(alertTypeLabels.getValue(model.type)), "alerts-types", focus, open)
            }
            val label = stringResource(Res.string.alerts_queues)
            AlertMenu(label, listOf(queueCommands(component)), queues) { open, _, focus ->
                Selector(label, "alerts-queues", focus, open)
            }
        }
        HorizontalDivider()
    }
}

@Composable
private fun Selector(text: String, tag: String, focus: FocusRequester, open: () -> Unit) {
    MulberryButton(
        text, open, Modifier.testTag(tag).focusRequester(focus), ButtonSize.Compact, ButtonPriority.Secondary,
        trailingIcon = AtlasIcon.MATERIAL_EXPAND_MORE,
    )
}

@Composable
internal fun queueCommands(component: NotificationsTabComponent) = listOf(
    MenuCommand(stringResource(Res.string.alerts_requests_title), AtlasIcon.TAB_NOTIFICATIONS) {
        component.onSectionClick(Section.REQUESTS)
    },
    MenuCommand(stringResource(Res.string.requests_title), AtlasIcon.TAB_PROFILE) { component.onSectionClick(Section.FOLLOW) },
)

@Composable
internal fun alertCommands(
    component: NotificationsTabComponent,
    model: Model,
    hasRows: Boolean,
    openPush: (() -> Unit)?,
    clear: () -> Unit,
): List<List<MenuCommand>> {
    val commands = buildList {
        add(MenuCommand(stringResource(Res.string.alerts_policy), AtlasIcon.HOME_LISTS) { component.onSectionClick(Section.POLICY) })
        if (openPush != null) {
            add(MenuCommand(stringResource(Res.string.push_title), AtlasIcon.TAB_NOTIFICATIONS, onClick = openPush))
        }
        if (!model.loading) {
            add(MenuCommand(stringResource(Res.string.scheduled_refresh), AtlasIcon.SCHEDULED_REFRESH, onClick = component.alerts::refresh))
        }
        val allTypes = hasRows && model.type == null
        if (allTypes && model.unread != 0 && model.canMarkRead) {
            add(MenuCommand(stringResource(Res.string.alerts_mark), AtlasIcon.ATTACHMENT_DONE, onClick = component.alerts::onMarkRead))
        }
    }
    val danger = if (hasRows && !model.loading && !model.failed) {
        listOf(MenuCommand(stringResource(Res.string.alerts_clear), AtlasIcon.EDITOR_DELETE, destructive = true, onClick = clear))
    } else emptyList()
    return listOf(commands, danger)
}

@Composable
private fun AlertActions(component: NotificationsTabComponent, model: Model, hasRows: Boolean, focus: FocusRequester) {
    val push = LocalPushController.current
    var settings by remember(push) { mutableStateOf<Any?>(null) }
    var restore by remember { mutableStateOf(false) }
    DisposableEffect(push) { onDispose { settings = null } }
    var prompt by remember(model.type, hasRows) { mutableStateOf<Any?>(null) }
    DisposableEffect(model.type, hasRows) { onDispose { prompt = null } }
    val label = stringResource(Res.string.alerts_menu)
    val openPush: (() -> Unit)? = push?.let { controller ->
        val expected = controller.state.collectAsState().value
        val open: () -> Unit = {
            if (settings == null) controller.dispatch(expected) {
                controller.refresh()
                settings = Any()
            }
        }
        open
    }
    val groups = alertCommands(component, model, hasRows, openPush) { prompt = Any() }
    AlertMenu(label, groups, focus) { open, expanded, trigger ->
        MenuTrigger(
            label, LocalPostMenuPresentation.current, open,
            Modifier.focusRequester(trigger).testTag("alerts-menu"), expanded, toolbar = true,
        )
    }
    val visit = settings
    if (visit != null && push != null) {
        PushSettings(push, window = true) {
            if (settings === visit) {
                settings = null
                restore = true
            }
        }
    } else if (restore) {
        LaunchedEffect(Unit) {
            focus.requestFocus()
            restore = false
        }
    }
    val ticket = prompt
    if (ticket != null) {
        val close = { if (ticket === prompt) prompt = null }
        Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            ClearNotificationsPrompt(close) {
                if (ticket === prompt) {
                    close()
                    component.alerts.onClear()
                }
            }
        }
    }
}

@Composable
internal fun AlertMenu(
    label: String,
    groups: List<List<MenuCommand>>,
    focus: FocusRequester = remember { FocusRequester() },
    trigger: @Composable (() -> Unit, Boolean, FocusRequester) -> Unit,
) {
    var menu by remember { mutableStateOf<Any?>(null) }
    var restore by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { menu = null } }
    Box {
        val ticket = menu
        trigger({ menu = Any() }, ticket != null, focus)
        if (ticket != null) {
            val dismiss = {
                if (menu === ticket) {
                    menu = null
                    restore = true
                }
            }
            MenuPopup(label, groups, LocalPostMenuPresentation.current, dismiss, { command ->
                if (menu === ticket) {
                    dismiss()
                    command.onClick()
                }
            }, divideGroups = true)
        } else if (restore) {
            LaunchedEffect(Unit) {
                focus.requestFocus()
                restore = false
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ClearNotificationsPrompt(cancel: () -> Unit, confirm: () -> Unit) {
    NotificationPrompt(
        stringResource(Res.string.alerts_clear_title), stringResource(Res.string.alerts_clear),
        stringResource(Res.string.alerts_clear_prompt), cancel, confirm,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NotificationPrompt(title: String, action: String, body: String?, cancel: () -> Unit, confirm: () -> Unit) {
    val focus = remember { FocusRequester() }
    Surface(Modifier.widthIn(max = 432.dp).padding(16.dp).featureBack(cancel), shape = TackleShapes.media) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                title, Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
            if (body != null) Text(body, style = MaterialTheme.typography.bodyMedium)
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                MulberryButton(
                    stringResource(Res.string.common_cancel), cancel, Modifier.focusRequester(focus).testTag("alerts-cancel"),
                    priority = ButtonPriority.Text,
                )
                MulberryButton(
                    action, confirm, Modifier.testTag("alerts-confirm"),
                    priority = ButtonPriority.DestructiveText,
                )
            }
        }
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}
