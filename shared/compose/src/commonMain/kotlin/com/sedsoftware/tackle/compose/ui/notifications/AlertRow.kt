@file:OptIn(ExperimentalDecomposeApi::class)

package com.sedsoftware.tackle.compose.ui.notifications

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.sedsoftware.tackle.compose.designsystem.control.MenuCommand
import com.sedsoftware.tackle.compose.designsystem.control.MenuTrigger
import com.sedsoftware.tackle.compose.designsystem.control.rememberActionRipple
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.tackleActionSize
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalPostMenuPresentation
import com.sedsoftware.tackle.compose.ui.reactions.Identity
import com.sedsoftware.tackle.compose.ui.reactions.ProfileAvatar
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.Alert
import com.sedsoftware.tackle.notifications.AlertsComponent
import com.sedsoftware.tackle.notifications.AlertsComponent.Model
import com.sedsoftware.tackle.utils.DateTimeUtils
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.alert_row_added
import tackle.shared.compose.generated.resources.alert_row_favourite
import tackle.shared.compose.generated.resources.alert_row_favourites
import tackle.shared.compose.generated.resources.alert_row_follow
import tackle.shared.compose.generated.resources.alert_row_mention
import tackle.shared.compose.generated.resources.alert_row_menu
import tackle.shared.compose.generated.resources.alert_row_missing
import tackle.shared.compose.generated.resources.alert_row_quote
import tackle.shared.compose.generated.resources.alert_row_reblog
import tackle.shared.compose.generated.resources.alert_row_request
import tackle.shared.compose.generated.resources.alert_row_signup
import tackle.shared.compose.generated.resources.alert_row_status
import tackle.shared.compose.generated.resources.alert_row_update
import tackle.shared.compose.generated.resources.alerts_collapse
import tackle.shared.compose.generated.resources.alerts_details
import tackle.shared.compose.generated.resources.alerts_dismiss
import tackle.shared.compose.generated.resources.alerts_dismiss_group
import tackle.shared.compose.generated.resources.alerts_dismiss_prompt
import tackle.shared.compose.generated.resources.alerts_open_follow
import tackle.shared.compose.generated.resources.alerts_participants
import tackle.shared.compose.generated.resources.menu_collapsed
import tackle.shared.compose.generated.resources.menu_expanded
import tackle.shared.compose.generated.resources.reactions_load_more
import tackle.shared.compose.generated.resources.status_open_profile

private val actions = mapOf(
    "mention" to Res.string.alert_row_mention,
    "status" to Res.string.alert_row_status,
    "follow" to Res.string.alert_row_follow,
    "follow_request" to Res.string.alert_row_request,
    "favourite" to Res.string.alert_row_favourite,
    "reblog" to Res.string.alert_row_reblog,
    "update" to Res.string.alert_row_update,
    "quote" to Res.string.alert_row_quote,
    "added_to_collection" to Res.string.alert_row_added,
    "admin.sign_up" to Res.string.alert_row_signup,
)

internal class AlertSource(
    val component: AlertsComponent,
    val alert: Alert,
    val navigation: AlertReturn,
) {
    var mounted = true
    fun current() = mounted && component.isCurrent(alert)

    fun open(tag: String, action: () -> Unit) {
        if (current()) {
            navigation.origin = listOf(alert.key, tag)
            action()
        }
    }
}

@Composable
internal fun AlertRow(component: AlertsComponent, alert: Alert, model: Model, navigation: AlertReturn) {
    val source = remember(component, alert, navigation) { AlertSource(component, alert, navigation) }
    DisposableEffect(source) { onDispose { source.mounted = false } }
    val expanded = model.detailsKey == alert.key
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
        AlertHeader(source, expanded, model.loading)
        if (expanded) Participants(source, model)
        if (alert.type == "follow_request") {
            TextButton(
                { if (source.current()) component.onFollowRequestClick(alert.key) },
                Modifier.testTag("alerts-follow-request-${alert.key}"),
            ) { Text(stringResource(Res.string.alerts_open_follow)) }
        }
    }
    component.items[alert].status?.let { AlertPost(source, it) }
}

