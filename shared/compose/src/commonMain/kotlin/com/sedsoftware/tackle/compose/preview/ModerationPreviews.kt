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
import com.sedsoftware.tackle.compose.ui.safety.ModerationPrompt
import com.sedsoftware.tackle.domain.model.Rule
import com.sedsoftware.tackle.domain.model.SafetyRelationship
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Action
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Confirmation
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Entry
import com.sedsoftware.tackle.profile.safety.ModerationComponent.Feedback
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

private const val LongDomain = "photography.community.northern-regions.example"
private const val LongAccount = "northern_lights_archive@$LongDomain"
private val muted = Model(
    entries = listOf(Entry("01", "@ira@art.test"), Entry("7", "@$LongAccount")),
)
private val postsOnly = moderated.copy(relationship = moderated.relationship?.copy(mutingNotifications = false))
private val bothBlocked = moderated.copy(
    handle = LongAccount,
    relationship = moderated.relationship?.copy(muting = false, mutingNotifications = false, blocking = true, domainBlocking = true),
)

@Composable
private fun RestrictionsPreview(model: Model, prompt: Confirmation? = null) = ScreenPreview {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val narrow = Density(constraints.maxWidth.toFloat() / 320, 1.6f)
        CompositionLocalProvider(LocalDensity provides narrow) {
            ModerationContent(ModerationComponentPreview(model)) {}
            // Paparazzi captures the current window. Render the production dialog body over its source.
            if (prompt != null) MulberryTheme {
                Box(
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)).padding(16.dp),
                    contentAlignment = Alignment.Center,
                ) { ModerationPrompt(prompt, {}, {}) }
            }
        }
    }
}

@Preview
@Composable
private fun PreviewCandidateSafetyLocal() = ScreenPreview {
    ModerationContent(ModerationComponentPreview(postsOnly.copy(handle = "ira"))) {}
}

@Preview
@Composable
private fun PreviewCandidateSafetyEmpty() = ScreenPreview {
    ModerationContent(ModerationComponentPreview(Model(section = Section.BLOCKED))) {}
}

@Preview
@Composable
private fun PreviewCandidateSafetyMutedRu160() =
    RestrictionsPreview(muted)

@Preview
@Composable
private fun PreviewCandidateSafetyMutedEn160() =
    RestrictionsPreview(muted)

@Preview
@Composable
private fun PreviewCandidateSafetyPageRetryRu160() =
    RestrictionsPreview(muted.copy(hasMore = true, feedback = Feedback.LOAD_FAILED))

@Preview
@Composable
private fun PreviewCandidateSafetyPageRetryEn160() =
    RestrictionsPreview(muted.copy(hasMore = true, feedback = Feedback.LOAD_FAILED))

@Preview
@Composable
private fun PreviewCandidateSafetyLoadErrorRu160() =
    RestrictionsPreview(Model(feedback = Feedback.LOAD_FAILED))

@Preview
@Composable
private fun PreviewCandidateSafetyLoadErrorEn160() =
    RestrictionsPreview(Model(feedback = Feedback.LOAD_FAILED))

@Preview
@Composable
private fun PreviewCandidateSafetyUnknownRu160() =
    RestrictionsPreview(moderated.copy(relationship = null, feedback = Feedback.LOAD_FAILED))

@Preview
@Composable
private fun PreviewCandidateSafetyUnknownEn160() =
    RestrictionsPreview(moderated.copy(relationship = null, feedback = Feedback.LOAD_FAILED))

@Preview
@Composable
private fun PreviewCandidateSafetyBlockedRu160() =
    RestrictionsPreview(bothBlocked)

@Preview
@Composable
private fun PreviewCandidateSafetyBlockedEn160() =
    RestrictionsPreview(bothBlocked)

@Preview
@Composable
private fun PreviewCandidateSafetyBlockAccountRu160() =
    RestrictionsPreview(postsOnly, Confirmation(Action.BLOCK, "@${postsOnly.handle}"))

@Preview
@Composable
private fun PreviewCandidateSafetyBlockAccountEn160() =
    RestrictionsPreview(postsOnly, Confirmation(Action.BLOCK, "@${postsOnly.handle}"))

@Preview
@Composable
private fun PreviewCandidateSafetyBlockDomainRu160() =
    RestrictionsPreview(moderated.copy(handle = LongAccount), Confirmation(Action.BLOCK_DOMAIN, LongDomain))

@Preview
@Composable
private fun PreviewCandidateSafetyBlockDomainEn160() =
    RestrictionsPreview(moderated.copy(handle = LongAccount), Confirmation(Action.BLOCK_DOMAIN, LongDomain))

@Preview
@Composable
private fun PreviewCandidateSafetyUnmuteRu160() =
    RestrictionsPreview(muted, Confirmation(Action.UNMUTE, "@$LongAccount"))

@Preview
@Composable
private fun PreviewCandidateSafetyUnmuteEn160() =
    RestrictionsPreview(muted, Confirmation(Action.UNMUTE, "@$LongAccount"))

@Preview
@Composable
private fun PreviewCandidateSafetyCheckRu160() =
    RestrictionsPreview(muted.copy(uncertain = Confirmation(Action.UNMUTE, "@$LongAccount", muted.entries.last())))

@Preview
@Composable
private fun PreviewCandidateSafetyCheckEn160() =
    RestrictionsPreview(muted.copy(uncertain = Confirmation(Action.UNMUTE, "@$LongAccount", muted.entries.last())))
