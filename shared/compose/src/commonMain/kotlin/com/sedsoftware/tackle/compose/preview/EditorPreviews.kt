package com.sedsoftware.tackle.compose.preview

import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import com.sedsoftware.tackle.editor.PostSchedule
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.ui.editor.EditorContent
import com.sedsoftware.tackle.compose.ui.editor.child.attachment.content.AttachmentPreviewImageStub
import com.sedsoftware.tackle.compose.ui.editor.child.details.EditorAttachmentDetailsContent
import com.sedsoftware.tackle.compose.ui.editor.child.emoji.EditorEmojisContent
import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.domain.model.CustomEmoji
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.PlatformFileWrapper
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.editor.attachments.model.AttachedFile
import com.sedsoftware.tackle.editor.details.integration.EditorAttachmentDetailsComponentPreview
import com.sedsoftware.tackle.editor.emojis.integration.EditorEmojisComponentPreview
import com.sedsoftware.tackle.editor.integration.EditorComponentPreview
import com.sedsoftware.tackle.editor.model.EditorInputHintItem
import com.sedsoftware.tackle.editor.poll.model.PollChoiceOption
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.emoji_sample
import tackle.shared.compose.generated.resources.emoji_sample2

@Preview
@Composable
private fun PreviewPostEditor() = ScreenPreview {
    EditorContent(
        EditorComponentPreview(
            nickname = "tackle",
            domain = "mastodon.social",
            selectedLocale = AppLocale("English", "en"),
            emojisButtonAvailable = true,
            statusCharactersLeft = 500,
        )
    )
}

@Preview
@Composable
private fun PreviewCandidatePostEditorAddress() = EditorLimitPreview(remaining = 12, address = true)

@Preview
@Composable
private fun PreviewCandidatePostEditorThreshold() = EditorLimitPreview(remaining = 5)

@Preview
@Composable
private fun PreviewCandidatePostEditorExact() = EditorLimitPreview(remaining = 0)

@Preview
@Composable
private fun PreviewCandidatePostEditorUnknown() = EditorLimitPreview(remaining = null)

@Preview
@Composable
private fun PreviewCandidatePostEditorRu160() = EditorLimitPreview(remaining = -1, narrow = true, russian = true)

@Preview
@Composable
private fun PreviewCandidatePostEditorEn160() = EditorLimitPreview(remaining = -1, narrow = true)

@Composable
private fun EditorLimitPreview(
    remaining: Int?,
    address: Boolean = false,
    narrow: Boolean = false,
    russian: Boolean = false,
) = ScreenPreview {
    val draft = if (russian) "Встречаемся в парке у старого моста." else "Meet us at the old bridge in the park."
    val component = EditorComponentPreview(
        nickname = "mira_photography_and_travel",
        domain = "social.community.photographers.example",
        selectedLocale = if (russian) AppLocale("Русский", "ru") else AppLocale("English", "en"),
        localePickerAvailable = true,
        emojisButtonAvailable = true,
        statusText = draft,
        statusCharactersLimit = remaining?.let { draft.length + it } ?: -1,
        statusCharactersLeft = remaining ?: -1,
        sendButtonAvailable = remaining != null && remaining >= 0,
    )
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = if (narrow) Density(constraints.maxWidth.toFloat() / 320, 1.6f) else LocalDensity.current
        CompositionLocalProvider(LocalDensity provides density) {
            EditorContent(
                component,
                // Available height of a 640 dp screen above a 224 dp keyboard.
                modifier = if (narrow) Modifier.height(416.dp) else Modifier,
                addressInitiallyOpen = address,
            )
        }
    }
}

@Preview
@Composable
private fun PreviewPostEditorUploadingVideo() = PostEditorVideoPreview(AttachedFile.Status.LOADING, progress = 0.42f)

@Preview
@Composable
private fun PreviewPostEditorUploadFailed() = PostEditorVideoPreview(AttachedFile.Status.ERROR, progress = 0.42f)

@Preview
@Composable
private fun PreviewPostEditorProcessingVideo() = PostEditorVideoPreview(AttachedFile.Status.LOADING, progress = 1f)

@Preview
@Composable
private fun PreviewPostEditorSendingMedia() = PostEditorVideoPreview(AttachedFile.Status.LOADED, progress = 1f)

@Composable
private fun PostEditorVideoPreview(status: AttachedFile.Status, progress: Float) = ScreenPreview {
    val sending = status == AttachedFile.Status.LOADED
    val video = PlatformFileWrapper("sunset.mp4", "mp4", "", "video/mp4", 2097152L, "2 MB") { ByteArray(0) }
    val uploaded = if (sending) {
        MediaAttachment("video", MediaAttachmentType.VIDEO, "https://example.org/sunset.mp4", "", "", "", "", null)
    } else {
        null
    }
    EditorContent(
        EditorComponentPreview(
            nickname = "tackle",
            domain = "mastodon.social",
            selectedLocale = AppLocale("English", "en"),
            emojisButtonAvailable = true,
            statusText = "Sunset at the lake",
            sendingActive = sending,
            statusCharactersLeft = 482,
            attachments = listOf(AttachedFile("video", video, status, uploadProgress = progress, serverCopy = uploaded)),
            attachmentsContentVisible = true,
            attachmentsButtonAvailable = false,
            pollButtonAvailable = false,
            sendButtonAvailable = false,
        )
    )
}

