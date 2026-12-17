package com.sedsoftware.tackle.compose.ui.safety

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.TackleScreenTemplate
import com.sedsoftware.tackle.compose.widget.TackleTextField
import com.sedsoftware.tackle.profile.safety.ModerationComponent
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Action
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Feedback
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Model
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Reason
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Report
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Section
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_cancel
import tackle.shared.compose.generated.resources.common_retry
import tackle.shared.compose.generated.resources.editor_back
import tackle.shared.compose.generated.resources.moderation_account
import tackle.shared.compose.generated.resources.moderation_block
import tackle.shared.compose.generated.resources.moderation_block_domain
import tackle.shared.compose.generated.resources.moderation_blocked
import tackle.shared.compose.generated.resources.moderation_comment
import tackle.shared.compose.generated.resources.moderation_confirm_block
import tackle.shared.compose.generated.resources.moderation_confirm_domain
import tackle.shared.compose.generated.resources.moderation_confirm_send
import tackle.shared.compose.generated.resources.moderation_domains
import tackle.shared.compose.generated.resources.moderation_empty
import tackle.shared.compose.generated.resources.moderation_load_error
import tackle.shared.compose.generated.resources.moderation_mute
import tackle.shared.compose.generated.resources.moderation_mute_all
import tackle.shared.compose.generated.resources.moderation_mute_all_state
import tackle.shared.compose.generated.resources.moderation_mute_state
import tackle.shared.compose.generated.resources.moderation_muted
import tackle.shared.compose.generated.resources.moderation_initial_post
import tackle.shared.compose.generated.resources.moderation_no_posts
import tackle.shared.compose.generated.resources.moderation_other
import tackle.shared.compose.generated.resources.moderation_posts
import tackle.shared.compose.generated.resources.moderation_reason
import tackle.shared.compose.generated.resources.moderation_report
import tackle.shared.compose.generated.resources.moderation_required
import tackle.shared.compose.generated.resources.moderation_rules
import tackle.shared.compose.generated.resources.moderation_save_error
import tackle.shared.compose.generated.resources.moderation_saved
import tackle.shared.compose.generated.resources.moderation_send
import tackle.shared.compose.generated.resources.moderation_send_error
import tackle.shared.compose.generated.resources.moderation_sent
import tackle.shared.compose.generated.resources.moderation_spam
import tackle.shared.compose.generated.resources.moderation_title
import tackle.shared.compose.generated.resources.moderation_unblock
import tackle.shared.compose.generated.resources.moderation_unblock_domain
import tackle.shared.compose.generated.resources.moderation_unmute
import tackle.shared.compose.generated.resources.moderation_violation
import tackle.shared.compose.generated.resources.reactions_load_more
import tackle.shared.compose.generated.resources.status_content_description_back

