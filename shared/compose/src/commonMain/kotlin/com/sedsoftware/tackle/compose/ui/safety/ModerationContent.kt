package com.sedsoftware.tackle.compose.ui.safety

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.sedsoftware.tackle.compose.designsystem.control.ChoiceKind
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.control.MulberryChoice
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasGlyph
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.layout.TackleScreenLayout
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.ui.reactions.featureBack
import com.sedsoftware.tackle.compose.widget.TackleTextField
import com.sedsoftware.tackle.profile.safety.ModerationComponent
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Feedback
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Reason
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Report
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_cancel
import tackle.shared.compose.generated.resources.moderation_comment
import tackle.shared.compose.generated.resources.moderation_confirm_send
import tackle.shared.compose.generated.resources.moderation_other
import tackle.shared.compose.generated.resources.moderation_reason
import tackle.shared.compose.generated.resources.moderation_required
import tackle.shared.compose.generated.resources.moderation_rules
import tackle.shared.compose.generated.resources.moderation_send
import tackle.shared.compose.generated.resources.moderation_send_error
import tackle.shared.compose.generated.resources.moderation_spam
import tackle.shared.compose.generated.resources.moderation_violation
import tackle.shared.compose.generated.resources.profile_discard
import tackle.shared.compose.generated.resources.profile_discard_action
import tackle.shared.compose.generated.resources.report_recipient
import tackle.shared.compose.generated.resources.report_title
import tackle.shared.compose.generated.resources.status_content_description_back

@Composable
internal fun ModerationContent(component: ModerationComponent, onBack: () -> Unit) {
    val model by component.model.subscribeAsState()
    val report = model.report
    if (model.expiredSession || report == null) {
        Restrictions(component, model, onBack)
        return
    }
    key(component) {
        val events = remember(model) { ModerationEvents(component, model) }
        DisposableEffect(events) { onDispose { events.mounted = false } }
        ReportScreen(events, report)
    }
}

@Composable
internal fun ReportScreen(events: ModerationEvents, report: Report, firstItem: Int = 0) = MulberryTheme {
    val back = { events.perform { onCloseReport() } }
    TackleScreenLayout(
        modifier = Modifier.featureBack(back),
        topBar = {
            val description = stringResource(Res.string.status_content_description_back)
            Row(Modifier.fillMaxWidth().statusBarsPadding(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(back, Modifier.testTag("report-back").semantics { contentDescription = description }) {
                    AtlasGlyph(AtlasIcon.EDITOR_BACK)
                }
                Text(
                    stringResource(Res.string.report_title), Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                )
            }
        },
    ) {
        Box(Modifier.fillMaxSize().imePadding(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 560.dp).fillMaxSize()) {
                HorizontalDivider()
                if (events.model.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                val list = rememberLazyListState(firstItem)
                val focus = remember { EvidenceFocus() }
                val posts = remember(report.posts, report.initialPostId) { report.evidence }
                LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag("report-list"), state = list) {
                    reportForm(events, report, focus)
                    if (report.postsOpen) evidenceRows(events, report, posts, focus)
                }
                RestoreEvidenceFocus(events, posts, focus, list)
                if (events.model.feedback == Feedback.SEND_FAILED) {
                    Text(
                        stringResource(Res.string.moderation_send_error),
                        Modifier.padding(horizontal = TackleSpacing.screenEdge).semantics { liveRegion = LiveRegionMode.Polite },
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                HorizontalDivider()
                ConfirmButton(events, report.valid && events.enabled && !report.discarding)
            }
        }
    }
    if (report.discarding) DiscardReport(back) { events.perform { onDiscardReport(report) } }
}

private fun LazyListScope.reportForm(events: ModerationEvents, report: Report, focus: EvidenceFocus) {
    item("form") {
        Column(Modifier.padding(horizontal = TackleSpacing.screenEdge), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "@${events.model.handle}", Modifier.padding(top = 16.dp).testTag("report-handle"),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                stringResource(Res.string.report_recipient), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            HorizontalDivider()
            ReportReasons(events, report)
            HorizontalDivider()
            val label = if (report.reason == Reason.OTHER) Res.string.moderation_required else Res.string.moderation_comment
            val description = stringResource(label)
            Text(description, style = MaterialTheme.typography.titleSmall)
            TackleTextField(
                value = report.comment,
                onValueChange = events::comment,
                minLines = 2,
                maxLines = 5,
                enabled = events.enabled,
                shape = TackleShapes.control,
                modifier = Modifier.fillMaxWidth().testTag("report-comment").semantics { contentDescription = description },
            )
            HorizontalDivider()
        }
    }
    item("posts") { EvidenceToggle(events, report, focus) }
}

@Composable
private fun ReportReasons(events: ModerationEvents, report: Report) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(stringResource(Res.string.moderation_reason), style = MaterialTheme.typography.titleSmall)
    Column(Modifier.selectableGroup()) {
        for (reason in Reason.entries) {
            if (reason == Reason.VIOLATION && report.rules.isEmpty()) continue
            val label = when (reason) {
                Reason.SPAM -> Res.string.moderation_spam
                Reason.VIOLATION -> Res.string.moderation_violation
                Reason.OTHER -> Res.string.moderation_other
            }
            MulberryChoice(
                stringResource(label), ChoiceKind.Radio, report.reason == reason,
                { events.perform { onReason(reason) } }, Modifier.testTag("report-$reason"), enabled = events.enabled,
            )
        }
    }
    if (report.reason == Reason.VIOLATION) {
        HorizontalDivider()
        Text(stringResource(Res.string.moderation_rules), style = MaterialTheme.typography.titleSmall)
        report.rules.forEach { rule ->
            MulberryChoice(
                rule.text, ChoiceKind.Checkbox, rule.id in report.ruleIds,
                { events.perform { onRule(rule.id) } }, Modifier.testTag("report-rule-${rule.id}"), enabled = events.enabled,
            )
        }
    }
}

@Composable
private fun DiscardReport(cancel: () -> Unit, discard: () -> Unit) {
    AlertDialog(
        onDismissRequest = cancel,
        title = { Text(stringResource(Res.string.profile_discard)) },
        dismissButton = {
            val focus = remember { FocusRequester() }
            TextButton(cancel, Modifier.focusRequester(focus).testTag("report-keep").featureBack(cancel)) {
                Text(stringResource(Res.string.common_cancel))
            }
            LaunchedEffect(Unit) { focus.requestFocus() }
        },
        confirmButton = {
            TextButton(discard, Modifier.testTag("report-discard").featureBack(cancel)) {
                Text(stringResource(Res.string.profile_discard_action))
            }
        },
    )
}

@Composable
private fun ConfirmButton(events: ModerationEvents, enabled: Boolean) {
    var open by remember(events) { mutableStateOf(false) }
    val title = stringResource(Res.string.moderation_send)
    MulberryButton(
        title, { events.perform { open = true } },
        Modifier.padding(horizontal = TackleSpacing.screenEdge, vertical = 8.dp).fillMaxWidth().testTag("report-send"),
        enabled = enabled,
    )
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(title) },
        text = { Text(stringResource(Res.string.moderation_confirm_send, "@${events.model.handle}")) },
        dismissButton = { TextButton({ open = false }) { Text(stringResource(Res.string.common_cancel)) } },
        confirmButton = {
            TextButton({
                if (open) {
                    open = false
                    events.perform { onSend() }
                }
            }, enabled = enabled) { Text(title) }
        },
    )
}
