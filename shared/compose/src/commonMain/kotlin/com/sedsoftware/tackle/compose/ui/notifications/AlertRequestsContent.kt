package com.sedsoftware.tackle.compose.ui.notifications

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import com.sedsoftware.tackle.compose.designsystem.MotionEasing
import com.sedsoftware.tackle.compose.designsystem.reduceMotion

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.ButtonSize
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.control.TackleAppBarButton
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.ui.reactions.Identity
import com.sedsoftware.tackle.domain.model.AlertRequest
import com.sedsoftware.tackle.notifications.AlertRequestsComponent
import com.sedsoftware.tackle.notifications.AlertRequestsComponent.Model
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.alerts_accepted
import tackle.shared.compose.generated.resources.alerts_check_queue
import tackle.shared.compose.generated.resources.alerts_collapse
import tackle.shared.compose.generated.resources.alerts_merging
import tackle.shared.compose.generated.resources.alerts_no_preview
import tackle.shared.compose.generated.resources.alerts_pending
import tackle.shared.compose.generated.resources.alerts_processed
import tackle.shared.compose.generated.resources.alerts_rejected
import tackle.shared.compose.generated.resources.alerts_request_count
import tackle.shared.compose.generated.resources.alerts_requests_empty
import tackle.shared.compose.generated.resources.alerts_requests_error
import tackle.shared.compose.generated.resources.alerts_requests_title
import tackle.shared.compose.generated.resources.alerts_select
import tackle.shared.compose.generated.resources.alerts_select_mode
import tackle.shared.compose.generated.resources.alerts_selected
import tackle.shared.compose.generated.resources.alerts_uncertain
import tackle.shared.compose.generated.resources.alerts_unsupported
import tackle.shared.compose.generated.resources.common_cancel
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.reactions_load_more
import tackle.shared.compose.generated.resources.scheduled_refresh

private class QueueFocus {
    var row by mutableStateOf<Int?>(null)
    var select by mutableStateOf(false)
}

private const val MAX_PANEL_FRACTION = 0.42f
private const val PANEL_MS = 170

@Composable
private fun Modifier.selectionEntry(selecting: Boolean): Modifier {
    if (reduceMotion()) return this
    val progress = animateFloatAsState(
        targetValue = if (selecting) 1f else 0f,
        animationSpec = if (selecting) tween(PANEL_MS, easing = MotionEasing) else snap(),
    )
    return graphicsLayer {
        alpha = progress.value
        translationY = 8.dp.toPx() * (1f - progress.value)
    }
}

@Composable
internal fun AlertRequestsContent(component: AlertRequestsComponent, back: () -> Unit) = key(component) {
    val model by component.model.subscribeAsState()
    val state = rememberLazyListState()
    val focus = remember { QueueFocus() }
    var anchor by rememberSaveable { mutableStateOf<String?>(null) }
    var offset by rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
    MulberryTheme {
        AlertReturnScope(afterFocus = {
            // Restore the clipped row after focus has brought the identity into view.
            val index = component.model.value.items.indexOfFirst { it.id == anchor }
            if (index >= 0) state.scrollToItem(index, offset)
            anchor = null
        }) { navigation ->
            BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
                val panel = Modifier.fillMaxWidth().heightIn(max = maxHeight * MAX_PANEL_FRACTION)
                Column(Modifier.fillMaxSize()) {
                    Column(panel.verticalScroll(rememberScrollState())) {
                        QueueHeader(model, component, back, focus) {
                            focus.row = state.firstVisibleItemIndex.coerceAtMost(model.items.lastIndex)
                            component.onSelectMode(true)
                        }
                    }
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth().testTag("alerts-requests"),
                        state = state,
                        horizontalAlignment = Alignment.CenterHorizontally,
                        contentPadding = PaddingValues(vertical = 8.dp),
                    ) {
                        itemsIndexed(model.items, key = { _, item -> item.id }) { index, item ->
                            val target = remember { FocusRequester() }
                            key(model.revision) {
                                RequestRow(item, model, component, navigation, target) {
                                    anchor = model.items.getOrNull(state.firstVisibleItemIndex)?.id
                                    offset = state.firstVisibleItemScrollOffset
                                }
                            }
                            if (model.canDecide && !model.failed && focus.row == index) {
                                LaunchedEffect(Unit) {
                                    target.requestFocus()
                                    focus.row = null
                                }
                            }
                            HorizontalDivider()
                        }
                        item { RequestFooter(model, component, focus) }
                    }
                    val selection = panel.selectionEntry(model.selecting)
                    if (model.selecting) SelectionPanel(model, component, focus, selection)
                }
            }
        }
        model.confirmation?.let { prompt -> key(prompt) { RequestOverlay(component, model, prompt) } }
    }
}