@Composable
internal fun ModerationContent(component: ModerationComponent, onBack: () -> Unit) {
    val model by component.model.subscribeAsState()
    val report = model.report
    val title = when {
        report != null -> Res.string.moderation_report
        model.handle == null -> Res.string.moderation_title
        else -> Res.string.moderation_account
    }
    TackleScreenTemplate(
        titleResource = title,
        navigationIcon = Res.drawable.editor_back,
        navigationDescription = stringResource(Res.string.status_content_description_back),
        onNavigationClick = { if (report != null) component.onCloseReport() else if (!model.busy) onBack() },
    ) {
        Box(Modifier.fillMaxSize().imePadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 16.dp)) {
                if (model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                ModerationFeedback(model.feedback, component::onRetry)
                if (model.needsRelationship) ModerationFeedback(Feedback.LOAD_FAILED, component::onRetry)
                key(model.section, report != null) {
                    LazyColumn(
                        contentPadding = PaddingValues(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        model.handle?.let { item { Text("@$it", style = MaterialTheme.typography.titleMedium) } }
                        when {
                            report != null -> reportForm(component, report, !model.busy)
                            model.handle == null -> moderationLists(component, model)
                            else -> item { ModerationActions(component, model) }
                        }
                        if (model.hasMore && model.feedback != Feedback.LOAD_FAILED) item {
                            TextButton(component::onLoadMore, enabled = !model.busy) {
                                Text(stringResource(Res.string.reactions_load_more))
                            }
                        }
                        if (report != null) item {
                            ConfirmButton(
                                Res.string.moderation_send,
                                stringResource(Res.string.moderation_confirm_send, "@${model.handle}"),
                                report.valid && !model.busy,
                                component::onSend,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModerationFeedback(feedback: Feedback?, retry: () -> Unit) {
    val message = when (feedback) {
        null -> return
        Feedback.SAVED -> Res.string.moderation_saved
        Feedback.SENT -> Res.string.moderation_sent
        Feedback.LOAD_FAILED -> Res.string.moderation_load_error
        Feedback.SAVE_FAILED -> Res.string.moderation_save_error
        Feedback.SEND_FAILED -> Res.string.moderation_send_error
    }
    val success = feedback == Feedback.SAVED || feedback == Feedback.SENT
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(message),
            Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            color = if (success) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
        )
        if (feedback == Feedback.LOAD_FAILED) TextButton(retry) { Text(stringResource(Res.string.common_retry)) }
    }
}

private fun LazyListScope.moderationLists(component: ModerationComponent, model: Model) {
    item {
        Column(Modifier.selectableGroup()) {
            Section.entries.forEach { section ->
                val title = when (section) {
                    Section.MUTED -> Res.string.moderation_muted
                    Section.BLOCKED -> Res.string.moderation_blocked
                    Section.DOMAINS -> Res.string.moderation_domains
                }
                Choice(title, model.section == section, !model.busy) { component.onSection(section) }
            }
        }
        HorizontalDivider()
    }
    if (model.entries.isEmpty() && !model.busy && model.feedback != Feedback.LOAD_FAILED) {
        item { Text(stringResource(Res.string.moderation_empty)) }
    }
    items(model.entries, key = { it.id }) { entry ->
        val undo = when (model.section) {
            Section.MUTED -> Res.string.moderation_unmute
            Section.BLOCKED -> Res.string.moderation_unblock
            Section.DOMAINS -> Res.string.moderation_unblock_domain
        }
        Text(entry.label, style = MaterialTheme.typography.titleSmall)
        TextButton({ component.onUndo(entry) }, enabled = !model.busy) { Text(stringResource(undo)) }
        HorizontalDivider()
    }
}

@Composable
private fun ModerationActions(component: ModerationComponent, model: Model) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        model.relationship?.let { flags ->
            if (flags.muting) {
                val status = if (flags.mutingNotifications) Res.string.moderation_mute_all_state else Res.string.moderation_mute_state
                Text(stringResource(status))
                ActionButton(Res.string.moderation_unmute, !model.busy) { component.onAction(Action.UNMUTE) }
            }
            if (!flags.muting || flags.mutingNotifications) {
                ActionButton(Res.string.moderation_mute, !model.busy) { component.onAction(Action.MUTE) }
            }
            if (!flags.muting || !flags.mutingNotifications) {
                ActionButton(Res.string.moderation_mute_all, !model.busy) { component.onAction(Action.MUTE_WITH_NOTIFICATIONS) }
            }
            HorizontalDivider()
            if (flags.blocking) {
                ActionButton(Res.string.moderation_unblock, !model.busy) { component.onAction(Action.UNBLOCK) }
            } else {
                ConfirmButton(
                    Res.string.moderation_block,
                    stringResource(Res.string.moderation_confirm_block, "@${model.handle}"),
                    !model.busy,
                ) { component.onAction(Action.BLOCK) }
            }
            model.domain?.let { domain ->
                Text(domain, style = MaterialTheme.typography.titleSmall)
                if (flags.domainBlocking) {
                    ActionButton(Res.string.moderation_unblock_domain, !model.busy) { component.onAction(Action.UNBLOCK_DOMAIN) }
                } else {
                    ConfirmButton(
                        Res.string.moderation_block_domain,
                        stringResource(Res.string.moderation_confirm_domain, domain),
                        !model.busy,
                    ) { component.onAction(Action.BLOCK_DOMAIN) }
                }
            }
            HorizontalDivider()
        }
        ActionButton(Res.string.moderation_report, !model.busy && model.feedback != Feedback.SENT, component::onOpenReport)
    }
}

private fun LazyListScope.reportForm(component: ModerationComponent, report: Report, enabled: Boolean) {
    item {
        Text(stringResource(Res.string.moderation_reason), style = MaterialTheme.typography.titleSmall)
        Column(Modifier.selectableGroup()) {
            Choice(Res.string.moderation_spam, report.reason == Reason.SPAM, enabled) { component.onReason(Reason.SPAM) }
            if (report.rules.isNotEmpty()) {
                Choice(Res.string.moderation_violation, report.reason == Reason.VIOLATION, enabled) { component.onReason(Reason.VIOLATION) }
            }
            Choice(Res.string.moderation_other, report.reason == Reason.OTHER, enabled) { component.onReason(Reason.OTHER) }
        }
    }
    if (report.reason == Reason.VIOLATION) {
        item { Text(stringResource(Res.string.moderation_rules), style = MaterialTheme.typography.titleSmall) }
        items(report.rules) { rule ->
            CheckRow(rule.text, rule.id in report.ruleIds, enabled) { component.onRule(rule.id) }
        }
    }
    item {
        val label = if (report.reason == Reason.OTHER) Res.string.moderation_required else Res.string.moderation_comment
        TackleTextField(
            value = report.comment,
            onValueChange = component::onComment,
            label = { Text(stringResource(label)) },
            minLines = 2,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
        )
    }
    item {
        Text(stringResource(Res.string.moderation_posts), style = MaterialTheme.typography.titleSmall)
        if (report.posts.isEmpty() && report.initialPostId == null && enabled) {
            Text(stringResource(Res.string.moderation_no_posts))
        }
        report.initialPostId?.let { id ->
            FilterChip(
                selected = id in report.postIds,
                onClick = { component.onPost(id) },
                enabled = enabled,
                label = { Text(stringResource(Res.string.moderation_initial_post, id)) },
            )
        }
    }
    items(report.posts.filterNot { it.id == report.initialPostId }, key = { it.id }) { post ->
        CheckRow(post.label, post.id in report.postIds, enabled) { component.onPost(post.id) }
    }
}

@Composable
private fun Choice(label: StringResource, selected: Boolean, enabled: Boolean, choose: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected, enabled, Role.RadioButton) { if (!selected) choose() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected, onClick = null, enabled = enabled)
        Text(stringResource(label), Modifier.padding(start = 12.dp))
    }
}

@Composable
private fun CheckRow(label: String, checked: Boolean, enabled: Boolean, toggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, enabled, Role.Checkbox) { toggle() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked, onCheckedChange = null, enabled = enabled)
        Text(label, Modifier.padding(start = 12.dp), maxLines = 4, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ActionButton(label: StringResource, enabled: Boolean, click: () -> Unit) {
    OutlinedButton(click, modifier = Modifier.fillMaxWidth(), enabled = enabled) { Text(stringResource(label)) }
}

@Composable
private fun ConfirmButton(label: StringResource, message: String, enabled: Boolean, confirm: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    val title = stringResource(label)
    if (label == Res.string.moderation_send) {
        Button({ open = true }, Modifier.fillMaxWidth(), enabled = enabled) { Text(title) }
    } else {
        ActionButton(label, enabled) { open = true }
    }
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(title) },
        text = { Text(message) },
        dismissButton = { TextButton({ open = false }) { Text(stringResource(Res.string.common_cancel)) } },
        confirmButton = {
            TextButton({ open = false; confirm() }, enabled = enabled) { Text(title) }
        },
    )
}
