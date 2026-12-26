@file:OptIn(ExperimentalLayoutApi::class)

package com.sedsoftware.tackle.compose.ui.notifications

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.control.TackleAppBarButton
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.ui.reactions.ProfileFormWindow
import com.sedsoftware.tackle.compose.ui.reactions.featureBack
import com.sedsoftware.tackle.domain.model.AlertRule
import com.sedsoftware.tackle.notifications.AlertRequestsComponent
import com.sedsoftware.tackle.notifications.AlertRequestsComponent.Model
import com.sedsoftware.tackle.notifications.PolicyAction
import com.sedsoftware.tackle.notifications.PolicyExit
import com.sedsoftware.tackle.notifications.PolicyField
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.alerts_allow
import tackle.shared.compose.generated.resources.alerts_allow_hint
import tackle.shared.compose.generated.resources.alerts_drop
import tackle.shared.compose.generated.resources.alerts_drop_hint
import tackle.shared.compose.generated.resources.alerts_filter
import tackle.shared.compose.generated.resources.alerts_filter_hint
import tackle.shared.compose.generated.resources.alerts_limited
import tackle.shared.compose.generated.resources.alerts_new_accounts
import tackle.shared.compose.generated.resources.alerts_not_followers
import tackle.shared.compose.generated.resources.alerts_not_following
import tackle.shared.compose.generated.resources.alerts_policy_back
import tackle.shared.compose.generated.resources.alerts_policy_check
import tackle.shared.compose.generated.resources.alerts_policy_discard
import tackle.shared.compose.generated.resources.alerts_policy_error
import tackle.shared.compose.generated.resources.alerts_policy_help
import tackle.shared.compose.generated.resources.alerts_policy_read
import tackle.shared.compose.generated.resources.alerts_policy_refresh
import tackle.shared.compose.generated.resources.alerts_policy_saved
import tackle.shared.compose.generated.resources.alerts_policy_title
import tackle.shared.compose.generated.resources.alerts_policy_verify
import tackle.shared.compose.generated.resources.alerts_private_mentions
import tackle.shared.compose.generated.resources.alerts_save
import tackle.shared.compose.generated.resources.alerts_unsupported
import tackle.shared.compose.generated.resources.common_cancel
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.scheduled_refresh

@Composable
internal fun AlertPolicyContent(component: AlertRequestsComponent, back: () -> Unit) = key(component) {
    val model by component.model.subscribeAsState()
    MulberryTheme {
        PolicyForm(model, component, back)
    }
}

private val Model.rulesEnabled: Boolean get() = !policyLoading && !policyReconcile && !policyReadFailed
private val Model.showRetry: Boolean get() = policyFailed && !policyUnsupported

@Composable
private fun PolicyForm(model: Model, component: AlertRequestsComponent, back: () -> Unit) {
    val version = model.policyVersion
    val act = { action: PolicyAction -> component.onPolicy(version, action) }
    val cancel = { act(PolicyAction.Cancel) }
    val draft = model.policyDraft ?: model.policy
    val picker = model.policyPicker
    val exit = model.policyDiscard
    val rows = remember { PolicyField.entries.associateWith { FocusRequester() } }
    val close = remember { FocusRequester() }
    val reload = remember { FocusRequester() }
    val retry = remember { FocusRequester() }
    var restore by remember { mutableStateOf<FocusRequester?>(null) }
    var requesting by remember { mutableStateOf(false) }
    fun request(action: PolicyAction, target: FocusRequester) {
        if (component.model.value.policyVersion == version) {
            requesting = true
            restore = target
            act(action)
        }
    }
    LaunchedEffect(version) {
        if (picker != null || exit != null) requesting = false
        when {
            picker != null -> restore = rows.getValue(picker)
            exit == PolicyExit.BACK -> restore = close
            exit == PolicyExit.REFRESH -> restore = reload
            !model.policyLoading -> {
                if (requesting && model.showRetry) {
                    retry.requestFocus()
                } else restore?.requestFocus()
                requesting = false
                restore = null
            }
        }
    }
    Column(Modifier.fillMaxSize().testTag("alerts-policy")) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            AlertsBack({ if (component.model.value.policyVersion == version) back() }, close)
            Text(
                stringResource(Res.string.alerts_policy_title), Modifier.weight(1f).semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
            key(version) {
                TackleAppBarButton(
                    AtlasIcon.SCHEDULED_REFRESH, Res.string.scheduled_refresh,
                    Modifier.testTag("alerts-policy-refresh").focusRequester(reload), !model.policyLoading,
                ) {
                    request(PolicyAction.Refresh, reload)
                }
            }
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
            if (draft != null && !model.policyUnsupported) {
                Text(
                    stringResource(Res.string.alerts_policy_help), Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val enabled = model.rulesEnabled
                key(version) {
                    PolicyField.entries.forEach { field ->
                        PolicyRow(field, field.value(draft), enabled, rows.getValue(field)) { act(PolicyAction.Open(field)) }
                        HorizontalDivider()
                    }
                }
            }
        }
        key(version) {
            PolicyFooter(
                model, retry,
                refresh = { request(if (model.policyReconcile) PolicyAction.Check else PolicyAction.Refresh, reload) },
                save = { request(PolicyAction.Save, close) },
            )
        }
    }
    if (picker != null && draft != null) key(version) {
        ProfileFormWindow(cancel) {
            PolicyChoices(picker, picker.value(draft), { act(PolicyAction.Choose(it)) }, cancel)
        }
    }
    if (exit != null) key(version) {
        Dialog(onDismissRequest = cancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            PolicyDiscard(exit == PolicyExit.REFRESH, {
                if (component.model.value.policyVersion == version) {
                    act(PolicyAction.Discard)
                    if (exit == PolicyExit.BACK && component.model.value.policyDraft == null) back()
                }
            }, cancel)
        }
    }
}

