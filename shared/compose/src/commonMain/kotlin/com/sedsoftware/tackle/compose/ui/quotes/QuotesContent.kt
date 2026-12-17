package com.sedsoftware.tackle.compose.ui.quotes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.TackleScreenTemplate
import com.sedsoftware.tackle.compose.widget.TackleButton
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.quotes.QuotesComponent
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_cancel
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.editor_back
import tackle.shared.compose.generated.resources.quote_policy
import tackle.shared.compose.generated.resources.quote_policy_custom
import tackle.shared.compose.generated.resources.quote_policy_default
import tackle.shared.compose.generated.resources.quote_policy_followers
import tackle.shared.compose.generated.resources.quote_policy_nobody
import tackle.shared.compose.generated.resources.quote_policy_public
import tackle.shared.compose.generated.resources.quotes_empty
import tackle.shared.compose.generated.resources.quotes_error
import tackle.shared.compose.generated.resources.quotes_filtered
import tackle.shared.compose.generated.resources.quotes_loading
import tackle.shared.compose.generated.resources.quotes_open
import tackle.shared.compose.generated.resources.quotes_revoke
import tackle.shared.compose.generated.resources.quotes_revoke_text
import tackle.shared.compose.generated.resources.quotes_revoke_title
import tackle.shared.compose.generated.resources.quotes_title
import tackle.shared.compose.generated.resources.reactions_load_more
import tackle.shared.compose.generated.resources.status_content_description_back
import tackle.shared.compose.generated.resources.thread_open

@Composable
internal fun QuotesContent(component: QuotesComponent) {
    val model by component.model.subscribeAsState()
    TackleScreenTemplate(
        titleResource = Res.string.quotes_title,
        navigationIcon = Res.drawable.editor_back,
        navigationDescription = stringResource(Res.string.status_content_description_back),
        onNavigationClick = component::onBack,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = if (model.statuses.isEmpty() && !model.canChangePolicy) Arrangement.Center else Arrangement.Top,
        ) {
            if (model.canChangePolicy) {
                item {
                    QuotePolicyPicker(model.policy, allowDefault = false, enabled = !model.saving && model.revokingId == null) { policy ->
                        policy?.let(component::onPolicyChange)
                    }
                    HorizontalDivider()
                }
            }
            if (model.saving) item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
            items(model.statuses, key = { it.id }) { status ->
                QuotingPost(status, model, component)
                HorizontalDivider()
            }
            item {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    when {
                        model.loading -> {
                            CircularProgressIndicator()
                            Text(stringResource(Res.string.quotes_loading))
                        }
                        model.failed -> {
                            Text(stringResource(Res.string.quotes_error))
                            TackleButton(text = stringResource(Res.string.common_retry), onClick = component::onRetry)
                        }
                        model.hasMore -> TextButton(onClick = component::onLoadMore, enabled = !model.saving) {
                            Text(stringResource(Res.string.reactions_load_more))
                        }
                        model.statuses.isEmpty() -> Text(stringResource(Res.string.quotes_empty))
                    }
                }
            }
        }
    }
}

@Composable
private fun QuotingPost(status: Status, model: QuotesComponent.Model, component: QuotesComponent) {
    val enabled = !model.saving && model.revokingId == null
    Column(
        modifier = Modifier.fillMaxWidth().clickable(
            enabled = enabled,
            role = Role.Button,
            onClickLabel = stringResource(Res.string.thread_open),
        ) { component.onStatusClick(status.id) }.padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(
            text = "@${status.account.acct}",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = when {
                status.filtered.isNotEmpty() -> stringResource(Res.string.quotes_filtered)
                status.spoilerText.isNotBlank() -> status.spoilerText
                status.contentAsPlainText.isBlank() -> stringResource(Res.string.quotes_open)
                else -> status.contentAsPlainText
            },
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 5,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp),
        )
        if (model.revokingId == status.id) {
            RevokeConfirmation(status.account.acct, model.saving, component)
        } else if (model.isOwn) {
            TextButton(
                modifier = Modifier.align(Alignment.End),
                onClick = { component.onRevoke(status.id) },
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                enabled = enabled,
            ) {
                Text(stringResource(Res.string.quotes_revoke))
            }
        }
    }
}

@Composable
private fun RevokeConfirmation(acct: String, saving: Boolean, component: QuotesComponent) {
    Card(modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(stringResource(Res.string.quotes_revoke_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(Res.string.quotes_revoke_text, acct), style = MaterialTheme.typography.bodyMedium)
            Row(modifier = Modifier.align(Alignment.End)) {
                TextButton(onClick = component::onDismissRevoke, enabled = !saving) {
                    Text(stringResource(Res.string.common_cancel))
                }
                TextButton(
                    onClick = component::onConfirmRevoke,
                    enabled = !saving,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Text(stringResource(Res.string.quotes_revoke))
                }
            }
        }
    }
}

@Composable
internal fun QuotePolicyPicker(current: String?, allowDefault: Boolean, enabled: Boolean, onSelect: (String?) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .clickable(enabled = enabled, role = Role.Button) { expanded = true }
                .padding(horizontal = 16.dp, vertical = 8.dp),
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
                color = MaterialTheme.colorScheme.primary,
            )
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

private fun policyLabel(policy: String?, allowDefault: Boolean) = when (policy) {
    "public" -> Res.string.quote_policy_public
    "followers" -> Res.string.quote_policy_followers
    "nobody" -> Res.string.quote_policy_nobody
    else -> if (allowDefault) Res.string.quote_policy_default else Res.string.quote_policy_custom
}
