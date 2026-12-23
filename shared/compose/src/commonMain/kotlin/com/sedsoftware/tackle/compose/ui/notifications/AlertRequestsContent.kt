@file:OptIn(ExperimentalLayoutApi::class)

package com.sedsoftware.tackle.compose.ui.notifications

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.ui.reactions.Identity
import com.sedsoftware.tackle.compose.ui.reactions.Retry
import com.sedsoftware.tackle.compose.widget.TackleAppBarButton
import com.sedsoftware.tackle.compose.widget.TackleButton
import com.sedsoftware.tackle.domain.model.AlertPolicy
import com.sedsoftware.tackle.domain.model.AlertRequest
import com.sedsoftware.tackle.domain.model.AlertRule
import com.sedsoftware.tackle.notifications.AlertRequestsComponent
import com.sedsoftware.tackle.notifications.AlertRequestsComponent.Model
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.alerts_allow
import tackle.shared.compose.generated.resources.alerts_collapse
import tackle.shared.compose.generated.resources.alerts_details
import tackle.shared.compose.generated.resources.alerts_drop
import tackle.shared.compose.generated.resources.alerts_filter
import tackle.shared.compose.generated.resources.alerts_limited
import tackle.shared.compose.generated.resources.alerts_merging
import tackle.shared.compose.generated.resources.alerts_new_accounts
import tackle.shared.compose.generated.resources.alerts_not_followers
import tackle.shared.compose.generated.resources.alerts_not_following
import tackle.shared.compose.generated.resources.alerts_pending
import tackle.shared.compose.generated.resources.alerts_policy_error
import tackle.shared.compose.generated.resources.alerts_policy_help
import tackle.shared.compose.generated.resources.alerts_policy_title
import tackle.shared.compose.generated.resources.alerts_private_mentions
import tackle.shared.compose.generated.resources.alerts_request_count
import tackle.shared.compose.generated.resources.alerts_requests_empty
import tackle.shared.compose.generated.resources.alerts_requests_error
import tackle.shared.compose.generated.resources.alerts_requests_title
import tackle.shared.compose.generated.resources.alerts_save
import tackle.shared.compose.generated.resources.alerts_select
import tackle.shared.compose.generated.resources.alerts_selected
import tackle.shared.compose.generated.resources.alerts_unsupported
import tackle.shared.compose.generated.resources.reactions_load_more
import tackle.shared.compose.generated.resources.requests_accept
import tackle.shared.compose.generated.resources.requests_accepted
import tackle.shared.compose.generated.resources.requests_reject
import tackle.shared.compose.generated.resources.requests_rejected
import tackle.shared.compose.generated.resources.scheduled_refresh

@Composable
internal fun AlertRequestsContent(component: AlertRequestsComponent, back: () -> Unit) {
    val model by component.model.subscribeAsState()
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        RequestsHeading(Res.string.alerts_requests_title, !model.loading, back, component::onRefresh)
        RequestOutcome(model)
        if (model.selected.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(stringResource(Res.string.alerts_selected, model.selected.size))
                Decisions(null, !model.loading, component::onBatchDecision)
            }
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().testTag("alerts-requests"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(vertical = 8.dp),
        ) {
            items(model.items, key = { it.id }) { item -> RequestCard(item, model, component) }
            item {
                when {
                    model.loading -> CircularProgressIndicator(Modifier.padding(16.dp))
                    model.unsupported -> Text(stringResource(Res.string.alerts_unsupported))
                    model.failed -> Retry(stringResource(Res.string.alerts_requests_error), component::onRetry)
                    model.hasMore -> TextButton(component::onLoadMore, Modifier.testTag("alerts-more")) {
                        Text(stringResource(Res.string.reactions_load_more))
                    }
                    model.items.isEmpty() -> Text(stringResource(Res.string.alerts_requests_empty))
                }
            }
        }
    }
}

@Composable
private fun RequestOutcome(model: Model) {
    val result = when {
        model.merging -> Res.string.alerts_merging
        model.mergePending -> Res.string.alerts_pending
        model.accepted == true -> Res.string.requests_accepted
        model.accepted == false -> Res.string.requests_rejected
        else -> return
    }
    Text(
        stringResource(result),
        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun RequestCard(item: AlertRequest, model: Model, component: AlertRequestsComponent) {
    val detail = model.detail?.takeIf { it.id == item.id }
    val account = (detail ?: item).account
    val select = stringResource(Res.string.alerts_select, account.acct)
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Identity(
                    account,
                    Modifier.weight(1f).testTag("alerts-actor-${account.id}")
                        .clickable(role = Role.Button) { component.onAccountClick(account.id) },
                    expanded = detail != null,
                )
                Checkbox(
                    checked = item.id in model.selected,
                    onCheckedChange = { component.onToggle(item.id) },
                    enabled = !model.loading,
                    modifier = Modifier.testTag("alerts-select-${item.id}").semantics { contentDescription = select },
                )
            }
            Text(
                stringResource(Res.string.alerts_request_count, (detail ?: item).count),
                Modifier.padding(vertical = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            detail?.lastStatus?.takeIf {
                it.reblog == null && it.filtered.isEmpty() && !it.sensitive && it.spoilerText.isBlank()
            }?.contentAsPlainText?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(
                    onClick = { if (detail == null) component.onDetailsClick(item.id) else component.onDetailsDismiss() },
                    modifier = Modifier.testTag("alerts-view-${item.id}"),
                    enabled = !model.loading,
                ) {
                    Text(stringResource(if (detail == null) Res.string.alerts_details else Res.string.alerts_collapse))
                }
                Decisions(item.id, !model.loading) { accept -> component.onDecision(item.id, accept) }
            }
        }
    }
}