@Preview
@Composable
private fun PreviewPostEditorScheduled() = ScreenPreview {
    EditorContent(
        EditorComponentPreview(
            nickname = "tackle",
            domain = "mastodon.social",
            selectedLocale = AppLocale("English", "en"),
            emojisButtonAvailable = true,
            statusText = "Morning walk #nat",
            statusCharactersLeft = 483,
            schedule = PostSchedule(Instant.parse("2030-08-30T09:34:00Z"), TimeZone.of("UTC+03:00")),
            suggestions = listOf(EditorInputHintItem.HashTag("nature"), EditorInputHintItem.HashTag("naturephotography")),
        )
    )
}

@Preview
@Composable
private fun PreviewPostEditorReply() = ScreenPreview {
    EditorContent(
        EditorComponentPreview(
            nickname = "tackle",
            domain = "mastodon.social",
            selectedLocale = AppLocale("English", "en"),
            emojisButtonAvailable = true,
            replyAuthor = "alex@example.org",
            statusText = "@alex@example.org @jo ",
            statusVisibility = StatusVisibility.PRIVATE,
            statusCharactersLeft = 490,
        )
    )
}

@Preview
@Composable
private fun PreviewPostEditorPoll() = ScreenPreview {
    EditorContent(
        EditorComponentPreview(
            nickname = "tackle",
            domain = "mastodon.social",
            selectedLocale = AppLocale("English", "en"),
            statusText = "Which timeline do you read first?",
            statusCharactersLeft = 467,
            pollContentVisible = true,
            insertionAvailable = true,
            pollOptions = listOf(PollChoiceOption("1", "Home"), PollChoiceOption("2", "Local")),
        )
    )
}

@Preview
@Composable
private fun PreviewPostEditorUnfinishedPoll() = ScreenPreview {
    EditorContent(
        EditorComponentPreview(
            nickname = "tackle",
            domain = "mastodon.social",
            selectedLocale = AppLocale("English", "en"),
            statusCharactersLeft = 500,
            warningContentVisible = true,
            pollContentVisible = true,
            insertionAvailable = true,
            pollOptions = listOf(PollChoiceOption("1", "Home"), PollChoiceOption("2", "")),
        )
    )
}

@Preview
@Composable
private fun PreviewAttachmentDetails() = ScreenPreview {
    EditorAttachmentDetailsContent(
        EditorAttachmentDetailsComponentPreview(description = "A view of the landscape", focus = 0.25f to 0.5f),
        previewImage = { AttachmentPreviewImageStub() },
    )
}

@Preview
@Composable
private fun PreviewEmojiPickerSheet() = EmojiPanelPreview()

@Preview
@Composable
private fun PreviewCandidateEmojiPanelRu160() = EmojiPanelPreview(narrow = true, longCategory = true)

@Preview
@Composable
private fun PreviewCandidateEmojiSearchEn160() = EmojiPanelPreview(narrow = true, query = ":cat:")

@Preview
@Composable
private fun PreviewCandidateEmojiEmptyRu160() = EmojiPanelPreview(narrow = true, empty = true)

@Composable
private fun EmojiPanelPreview(
    narrow: Boolean = false,
    longCategory: Boolean = false,
    query: String? = null,
    empty: Boolean = false,
) = ScreenPreview {
    val title = if (longCategory) "Реакции участников нашего сообщества любителей походов и горных маршрутов" else "Greetings"
    val component = EditorEmojisComponentPreview(
        emojis = if (empty) emptyList() else buildList {
            add(CustomEmoji("wave", "wave", "", true, title))
            add(CustomEmoji("hello", "hello", "", true, title))
            add(CustomEmoji("cat_wave", "wave", "", true, title))
            add(CustomEmoji("cat_smile", "hello", "", true, "Faces"))
            add(CustomEmoji("smile", "smile", "", true, "Faces"))
            add(CustomEmoji("cat", "wave", "", true, ""))
        },
    )
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = if (narrow) Density(constraints.maxWidth.toFloat() / 320, 1.6f) else LocalDensity.current
        CompositionLocalProvider(LocalDensity provides density) {
            MulberryTheme {
                EditorEmojisContent(
                    emojis = component.model.value.emojis,
                    onClick = component::onEmojiClick,
                    modifier = Modifier.height(224.dp),
                    query = query,
                    painter = { painterResource(if (it == "hello") Res.drawable.emoji_sample2 else Res.drawable.emoji_sample) },
                )
            }
        }
    }
}

@Preview
@Composable
private fun PreviewAttachmentDetailsLoadFailed() = ScreenPreview {
    EditorAttachmentDetailsContent(EditorAttachmentDetailsComponentPreview(loadFailed = true))
}

@Preview
@Composable
private fun PreviewAttachmentDetailsVideoWithoutPreview() = ScreenPreview {
    EditorAttachmentDetailsContent(
        EditorAttachmentDetailsComponentPreview(
            type = MediaAttachmentType.VIDEO,
            url = "",
            description = "A small boat crosses the lake at sunset.",
        )
    )
}
