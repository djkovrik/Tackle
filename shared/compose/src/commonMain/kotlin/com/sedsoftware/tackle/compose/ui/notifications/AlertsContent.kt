@file:OptIn(ExperimentalDecomposeApi::class, ExperimentalLayoutApi::class)

package com.sedsoftware.tackle.compose.ui.notifications

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.arkivanov.decompose.extensions.compose.lazyitems.ChildItemsLifecycleController
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.ui.reactions.Identity
import com.sedsoftware.tackle.compose.ui.reactions.Retry
import com.sedsoftware.tackle.compose.ui.status.StatusContent
import com.sedsoftware.tackle.compose.widget.TackleAppBarButton
import com.sedsoftware.tackle.domain.model.Alert
import com.sedsoftware.tackle.notifications.AlertsComponent
import com.sedsoftware.tackle.notifications.AlertsComponent.Model
import com.sedsoftware.tackle.utils.DateTimeUtils
import com.sedsoftware.tackle.utils.extension.toLocalDateTimeCustom
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.dropWhile
import kotlinx.datetime.TimeZone
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.alerts_added
import tackle.shared.compose.generated.resources.alerts_all
import tackle.shared.compose.generated.resources.alerts_clear
import tackle.shared.compose.generated.resources.alerts_clear_prompt
import tackle.shared.compose.generated.resources.alerts_collapse
import tackle.shared.compose.generated.resources.alerts_collection
import tackle.shared.compose.generated.resources.alerts_details
import tackle.shared.compose.generated.resources.alerts_dismiss
import tackle.shared.compose.generated.resources.alerts_dismiss_group
import tackle.shared.compose.generated.resources.alerts_dismiss_prompt
import tackle.shared.compose.generated.resources.alerts_empty
import tackle.shared.compose.generated.resources.alerts_error
import tackle.shared.compose.generated.resources.alerts_favourite
import tackle.shared.compose.generated.resources.alerts_follow_type
import tackle.shared.compose.generated.resources.alerts_mark
import tackle.shared.compose.generated.resources.alerts_mention
import tackle.shared.compose.generated.resources.alerts_open_follow
import tackle.shared.compose.generated.resources.alerts_participants
import tackle.shared.compose.generated.resources.alerts_poll
import tackle.shared.compose.generated.resources.alerts_quote
import tackle.shared.compose.generated.resources.alerts_quoted_update
import tackle.shared.compose.generated.resources.alerts_reblog
import tackle.shared.compose.generated.resources.alerts_report
import tackle.shared.compose.generated.resources.alerts_severed
import tackle.shared.compose.generated.resources.alerts_sign_up
import tackle.shared.compose.generated.resources.alerts_status
import tackle.shared.compose.generated.resources.alerts_unread
import tackle.shared.compose.generated.resources.alerts_update
import tackle.shared.compose.generated.resources.alerts_warning
import tackle.shared.compose.generated.resources.common_cancel
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.home_position_error
import tackle.shared.compose.generated.resources.inbox_confirm
import tackle.shared.compose.generated.resources.main_tab_notifications
import tackle.shared.compose.generated.resources.reactions_load_more
import tackle.shared.compose.generated.resources.requests_title
import tackle.shared.compose.generated.resources.scheduled_refresh

private const val POSITION_SETTLE_MS = 500L

internal val alertTypeLabels = mapOf(
    null to Res.string.alerts_all,
    "mention" to Res.string.alerts_mention,
    "status" to Res.string.alerts_status,
    "reblog" to Res.string.alerts_reblog,
    "follow" to Res.string.alerts_follow_type,
    "follow_request" to Res.string.requests_title,
    "favourite" to Res.string.alerts_favourite,
    "poll" to Res.string.alerts_poll,
    "update" to Res.string.alerts_update,
    "quote" to Res.string.alerts_quote,
    "quoted_update" to Res.string.alerts_quoted_update,
    "added_to_collection" to Res.string.alerts_added,
    "collection_update" to Res.string.alerts_collection,
    "admin.sign_up" to Res.string.alerts_sign_up,
    "admin.report" to Res.string.alerts_report,
    "severed_relationships" to Res.string.alerts_severed,
    "moderation_warning" to Res.string.alerts_warning,
)

