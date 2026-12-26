package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.ui.safety.ModerationContent
import com.sedsoftware.tackle.compose.ui.safety.ReportPrompt
import com.sedsoftware.tackle.domain.model.SafetyRelationship
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Entry
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Feedback
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Model
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Reason
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Report
import com.sedsoftware.tackle.profile.safety.integration.ModerationComponentPreview
import org.jetbrains.compose.ui.tooling.preview.Preview

private val review = Report(
    reason = Reason.SPAM,
    initialPostId = "073",
    posts = listOf(
        Entry("073", "14.04.2026 18:20\nNew prints for sale"),
        Entry("74", "13.04.2026 09:30\nNew prints for sale"),
    ),
    postIds = setOf("073", "74"),
    comment = "Repeated advertisements in direct messages.",
)
private val withoutPosts = Report(reason = Reason.OTHER, comment = "Unsolicited messages.")
private val lostResponse = Model(report = review.copy(unconfirmed = true))
private val sentReadFailed = Model(reportSent = true, feedback = Feedback.SENT)
private val sent = sentReadFailed.copy(
    relationship = SafetyRelationship("1", blocking = false, muting = false, mutingNotifications = false, domainBlocking = false),
)

@Composable
private fun ReportOutcome(model: Model, confirming: Boolean = false, narrow: Boolean = true) = ScreenPreview {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val handle = if (narrow) "ira_illustrations_and_postcards@independent-artists.community.test" else "ira@art.test"
        val density = if (narrow) Density(constraints.maxWidth.toFloat() / 320, 1.6f) else LocalDensity.current
        CompositionLocalProvider(LocalDensity provides density) {
            ModerationContent(ModerationComponentPreview(model.copy(handle = handle))) {}
            // Paparazzi captures a single window. Place the production surface above its draft.
            if (confirming) MulberryTheme {
                Box(
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)).padding(16.dp),
                    contentAlignment = Alignment.Center,
                ) { ReportPrompt(handle, requireNotNull(model.report), {}, {}) }
            }
        }
    }
}

@Preview
@Composable
private fun PreviewCandidateReportConfirm() = ReportOutcome(Model(report = review), confirming = true, narrow = false)

@Preview
@Composable
private fun PreviewCandidateReportConfirmRu160() = ReportOutcome(Model(report = review), confirming = true)

@Preview
@Composable
private fun PreviewCandidateReportConfirmEn160() = ReportOutcome(Model(report = review), confirming = true)

@Preview
@Composable
private fun PreviewCandidateReportNoPostsRu160() = ReportOutcome(Model(report = withoutPosts), confirming = true)

@Preview
@Composable
private fun PreviewCandidateReportNoPostsEn160() = ReportOutcome(Model(report = withoutPosts), confirming = true)

@Preview
@Composable
private fun PreviewCandidateReportUnconfirmedRu160() = ReportOutcome(lostResponse)

@Preview
@Composable
private fun PreviewCandidateReportUnconfirmedEn160() = ReportOutcome(lostResponse)

@Preview
@Composable
private fun PreviewCandidateReportReadFailedRu160() = ReportOutcome(sentReadFailed)

@Preview
@Composable
private fun PreviewCandidateReportReadFailedEn160() = ReportOutcome(sentReadFailed)

@Preview
@Composable
private fun PreviewCandidateReportSentRu160() = ReportOutcome(sent)

@Preview
@Composable
private fun PreviewCandidateReportSentEn160() = ReportOutcome(sent)
