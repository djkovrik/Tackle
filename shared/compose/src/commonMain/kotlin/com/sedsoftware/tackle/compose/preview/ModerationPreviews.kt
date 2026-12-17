package com.sedsoftware.tackle.compose.preview

import androidx.compose.runtime.Composable
import com.sedsoftware.tackle.compose.ui.safety.ModerationContent
import com.sedsoftware.tackle.domain.model.Rule
import com.sedsoftware.tackle.domain.model.SafetyRelationship
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Entry
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Model
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Reason
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Report
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Section
import com.sedsoftware.tackle.profile.safety.integration.ModerationComponentPreview
import org.jetbrains.compose.ui.tooling.preview.Preview

private val moderated = Model(
    handle = "laura@social.example.org",
    relationship = SafetyRelationship("1", blocking = false, muting = true, mutingNotifications = true, domainBlocking = false),
)

@Preview
@Composable
private fun PreviewSafetyAccount() = ScreenPreview {
    ModerationContent(ModerationComponentPreview(moderated)) {}
}

@Preview
@Composable
private fun PreviewSafetyReport() = ScreenPreview {
    val report = Report(
        reason = Reason.VIOLATION,
        rules = listOf(Rule("1", "Respect other members", ""), Rule("2", "No harassment", "")),
        ruleIds = setOf("2"),
        posts = listOf(Entry("3", "14.04.2026 18:20\nAnother unsolicited message")),
        postIds = setOf("2", "3"),
        initialPostId = "2",
    )
    ModerationContent(ModerationComponentPreview(moderated.copy(report = report))) {}
}

@Preview
@Composable
private fun PreviewSafetyLists() = ScreenPreview {
    val entries = listOf("social.example.org", "forum.example.net").map { Entry(it, it) }
    ModerationContent(ModerationComponentPreview(Model(section = Section.DOMAINS, entries = entries, hasMore = true))) {}
}