@Composable
private fun ColumnScope.QueueHeader(
    model: Model,
    component: AlertRequestsComponent,
    back: () -> Unit,
    focus: QueueFocus,
    select: () -> Unit,
) {
    val refresh = remember { FocusRequester() }
    var restore by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        AlertsBack(back)
        Text(
            stringResource(Res.string.alerts_requests_title), Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
        )
        TackleAppBarButton(
            AtlasIcon.SCHEDULED_REFRESH, Res.string.scheduled_refresh,
            Modifier.testTag("alerts-refresh").focusRequester(refresh), !model.loading,
        ) {
            restore = true
            component.onRefresh()
        }
    }
    if (restore && !model.loading) {
        LaunchedEffect(Unit) {
            refresh.requestFocus()
            restore = false
        }
    }
    if (model.items.isNotEmpty() && !model.selecting) {
        val trigger = remember { FocusRequester() }
        MulberryButton(
            stringResource(Res.string.alerts_select_mode), select,
            Modifier.testTag("alerts-select-mode").focusRequester(trigger), ButtonSize.Compact, ButtonPriority.Text, model.canDecide,
        )
        if (focus.select && model.canDecide) {
            LaunchedEffect(Unit) {
                trigger.requestFocus()
                focus.select = false
            }
        }
    }
    if (model.reconcile || (model.failed && !model.pageFailed)) {
        ReadFailure(model) {
            restore = true
            component.onRetry()
        }
    }
    RequestOutcome(model)
}

@Composable
private fun SelectionPanel(model: Model, component: AlertRequestsComponent, focus: QueueFocus, modifier: Modifier = Modifier) {
    HorizontalDivider()
    Column(modifier.verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(Res.string.alerts_selected, model.selected.size),
                Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyMedium,
            )
            MulberryButton(
                stringResource(Res.string.common_cancel), {
                    focus.select = true
                    component.onSelectMode(false)
                },
                Modifier.testTag("alerts-select-cancel"), ButtonSize.Compact, ButtonPriority.Text, model.canDecide,
            )
        }
        key(model.revision) { Decisions(null, model, component) }
    }
}

