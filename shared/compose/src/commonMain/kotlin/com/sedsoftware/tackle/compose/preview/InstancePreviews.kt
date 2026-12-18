package com.sedsoftware.tackle.compose.preview

import androidx.compose.runtime.Composable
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