@Composable
private fun PolicyFooter(model: Model, retry: FocusRequester, refresh: () -> Unit, save: () -> Unit) {
    val read = model.policyReadFailed || model.policy == null || model.policyReconcile
    val message = when {
        model.policyLoading -> null
        model.policyUnsupported -> Res.string.alerts_unsupported
        model.policyReconcile -> Res.string.alerts_policy_check
        model.policyFailed && read -> Res.string.alerts_policy_read
        model.policyFailed -> Res.string.alerts_policy_error
        model.policySaved -> Res.string.alerts_policy_saved
        else -> null
    }
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (message != null) {
            Text(
                stringResource(message), Modifier.padding(vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyMedium,
                color = if (model.policyFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val button = Modifier.fillMaxWidth().padding(vertical = 8.dp).focusRequester(retry)
        when {
            model.policyLoading && read -> CircularProgressIndicator(Modifier.padding(16.dp))
            model.policyFailed && read -> MulberryButton(
                stringResource(if (model.policyReconcile) Res.string.alerts_policy_verify else Res.string.common_retry),
                refresh, button.testTag("alerts-policy-retry"), priority = ButtonPriority.Secondary,
            )
            model.policyDraft != null && !read -> MulberryButton(
                stringResource(Res.string.alerts_save), save, button.testTag("alerts-save"), loading = model.policyLoading,
            )
        }
    }
}

@Composable
private fun PolicyRow(field: PolicyField, value: AlertRule, enabled: Boolean, focus: FocusRequester, open: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("alerts-policy-${field.key}").focusRequester(focus)
            .clickable(enabled = enabled, role = Role.Button, onClick = open).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(field.label()), style = MaterialTheme.typography.bodyLarge)
            Text(stringResource(value.label()), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
        }
        AtlasGlyph(AtlasIcon.MATERIAL_EXPAND_MORE)
    }
}

@Composable
internal fun PolicyChoices(field: PolicyField, selected: AlertRule, choose: (AlertRule) -> Unit, cancel: () -> Unit) {
    val focus = remember { FocusRequester() }
    Column(Modifier.fillMaxWidth().featureBack(cancel).verticalScroll(rememberScrollState()).padding(16.dp)) {
        Text(stringResource(field.label()), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        AlertRule.entries.forEach { rule ->
            val active = selected == rule
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("alerts-policy-${field.key}-$rule")
                    .then(if (active) Modifier.focusRequester(focus) else Modifier)
                    .selectable(active, role = Role.RadioButton) { choose(rule) }.padding(vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(rule.label()), style = MaterialTheme.typography.titleSmall)
                    Text(
                        stringResource(rule.hint()), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (active) AtlasGlyph(AtlasIcon.ATTACHMENT_DONE, Modifier.size(24.dp), MaterialTheme.colorScheme.primary)
            }
        }
        MulberryButton(
            stringResource(Res.string.common_cancel), cancel, Modifier.fillMaxWidth().testTag("alerts-policy-cancel"),
            priority = ButtonPriority.Text,
        )
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}

@Composable
internal fun PolicyDiscard(refresh: Boolean, discard: () -> Unit, keep: () -> Unit) {
    val focus = remember { FocusRequester() }
    Surface(Modifier.widthIn(max = 432.dp).padding(16.dp).featureBack(keep), shape = TackleShapes.media) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(if (refresh) Res.string.alerts_policy_refresh else Res.string.alerts_policy_back),
                Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium,
            )
            MulberryButton(
                stringResource(Res.string.common_cancel), keep,
                Modifier.fillMaxWidth().focusRequester(focus).testTag("alerts-policy-keep"),
                priority = ButtonPriority.Text,
            )
            MulberryButton(
                stringResource(Res.string.alerts_policy_discard), discard, Modifier.fillMaxWidth().testTag("alerts-policy-discard"),
                priority = ButtonPriority.DestructiveText,
            )
        }
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}

private fun PolicyField.label() = when (this) {
    PolicyField.NOT_FOLLOWING -> Res.string.alerts_not_following
    PolicyField.NOT_FOLLOWERS -> Res.string.alerts_not_followers
    PolicyField.NEW_ACCOUNTS -> Res.string.alerts_new_accounts
    PolicyField.PRIVATE_MENTIONS -> Res.string.alerts_private_mentions
    PolicyField.LIMITED_ACCOUNTS -> Res.string.alerts_limited
}

private fun AlertRule.label() = when (this) {
    AlertRule.ACCEPT -> Res.string.alerts_allow
    AlertRule.FILTER -> Res.string.alerts_filter
    AlertRule.DROP -> Res.string.alerts_drop
}

private fun AlertRule.hint() = when (this) {
    AlertRule.ACCEPT -> Res.string.alerts_allow_hint
    AlertRule.FILTER -> Res.string.alerts_filter_hint
    AlertRule.DROP -> Res.string.alerts_drop_hint
}