@Composable
private fun Decisions(id: String?, enabled: Boolean, decide: (Boolean) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val tag = if (id == null) "alerts-dismiss-selected" else "alerts-dismiss-request-$id"
        TextButton({ decide(false) }, Modifier.testTag(tag), enabled = enabled) {
            Text(stringResource(Res.string.requests_reject))
        }
        TackleButton(
            text = stringResource(Res.string.requests_accept),
            modifier = Modifier.testTag("alerts-accept-${id ?: "selected"}"),
            onClick = { decide(true) },
            enabled = enabled,
        )
    }
}

@Composable
internal fun RequestsHeading(title: StringResource, enabled: Boolean, back: () -> Unit, refresh: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        AlertsBack(back)
        Text(stringResource(title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        TackleAppBarButton(
            Res.drawable.scheduled_refresh, Res.string.scheduled_refresh, Modifier.testTag("alerts-refresh"), enabled, refresh,
        )
    }
}

@Composable
internal fun AlertPolicyContent(component: AlertRequestsComponent, back: () -> Unit) {
    val model by component.model.subscribeAsState()
    val policy = model.policy
    var draft by remember(policy) { mutableStateOf(policy) }
    Column(
        modifier = Modifier.fillMaxSize().testTag("alerts-policy").verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        RequestsHeading(Res.string.alerts_policy_title, !model.policyLoading, back) {
            draft = policy
            component.onPolicyRefresh()
        }
        when {
            model.policyLoading -> CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
            model.policyUnsupported -> Text(stringResource(Res.string.alerts_unsupported))
            model.policyFailed && policy == null -> Retry(stringResource(Res.string.alerts_policy_error), component::onPolicyRefresh)
            model.policyFailed -> Text(stringResource(Res.string.alerts_policy_error), color = MaterialTheme.colorScheme.error)
        }
        if (policy != null && !model.policyUnsupported) {
            PolicyForm(
                policy = policy,
                draft = draft ?: policy,
                enabled = !model.policyLoading,
                edit = { draft = it },
                save = component::onSavePolicy,
            )
        }
    }
}

@Composable
private fun PolicyForm(
    policy: AlertPolicy,
    draft: AlertPolicy,
    enabled: Boolean,
    edit: (AlertPolicy) -> Unit,
    save: (AlertPolicy) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(Res.string.alerts_policy_help),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Rule(Res.string.alerts_not_following, "notFollowing", draft.notFollowing, enabled) { edit(draft.copy(notFollowing = it)) }
        Rule(Res.string.alerts_not_followers, "notFollowers", draft.notFollowers, enabled) { edit(draft.copy(notFollowers = it)) }
        Rule(Res.string.alerts_new_accounts, "newAccounts", draft.newAccounts, enabled) { edit(draft.copy(newAccounts = it)) }
        Rule(Res.string.alerts_private_mentions, "privateMentions", draft.privateMentions, enabled) {
            edit(draft.copy(privateMentions = it))
        }
        Rule(Res.string.alerts_limited, "limitedAccounts", draft.limitedAccounts, enabled) { edit(draft.copy(limitedAccounts = it)) }
        TackleButton(
            text = stringResource(Res.string.alerts_save),
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp).testTag("alerts-save"),
            onClick = { save(draft) },
            enabled = enabled && draft != policy,
        )
    }
}

@Composable
private fun Rule(label: StringResource, key: String, value: AlertRule, enabled: Boolean, choose: (AlertRule) -> Unit) {
    Column {
        Text(stringResource(label), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AlertRule.entries.forEach { rule ->
                val name = when (rule) {
                    AlertRule.ACCEPT -> Res.string.alerts_allow
                    AlertRule.FILTER -> Res.string.alerts_filter
                    AlertRule.DROP -> Res.string.alerts_drop
                }
                FilterChip(
                    selected = value == rule,
                    enabled = enabled,
                    onClick = { choose(rule) },
                    label = { Text(stringResource(name)) },
                    modifier = Modifier.testTag("alerts-policy-$key-$rule"),
                )
            }
        }
    }
}