@Composable
private fun RequestOutcome(model: Model) {
    Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
        val result = when (model.accepted) {
            true -> Res.string.alerts_accepted
            false -> Res.string.alerts_rejected
            null -> null
        }
        val waitingForMerge = model.merging || model.mergePending
        if (result != null && (model.accepted == false || !waitingForMerge)) {
            Text(stringResource(result), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
        }
        if (model.decisionCount > 0) {
            Text(stringResource(Res.string.alerts_processed, model.decisionCount), style = MaterialTheme.typography.bodySmall)
        }
        if (waitingForMerge) {
            Text(
                stringResource(if (model.merging) Res.string.alerts_merging else Res.string.alerts_pending),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun RequestRow(
    item: AlertRequest,
    model: Model,
    component: AlertRequestsComponent,
    navigation: AlertReturn,
    target: FocusRequester,
    savePosition: () -> Unit,
) {
    val detail = model.detail?.takeIf { it.id == item.id }
    val account = item.account
    val actor = "alerts-actor-${account.id}"
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Identity(
                account,
                Modifier.weight(1f).then(navigation.control(item.id, actor)).clickable(role = Role.Button) {
                    savePosition()
                    navigation.origin = listOf(item.id, actor)
                    component.onAccountClick(account.id)
                },
                expanded = detail != null,
            )
            if (model.selecting) {
                val select = stringResource(Res.string.alerts_select, account.acct)
                val checked = item.id in model.selected
                Checkbox(
                    checked = checked,
                    onCheckedChange = {
                        val current = component.model.value
                        if (current.revision == model.revision && current.selecting && checked == (item.id in current.selected)) {
                            component.onToggle(item.id)
                        }
                    },
                    enabled = model.canDecide,
                    modifier = Modifier.testTag("alerts-select-${item.id}").focusRequester(target).semantics {
                        contentDescription = select
                        selected = checked
                    },
                )
            }
        }
        MulberryButton(
            if (detail == null) stringResource(Res.string.alerts_request_count, item.count) else stringResource(Res.string.alerts_collapse),
            { if (detail == null) component.onDetailsClick(item.id) else component.onDetailsDismiss() },
            Modifier.testTag("alerts-view-${item.id}").then(if (model.selecting) Modifier else Modifier.focusRequester(target)),
            ButtonSize.Compact, ButtonPriority.Text, model.canDecide,
        )
        if (detail != null) {
            val preview = detail.lastStatus?.takeIf {
                it.reblog == null && it.filtered.isEmpty() && !it.sensitive && it.spoilerText.isBlank()
            }?.contentAsPlainText?.takeIf { it.isNotBlank() }
            Text(preview ?: stringResource(Res.string.alerts_no_preview), style = MaterialTheme.typography.bodyMedium)
        }
        if (!model.selecting) Decisions(item.id, model, component)
    }
}

@Composable
private fun ReadFailure(model: Model, focus: FocusRequester = remember { FocusRequester() }, retry: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(if (model.reconcile) Res.string.alerts_uncertain else Res.string.alerts_requests_error),
            Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
        )
        MulberryButton(
            stringResource(if (model.reconcile) Res.string.alerts_check_queue else Res.string.common_retry), retry,
            Modifier.focusRequester(focus).weight(1f, fill = false).testTag("alerts-retry"), ButtonSize.Compact, ButtonPriority.Secondary,
            enabled = !model.loading,
        )
    }
}

@Composable
private fun RequestFooter(model: Model, component: AlertRequestsComponent, queue: QueueFocus) {
    val focus = remember { FocusRequester() }
    when {
        model.loading -> CircularProgressIndicator(Modifier.padding(16.dp))
        model.unsupported -> Text(stringResource(Res.string.alerts_unsupported))
        model.pageFailed -> {
            ReadFailure(model, focus) {
                queue.row = model.items.size
                component.onRetry()
            }
            LaunchedEffect(Unit) { focus.requestFocus() }
        }
        model.failed || model.reconcile -> Unit
        model.hasMore -> MulberryButton(
            stringResource(Res.string.reactions_load_more), {
                queue.row = model.items.size
                component.onLoadMore()
            },
            Modifier.testTag("alerts-more").focusRequester(focus), ButtonSize.Compact, ButtonPriority.Secondary,
        )
        model.items.isEmpty() -> Text(stringResource(Res.string.alerts_requests_empty))
    }
}

@Composable
internal fun RequestsHeading(title: StringResource, enabled: Boolean, back: () -> Unit, refresh: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        AlertsBack(back)
        Text(stringResource(title), Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        TackleAppBarButton(
            AtlasIcon.SCHEDULED_REFRESH, Res.string.scheduled_refresh, Modifier.testTag("alerts-refresh"), enabled, refresh,
        )
    }
}