@Composable
internal fun AlertsContent(component: AlertsComponent) {
    val model by component.model.subscribeAsState()
    val children by component.items.subscribeAsState()
    val alerts = children.items
    key(model.type) {
        val state = rememberLazyListState()
        AlertsToolbar(component, model, alerts.isNotEmpty())
        if (model.positionFailed) {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(Res.string.home_position_error), Modifier.weight(1f))
                TextButton(component::onRetry, Modifier.testTag("alerts-marker-retry"), enabled = !model.loading) {
                    Text(stringResource(Res.string.common_retry))
                }
            }
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().testTag("alerts-feed"),
            state = state,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            itemsIndexed(alerts, key = { _, alert -> alert.key }) { index, alert ->
                Column(Modifier.fillMaxWidth().testTag("alerts-row-${alert.key}")) {
                    AlertHeader(component, alert, model)
                    component.items[alert].status?.let { StatusContent(it) }
                    HorizontalDivider()
                }
                if (index == alerts.lastIndex) AlertsFooter(component, model, false)
            }
            if (alerts.isEmpty()) item { AlertsFooter(component, model, true) }
        }
        ChildItemsLifecycleController(
            items = component.items,
            lazyListState = state,
            forwardPreloadCount = 1,
            backwardPreloadCount = 1,
            itemIndexConverter = { it },
        )
        if (model.type == null) AlertPosition(component, state, model.restoreKey, alerts)
    }
}

@Composable
private fun AlertPosition(component: AlertsComponent, state: LazyListState, target: String?, alerts: List<Alert>) {
    LaunchedEffect(component, target, alerts) {
        if (target != null) {
            val index = alerts.indexOfFirst { it.key == target }
            if (index >= 0) {
                state.scrollToItem(index)
                component.onRestored()
            }
        } else {
            // Ignore first layout, including a restored anchor clamped by the bottom of a short page.
            snapshotFlow {
                val top = state.layoutInfo.visibleItemsInfo.firstOrNull()
                // A filter switch can leave the previous layout visible until the next measure.
                if (state.isScrollInProgress || top == null) null else alerts.getOrNull(top.index)?.key?.takeIf { it == top.key }
            }.dropWhile { it == null }.drop(1).collectLatest { key ->
                if (key != null) {
                    delay(POSITION_SETTLE_MS)
                    component.onPositionChanged(key)
                }
            }
        }
    }
}

@Composable
private fun AlertsToolbar(component: AlertsComponent, model: Model, hasRows: Boolean) {
    Column(Modifier.fillMaxWidth()) {
        var clear by remember { mutableStateOf(false) }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                model.unread?.let { stringResource(Res.string.alerts_unread, it) } ?: stringResource(Res.string.main_tab_notifications),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
            )
            TackleAppBarButton(
                Res.drawable.scheduled_refresh, Res.string.scheduled_refresh, Modifier.testTag("alerts-refresh"),
                enabled = !model.loading, onClick = component::refresh,
            )
        }
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            TypeSelector(component, model)
            if (model.type == null && hasRows) {
                TextButton(component::onMarkRead, Modifier.testTag("alerts-mark-read"), enabled = model.canMarkRead) {
                    Text(stringResource(Res.string.alerts_mark))
                }
            }
            TextButton({ clear = true }, Modifier.testTag("alerts-clear"), enabled = !model.loading && hasRows) {
                Text(stringResource(Res.string.alerts_clear))
            }
        }
        if (clear) {
            ConfirmDismiss(stringResource(Res.string.alerts_clear_prompt), { clear = false }, component::onClear)
        }
    }
}

@Composable
private fun TypeSelector(component: AlertsComponent, model: Model) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton({ expanded = true }, Modifier.testTag("alerts-types"), enabled = !model.loading) {
            Text(stringResource(alertTypeLabels.getValue(model.type)) + " ▾")
        }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            alertTypeLabels.forEach { (type, label) ->
                DropdownMenuItem(
                    text = { Text(stringResource(label)) },
                    modifier = Modifier.testTag("alerts-type-${type ?: "all"}"),
                    onClick = {
                        expanded = false
                        component.onTypeClick(type)
                    },
                )
            }
        }
    }
}