@Composable
private fun AlertHeader(source: AlertSource, expanded: Boolean, loading: Boolean) {
    val alert = source.alert
    val actor = alert.accounts.firstOrNull()?.takeIf { it.id.isNotBlank() }
    val name = actor?.displayName?.ifBlank { actor.username }
    val event = if (alert.type == "favourite") Res.string.alert_row_favourites else alertTypeLabels[alert.type]
    val label = event?.let { stringResource(it) } ?: alert.type
    val action = actions[alert.type]
    val title = when {
        alert.count > 1 -> "$label · ${alert.count}"
        name.isNullOrBlank() -> label
        action != null -> stringResource(action, name)
        else -> "$name · $label"
    }
    Row(Modifier.fillMaxWidth()) {
        if (actor != null) Actor(source, actor)
        val state = stringResource(if (expanded) Res.string.menu_expanded else Res.string.menu_collapsed)
        val toggle = stringResource(if (expanded) Res.string.alerts_collapse else Res.string.alerts_details)
        Column(
            Modifier.weight(1f).testTag("alerts-details-${alert.key}").semantics { stateDescription = state }
                .clickable(!loading, toggle, Role.Button) {
                    if (source.current()) source.component.onDetailsClick(alert.key)
                }.tackleActionSize().padding(horizontal = 6.dp, vertical = 8.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            alert.utc()?.let {
                Text(
                    DateTimeUtils.prettify(it).substringBefore(' '), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        key(source) { RowMenu(source, title, loading) }
    }
}

private fun Alert.utc() = createdAt?.let { runCatching { Instant.parse(it).toLocalDateTime(TimeZone.UTC) }.getOrNull() }

@Composable
private fun Actor(source: AlertSource, actor: Account) {
    val ripple = rememberActionRipple()
    val tag = "alerts-actor-${actor.id}"
    val label = stringResource(Res.string.status_open_profile) + " · @" + actor.acct
    Box(
        source.navigation.control(source.alert.key, tag).semantics { contentDescription = label }
            .clickable(interactionSource = ripple.source, indication = null, role = Role.Button) {
                source.open(tag) { source.component.onAccountClick(actor.id) }
            }.size(48.dp),
        contentAlignment = Alignment.Center,
    ) {
        val avatar = Modifier.size(40.dp)
        ProfileAvatar(actor, avatar)
        Box(avatar.then(ripple.indication(TackleShapes.avatar)))
    }
}

@Composable
private fun ColumnScope.Participants(source: AlertSource, model: Model) {
    val alert = source.alert
    val component = source.component
    alert.utc()?.let {
        val seconds = it.second.toString().padStart(2, '0')
        Text(DateTimeUtils.prettify(it) + ":$seconds UTC", style = MaterialTheme.typography.bodyMedium)
    }
    val accounts = model.participants.filter { it.id.isNotBlank() }.distinctBy { it.id }
    if (accounts.isNotEmpty() || !model.loading) {
        val title = if (accounts.isEmpty()) Res.string.alert_row_missing else Res.string.alerts_participants
        Text(stringResource(title), style = MaterialTheme.typography.titleSmall)
    }
    accounts.forEach { account ->
        val tag = "alerts-participant-${account.id}"
        Identity(
            account,
            source.navigation.control(alert.key, tag).fillMaxWidth()
                .clickable(role = Role.Button, onClickLabel = stringResource(Res.string.status_open_profile)) {
                    val latest = component.model.value
                    if (latest.detailsKey == alert.key && account in latest.participants) {
                        source.open(tag) { component.onAccountClick(account.id) }
                    }
                }.padding(vertical = 8.dp),
        )
    }
    if (model.hasMoreAccounts) {
        // A retained accessibility action must remain bound to its original page.
        key(model.participantPage) {
            TextButton(
                {
                    val current = component.model.value
                    if (source.current() && current.detailsKey == alert.key && current.participantPage === model.participantPage) {
                        component.onMoreAccounts()
                    }
                },
                Modifier.testTag("alerts-more-accounts"), enabled = !model.loading,
            ) { Text(stringResource(Res.string.reactions_load_more)) }
        }
    }
}

@Composable
private fun RowMenu(source: AlertSource, title: String, loading: Boolean) {
    val alert = source.alert
    val label = stringResource(Res.string.alert_row_menu, title)
    var prompt by remember { mutableStateOf<Any?>(null) }
    DisposableEffect(Unit) { onDispose { prompt = null } }
    val dismiss = stringResource(Res.string.alerts_dismiss)
    val command = MenuCommand(dismiss, AtlasIcon.EDITOR_DELETE, destructive = true) { prompt = Any() }
    if (!loading) {
        AlertMenu(label, listOf(listOf(command))) { open, expanded, focus ->
            MenuTrigger(
                label, LocalPostMenuPresentation.current, open,
                Modifier.focusRequester(focus).testTag("alerts-dismiss-${alert.key}"), expanded,
            )
        }
    } else {
        Box(Modifier.size(48.dp))
    }
    val ticket = prompt ?: return
    val close = { if (prompt === ticket) prompt = null }
    val message = if (alert.count > 1) Res.string.alerts_dismiss_group else Res.string.alerts_dismiss_prompt
    Dialog(onDismissRequest = close) {
        NotificationPrompt(stringResource(message), dismiss, null, close) {
            if (prompt === ticket && source.current()) {
                close()
                source.component.onDismiss(alert.key)
            }
        }
    }
}
