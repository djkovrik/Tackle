package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.sedsoftware.tackle.compose.ui.instance.InstanceContent
import com.sedsoftware.tackle.domain.model.Announcement
import com.sedsoftware.tackle.domain.model.AnnouncementReaction
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.InstanceDocument
import com.sedsoftware.tackle.domain.model.Rule
import com.sedsoftware.tackle.instance.InstanceComponent.Failure
import com.sedsoftware.tackle.instance.InstanceComponent.Model
import com.sedsoftware.tackle.instance.InstanceComponent.Section
import com.sedsoftware.tackle.instance.integration.InstanceComponentPreview
import org.jetbrains.compose.ui.tooling.preview.Preview

private val overview = Model(
    info = Instance(
        title = "The Reading Room",
        domain = "books.example",
        description = "An independent community for readers, writers and librarians.",
        rules = listOf(
            Rule("1", "Be kind to other readers.", "Discuss the book, not the person."),
            Rule("2", "Use content warnings for spoilers.", ""),
        ),
    ),
    documents = mapOf(
        InstanceDocument.EXTENDED_DESCRIPTION to "<p>Run by volunteers since 2019.</p>",
        InstanceDocument.PRIVACY_POLICY to "<p>We keep only essential data.</p>",
        InstanceDocument.TERMS_OF_SERVICE to "<p>Please follow the server rules.</p>",
    ),
)

private val notices = Model(
    announcements = listOf(
        Announcement(
            id = "1",
            content = "<p>The library catalogue is back online. Thanks for your patience!</p>",
            read = false,
            reactions = listOf(AnnouncementReaction("👍", 12, true), AnnouncementReaction("🎉", 5, false)),
        ),
        Announcement(
            id = "2",
            content = "<p>Join us on Friday for a discussion of the new reading list.</p>",
            read = true,
            reactions = emptyList(),
        ),
    ),
)

@Preview
@Composable
private fun PreviewInstance() = ScreenPreview {
    InstanceContent(InstanceComponentPreview(overview))
}

@Preview
@Composable
private fun PreviewInstanceDocumentsUnavailable() = ScreenPreview {
    val model = overview.copy(
        info = overview.info.copy(config = Instance.Config(aboutUrl = "https://books.example/about")),
        documents = emptyMap(),
        errors = mapOf(Section.PRIVACY_POLICY to Failure.RATE_LIMITED),
    )
    InstanceContent(InstanceComponentPreview(model))
}

@Preview
@Composable
private fun PreviewInstanceAnnouncements() = ScreenPreview {
    InstanceContent(InstanceComponentPreview(notices), announcementsInitially = true)
}

@Preview
@Composable
private fun PreviewInstanceWriteError() = ScreenPreview {
    val model = notices.copy(failedId = "1", errors = mapOf(Section.ANNOUNCEMENTS to Failure.TEMPORARY))
    InstanceContent(InstanceComponentPreview(model), announcementsInitially = true)
}

@Preview
@Composable
private fun PreviewInstanceReloadError() = ScreenPreview {
    val model = notices.copy(errors = mapOf(Section.ANNOUNCEMENTS to Failure.TEMPORARY))
    InstanceContent(InstanceComponentPreview(model), announcementsInitially = true)
}

private const val OVERVIEW_WIDTH = 320f
private const val OVERVIEW_SCALE = 1.6f
private const val SHORT_RULES = 3

private val fourRules = overview.copy(
    info = overview.info.copy(
        rules = overview.info.rules + listOf(
            Rule("3", "Credit the author.", "Link to the original review."),
            Rule("4", "Avoid advertising.", ""),
        ),
    ),
)

@Preview
@Composable
private fun PreviewCandidateInstanceFourRules() = ScreenPreview {
    InstanceContent(InstanceComponentPreview(fourRules))
}

@Preview
@Composable
private fun PreviewCandidateInstanceThreeRules() = ScreenPreview {
    val info = fourRules.info.copy(rules = fourRules.info.rules.take(SHORT_RULES))
    InstanceContent(InstanceComponentPreview(fourRules.copy(info = info)))
}

@Preview
@Composable
private fun PreviewCandidateInstanceDocumentsOpen() = ScreenPreview {
    val info = Instance(config = Instance.Config(privacyPolicyUrl = "https://books.example:8443/privacy"))
    InstanceContent(
        InstanceComponentPreview(overview.copy(info = info)),
        expandedInitially = setOf(InstanceDocument.EXTENDED_DESCRIPTION, InstanceDocument.PRIVACY_POLICY),
    )
}

@Preview
@Composable
private fun PreviewCandidateInstanceReadErrors() = ScreenPreview {
    val model = Model(
        info = Instance(domain = "books.example"),
        errors = mapOf(
            Section.EXTENDED_DESCRIPTION to Failure.TEMPORARY,
            Section.PRIVACY_POLICY to Failure.UNAUTHORIZED,
            Section.TERMS_OF_SERVICE to Failure.RATE_LIMITED,
        ),
    )
    InstanceContent(InstanceComponentPreview(model))
}

@Composable
private fun NarrowOverview() = ScreenPreview {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = Density(constraints.maxWidth.toFloat() / OVERVIEW_WIDTH, OVERVIEW_SCALE)
        CompositionLocalProvider(LocalDensity provides density) {
            val info = Instance(domain = "books.example", config = Instance.Config(aboutUrl = "https://books.example/about"))
            InstanceContent(InstanceComponentPreview(Model(info = info)))
        }
    }
}

@Preview
@Composable
private fun PreviewCandidateInstanceRu160() = NarrowOverview()

@Preview
@Composable
private fun PreviewCandidateInstanceEn160() = NarrowOverview()

private val customNotice = notices.announcements.first().copy(
    reactions = listOf(AnnouncementReaction("reading_club", 12, true), AnnouncementReaction("❤️", 7, false)),
)

@Composable
private fun AnnouncementScene(model: Model) = ScreenPreview {
    InstanceContent(InstanceComponentPreview(model), announcementsInitially = true)
}

@Preview
@Composable
private fun PreviewCandidateAnnouncementsEmpty() = AnnouncementScene(Model())

@Preview
@Composable
private fun PreviewCandidateAnnouncementsLoadError() = AnnouncementScene(Model(errors = mapOf(Section.ANNOUNCEMENTS to Failure.TEMPORARY)))

@Preview
@Composable
private fun PreviewCandidateAnnouncementsDisabled() = AnnouncementScene(
    Model(announcements = listOf(customNotice.copy(reactionsAllowed = false))),
)

@Preview
@Composable
private fun PreviewCandidateAnnouncementsLong() = AnnouncementScene(
    Model(announcements = listOf(customNotice.copy(content = customNotice.content.repeat(8)))),
)

@Composable
private fun NarrowAnnouncements(message: String) = ScreenPreview {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = Density(constraints.maxWidth.toFloat() / OVERVIEW_WIDTH, OVERVIEW_SCALE)
        CompositionLocalProvider(LocalDensity provides density) {
            val model = Model(announcements = listOf(customNotice.copy(content = message)))
            InstanceContent(InstanceComponentPreview(model), announcementsInitially = true)
        }
    }
}

@Preview
@Composable
private fun PreviewCandidateAnnouncementsRu160() = NarrowAnnouncements("Каталог библиотеки снова доступен.")

@Preview
@Composable
private fun PreviewCandidateAnnouncementsEn160() = NarrowAnnouncements("The library catalogue is back online.")
