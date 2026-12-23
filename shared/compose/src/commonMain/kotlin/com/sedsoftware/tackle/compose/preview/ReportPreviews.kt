package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.sedsoftware.tackle.compose.ui.safety.ModerationEvents
import com.sedsoftware.tackle.compose.ui.safety.ReportScreen
import com.sedsoftware.tackle.domain.model.Rule
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Entry
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Feedback
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Model
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Reason
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Report
import com.sedsoftware.tackle.profile.safety.integration.ModerationComponentPreview
import org.jetbrains.compose.ui.tooling.preview.Preview

private const val Original = "117580673841972106"
private val fromPost = Report(initialPostId = Original, postIds = setOf(Original))
private val examples = listOf(
    Entry("073", "14.04.2026 18:20\nNew prints are available in the shop.\nSend a direct message for details.\nOrders close on Friday."),
    Entry("74", "13.04.2026 09:30\nContent warning · Flashing lights"),
)
private val attached = fromPost.copy(postsOpen = true, posts = examples)
private val selected = attached.copy(
    posts = examples + Entry(Original, "15.04.2026 12:00\nAn unsolicited message"),
    postIds = setOf(Original, "073"),
)

@Composable
private fun ReportPreview(draft: Report, narrow: Boolean = false, failed: Boolean = false) = ScreenPreview {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = if (narrow) Density(constraints.maxWidth.toFloat() / 320, 1.6f) else LocalDensity.current
        CompositionLocalProvider(LocalDensity provides density) {
            val model = Model(
                handle = if (narrow) "alexander.long.name@community.federated.example" else "ira@art.test",
                report = draft,
                hasMore = failed || draft.posts.isNotEmpty(),
                feedback = Feedback.LOAD_FAILED.takeIf { failed },
            )
            val component = ModerationComponentPreview(model)
            ReportScreen(ModerationEvents(component, model), draft, firstItem = if (draft.postsOpen) 1 else 0)
        }
    }
}

@Preview
@Composable
private fun PreviewCandidateReportProfile() = ReportPreview(Report(rules = listOf(Rule("1", "No spam", ""))))

@Preview
@Composable
private fun PreviewCandidateReportFromPost() = ReportPreview(fromPost)

@Preview
@Composable
private fun PreviewCandidateReportExpanded() = ReportPreview(selected.copy(expanded = setOf("073"), reason = Reason.SPAM))

@Preview
@Composable
private fun PreviewCandidateReportRemoved() = ReportPreview(selected.copy(postIds = setOf("073")))

@Preview
@Composable
private fun PreviewCandidateReportNoOthers() = ReportPreview(fromPost.copy(postsOpen = true))

@Preview
@Composable
private fun PreviewCandidateReportFormRu160() =
    ReportPreview(fromPost, narrow = true)

@Preview
@Composable
private fun PreviewCandidateReportFormEn160() =
    ReportPreview(fromPost, narrow = true)

@Preview
@Composable
private fun PreviewCandidateReportEvidenceRu160() =
    ReportPreview(attached, narrow = true)

@Preview
@Composable
private fun PreviewCandidateReportEvidenceEn160() =
    ReportPreview(attached, narrow = true)

@Preview
@Composable
private fun PreviewCandidateReportOpenRu160() =
    ReportPreview(selected.copy(expanded = setOf("073")), narrow = true)

@Preview
@Composable
private fun PreviewCandidateReportOpenEn160() =
    ReportPreview(selected.copy(expanded = setOf("073")), narrow = true)

@Preview
@Composable
private fun PreviewCandidateReportEmptyRu160() =
    ReportPreview(Report(postsOpen = true), narrow = true)

@Preview
@Composable
private fun PreviewCandidateReportEmptyEn160() =
    ReportPreview(Report(postsOpen = true), narrow = true)

@Preview
@Composable
private fun PreviewCandidateReportRetryRu160() =
    ReportPreview(Report(postsOpen = true, posts = examples.takeLast(1), postIds = setOf("74")), narrow = true, failed = true)

@Preview
@Composable
private fun PreviewCandidateReportRetryEn160() =
    ReportPreview(Report(postsOpen = true, posts = examples.takeLast(1), postIds = setOf("74")), narrow = true, failed = true)