@Composable
private fun AlertHeader(component: AlertsComponent, alert: Alert, model: Model) {
    val expanded = model.detailsKey == alert.key
    var dismiss by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        val label = alertTypeLabels[alert.type]?.let { stringResource(it) } ?: alert.type
        Text(
            text = if (alert.count > 1) "$label · ${alert.count}" else label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        alert.accounts.firstOrNull()?.let { actor ->
            Identity(
                actor,
                Modifier.fillMaxWidth().testTag("alerts-actor-${actor.id}")
                    .clickable(role = Role.Button) { component.onAccountClick(actor.id) }.padding(top = 8.dp),
            )
        }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(
                { component.onDetailsClick(alert.key) }, Modifier.testTag("alerts-details-${alert.key}"), enabled = !model.loading,
            ) {
                Text(stringResource(if (expanded) Res.string.alerts_collapse else Res.string.alerts_details))
            }
            if (alert.type == "follow_request") {
                TextButton({ component.onFollowRequestClick(alert.key) }, Modifier.testTag("alerts-follow-request-${alert.key}")) {
                    Text(stringResource(Res.string.alerts_open_follow))
                }
            }
            TextButton({ dismiss = true }, Modifier.testTag("alerts-dismiss-${alert.key}"), enabled = !model.loading) {
                Text(stringResource(Res.string.alerts_dismiss))
            }
        }
        if (dismiss) {
            val prompt = if (alert.count > 1) Res.string.alerts_dismiss_group else Res.string.alerts_dismiss_prompt
            ConfirmDismiss(stringResource(prompt), { dismiss = false }) { component.onDismiss(alert.key) }
        }
        if (expanded) Participants(component, alert, model)
    }
}

@Composable
private fun Participants(component: AlertsComponent, alert: Alert, model: Model) {
    Column(Modifier.fillMaxWidth()) {
        alert.createdAt?.let {
            Text(DateTimeUtils.prettify(it.toLocalDateTimeCustom(TimeZone.UTC)) + " UTC", style = MaterialTheme.typography.bodyMedium)
        }
        if (model.participants.isNotEmpty()) {
            Text(stringResource(Res.string.alerts_participants), style = MaterialTheme.typography.titleSmall)
            model.participants.forEach { account ->
                Identity(
                    account,
                    Modifier.fillMaxWidth().testTag("alerts-participant-${account.id}")
                        .clickable(role = Role.Button) { component.onAccountClick(account.id) }.padding(vertical = 8.dp),
                )
            }
        }
        if (model.hasMoreAccounts) {
            TextButton(component::onMoreAccounts, Modifier.testTag("alerts-more-accounts"), enabled = !model.loading) {
                Text(stringResource(Res.string.reactions_load_more))
            }
        }
    }
}

@Composable
private fun ConfirmDismiss(prompt: String, cancel: () -> Unit, confirm: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Text(prompt)
        Row(Modifier.align(Alignment.End)) {
            TextButton(cancel) { Text(stringResource(Res.string.common_cancel)) }
            TextButton(
                onClick = {
                    cancel()
                    confirm()
                },
                modifier = Modifier.testTag("alerts-confirm"),
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) { Text(stringResource(Res.string.inbox_confirm)) }
        }
    }
}

@Composable
private fun AlertsFooter(component: AlertsComponent, model: Model, empty: Boolean) {
    when {
        model.loading -> CircularProgressIndicator(Modifier.padding(16.dp))
        model.failed -> Retry(stringResource(Res.string.alerts_error), component::onRetry, enabled = true)
        model.hasMore -> TextButton(component::onLoadMore, Modifier.testTag("alerts-more")) {
            Text(stringResource(Res.string.reactions_load_more))
        }
        empty -> Text(stringResource(Res.string.alerts_empty), Modifier.padding(20.dp))
    }
}
