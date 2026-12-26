package com.sedsoftware.tackle.compose.ui.safety

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.sedsoftware.tackle.compose.designsystem.control.ButtonPriority
import com.sedsoftware.tackle.compose.designsystem.control.MulberryButton
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.designsystem.theme.TackleSpacing
import com.sedsoftware.tackle.compose.ui.reactions.featureBack
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Reason
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Report
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.common_cancel
import tackle.shared.compose.generated.resources.moderation_confirm_send
import tackle.shared.compose.generated.resources.moderation_other
import tackle.shared.compose.generated.resources.moderation_send
import tackle.shared.compose.generated.resources.moderation_send_error
import tackle.shared.compose.generated.resources.moderation_spam
import tackle.shared.compose.generated.resources.moderation_violation
import tackle.shared.compose.generated.resources.report_account
import tackle.shared.compose.generated.resources.report_moderators
import tackle.shared.compose.generated.resources.report_none_attached
import tackle.shared.compose.generated.resources.report_submit
import tackle.shared.compose.generated.resources.report_summary_count
import tackle.shared.compose.generated.resources.report_summary_reason
import tackle.shared.compose.generated.resources.report_to

internal fun Reason.label(): StringResource = when (this) {
    Reason.SPAM -> Res.string.moderation_spam
    Reason.VIOLATION -> Res.string.moderation_violation
    Reason.OTHER -> Res.string.moderation_other
}

@Composable
internal fun ConfirmButton(events: ModerationEvents, report: Report) {
    val origin = remember { FocusRequester() }
    var restore by remember { mutableStateOf(false) }
    val enabled = report.valid && events.enabled && !events.model.handle.isNullOrBlank()
    MulberryButton(
        stringResource(Res.string.moderation_send), { events.perform { onSend() } },
        Modifier.padding(horizontal = TackleSpacing.screenEdge, vertical = 8.dp)
            .fillMaxWidth().focusRequester(origin).testTag("report-send"),
        enabled = enabled, loading = events.model.sendingReport,
    )
    if (report.confirming) {
        val cancel = { events.perform { onCloseReport() } }
        Dialog(onDismissRequest = cancel) {
            ReportPrompt(checkNotNull(events.model.handle), report, cancel) {
                events.perform { onConfirmReport(report) }
            }
        }
    }
    LaunchedEffect(report.confirming, enabled) {
        if (report.confirming) restore = true
        if (enabled && restore) {
            withFrameNanos { }
            origin.requestFocus()
            restore = false
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReportPrompt(handle: String, report: Report, cancel: () -> Unit, confirm: () -> Unit) {
    val focus = remember { FocusRequester() }
    Surface(Modifier.widthIn(max = 400.dp).featureBack(cancel), shape = TackleShapes.media) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    stringResource(Res.string.moderation_confirm_send), Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                )
                if (report.unconfirmed) {
                    Text(
                        stringResource(Res.string.moderation_send_error), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                SummaryRow(Res.string.report_account, "@$handle", "report-target")
                SummaryRow(Res.string.report_summary_reason, stringResource(report.reason.label()), "report-summary-reason")
                SummaryRow(Res.string.report_summary_count, report.postIds.size.toString(), "report-summary-count")
                if (report.postIds.isEmpty()) {
                    Text(stringResource(Res.string.report_none_attached), style = MaterialTheme.typography.bodyMedium)
                }
                SummaryRow(Res.string.report_to, stringResource(Res.string.report_moderators), "report-recipient")
            }
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                MulberryButton(
                    stringResource(Res.string.common_cancel), cancel,
                    Modifier.focusRequester(focus).testTag("report-cancel"), priority = ButtonPriority.Text,
                )
                MulberryButton(stringResource(Res.string.report_submit), confirm, Modifier.testTag("report-confirm"))
            }
        }
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
}

@Composable
private fun SummaryRow(label: StringResource, value: String, tag: String) {
    Column {
        Text(stringResource(label), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, Modifier.testTag(tag), style = MaterialTheme.typography.bodyMedium)
    }
}
