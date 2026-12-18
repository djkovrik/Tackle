package com.sedsoftware.tackle.compose.ui.notifications

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.ui.reactions.Identity
import com.sedsoftware.tackle.compose.ui.reactions.Retry
import com.sedsoftware.tackle.compose.widget.TackleButton
import com.sedsoftware.tackle.notifications.NotificationsTabComponent
import com.sedsoftware.tackle.notifications.NotificationsTabComponent.Model
import com.sedsoftware.tackle.notifications.NotificationsTabComponent.Section
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.alerts_feed
import tackle.shared.compose.generated.resources.alerts_follow
import tackle.shared.compose.generated.resources.alerts_policy
import tackle.shared.compose.generated.resources.alerts_requests
import tackle.shared.compose.generated.resources.main_tab_notifications
import tackle.shared.compose.generated.resources.reactions_load_more
import tackle.shared.compose.generated.resources.requests_accept
import tackle.shared.compose.generated.resources.requests_accepted
import tackle.shared.compose.generated.resources.requests_check
import tackle.shared.compose.generated.resources.requests_empty
import tackle.shared.compose.generated.resources.requests_error
import tackle.shared.compose.generated.resources.requests_inactive
import tackle.shared.compose.generated.resources.requests_incoming
import tackle.shared.compose.generated.resources.requests_notifications_empty
import tackle.shared.compose.generated.resources.requests_reject
import tackle.shared.compose.generated.resources.requests_rejected
import tackle.shared.compose.generated.resources.requests_title
import tackle.shared.compose.generated.resources.scheduled_refresh

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NotificationsTabContent(component: NotificationsTabComponent, modifier: Modifier = Modifier) {
    val section by component.section.subscribeAsState()
    Column(modifier.fillMaxSize()) {
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Section.entries.forEach { destination ->
                val (name, tag) = when (destination) {
                    Section.ALERTS -> Res.string.alerts_feed to "alerts-feed-tab"
                    Section.REQUESTS -> Res.string.alerts_requests to "alerts-request-tab"
                    Section.POLICY -> Res.string.alerts_policy to "alerts-policy-tab"
                    Section.FOLLOW -> Res.string.alerts_follow to "alerts-follow-tab"
                }
                FilterChip(
                    selected = section == destination,
                    onClick = { component.onSectionClick(destination) },
                    label = { Text(stringResource(name)) },
                    modifier = Modifier.testTag(tag),
                )
            }
            LocalPushController.current?.let { PushSettingsButton(it) }
        }
        HorizontalDivider()
        val sections = rememberSaveableStateHolder()
        sections.SaveableStateProvider(section.name) {
            when (section) {
                Section.ALERTS -> AlertsContent(component.alerts)
                Section.REQUESTS -> AlertRequestsContent(component.alertRequests)
                Section.POLICY -> AlertPolicyContent(component.alertRequests)
                Section.FOLLOW -> FollowRequestsContent(component)
            }
        }
    }
}

@Composable
private fun FollowRequestsContent(component: NotificationsTabComponent) {
    val model by component.model.subscribeAsState()
    val enabled = !model.loading && model.busyId == null
    key(model.notifications) {
        LazyColumn(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(Res.string.requests_title),
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = component::onRefresh, enabled = enabled) {
                            Text(stringResource(Res.string.scheduled_refresh))
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            modifier = Modifier.weight(1f, fill = false),
                            selected = !model.notifications,
                            enabled = enabled,
                            onClick = { component.onSourceClick(false) },
                            label = { Text(stringResource(Res.string.requests_incoming)) },
                        )
                        FilterChip(
                            modifier = Modifier.weight(1f, fill = false),
                            selected = model.notifications,
                            enabled = enabled,
                            onClick = { component.onSourceClick(true) },
                            label = { Text(stringResource(Res.string.main_tab_notifications)) },
                        )
                    }
                }
            }
            items(model.items, key = { it.id }) { account ->
                HorizontalDivider()
                Identity(
                    account,
                    Modifier.fillMaxWidth().clickable(role = Role.Button) { component.onAccountClick(account.id) }
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                )
                RequestActions(component, model, account.id)
            }
            item {
                when {
                    model.loading -> CircularProgressIndicator(Modifier.padding(16.dp))
                    model.failed -> Retry(stringResource(Res.string.requests_error), component::onRetry, enabled)
                    model.hasMore -> TextButton(onClick = component::onLoadMore, enabled = enabled) {
                        Text(stringResource(Res.string.reactions_load_more))
                    }
                    model.items.isEmpty() -> Text(
                        stringResource(if (model.notifications) Res.string.requests_notifications_empty else Res.string.requests_empty),
                        modifier = Modifier.padding(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun RequestActions(component: NotificationsTabComponent, model: Model, id: String) {
    val outcome = when {
        model.outcomes[id] == true -> Res.string.requests_accepted
        model.outcomes[id] == false -> Res.string.requests_rejected
        id in model.inactive -> Res.string.requests_inactive
        else -> null
    }
    val enabled = model.busyId == null && !model.loading
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            outcome != null -> Text(
                stringResource(outcome),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            id in model.unverified -> TextButton(onClick = { component.onSourceClick(false) }, enabled = enabled) {
                Text(stringResource(Res.string.requests_check))
            }
            model.busyId == id -> CircularProgressIndicator()
            else -> {
                TextButton(
                    onClick = { component.onDecision(id, false) },
                    enabled = enabled,
                    modifier = Modifier.weight(1f, fill = false),
                ) {
                    Text(stringResource(Res.string.requests_reject))
                }
                TackleButton(
                    modifier = Modifier.weight(1f, fill = false),
                    text = stringResource(Res.string.requests_accept),
                    onClick = { component.onDecision(id, true) },
                    enabled = enabled,
                )
            }
        }
    }
}
