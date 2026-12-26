package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.ui.editor.EditorContent
import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.PlatformFileWrapper
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.editor.attachments.model.AttachedFile
import com.sedsoftware.tackle.editor.integration.EditorComponentPreview
import org.jetbrains.compose.ui.tooling.preview.Preview

private const val DIRECT_WIDTH = 320
private const val DIRECT_SCALE = 1.6f
private const val REMOTE_DOMAIN = "@community.northern-coast.example"

private enum class DirectDraft { EMPTY, GROUP, EXPANDED, INVALID, REMOVED, KEYBOARD }

private val harbourAudio = AttachedFile(
    id = "harbour",
    file = PlatformFileWrapper("harbour.mp3", "mp3", "", "audio/mpeg", 1024L, "1 KB") { ByteArray(0) },
    status = AttachedFile.Status.LOADED,
    uploadProgress = 1f,
    serverCopy = MediaAttachment("audio", MediaAttachmentType.AUDIO, "", "", "", "Waves, recorded by @jo", "", null),
)

@Composable
private fun DirectMessagePreview(
    draft: DirectDraft,
    russian: Boolean = false,
    narrow: Boolean = true,
) = ScreenPreview {
    val group = draft == DirectDraft.GROUP || draft == DirectDraft.EXPANDED
    val removed = draft == DirectDraft.REMOVED
    val text = when (draft) {
        DirectDraft.EMPTY, DirectDraft.REMOVED -> ""
        DirectDraft.GROUP, DirectDraft.EXPANDED -> {
            val question = if (russian) "В десять у маяка, @misha?" else "At the lighthouse at ten, @misha?"
            "@alexandra_photography$REMOTE_DOMAIN @misha\n$question"
        }
        DirectDraft.INVALID -> "anya@sea.example https://sea.example/@jo"
        DirectDraft.KEYBOARD -> if (russian) "@anya В десять?" else "@anya At ten?"
    }
    val warning = when {
        !removed -> ""
        russian -> "Громкий звук"
        else -> "Loud noise"
    }
    // The profile URL is exactly 23 characters. Only the remote mention has a discounted domain.
    val count = text.length + warning.length - if (group) REMOTE_DOMAIN.length else 0
    val editor = EditorComponentPreview(
        direct = true,
        nickname = "maria",
        domain = "city.example",
        selectedLocale = if (russian) AppLocale("Русский", "ru") else AppLocale("English", "en"),
        localePickerAvailable = true,
        emojisButtonAvailable = true,
        statusText = text,
        statusCharactersLeft = 500 - count,
        warningText = warning,
        warningContentVisible = removed,
        attachments = if (removed) listOf(harbourAudio) else emptyList(),
        attachmentsContentVisible = removed,
        attachmentsButtonAvailable = !removed,
        pollButtonAvailable = !removed,
    )
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = if (narrow) Density(constraints.maxWidth.toFloat() / DIRECT_WIDTH, DIRECT_SCALE) else LocalDensity.current
        CompositionLocalProvider(LocalDensity provides density) {
            EditorContent(
                component = editor,
                // A 640 dp viewport with 224 dp reserved for the keyboard.
                modifier = if (draft == DirectDraft.KEYBOARD) Modifier.height(416.dp) else Modifier,
                recipientsInitiallyOpen = draft == DirectDraft.EXPANDED,
            )
        }
    }
}

@Preview
@Composable
private fun PreviewCandidateDirectMessageEmptyRu160() = DirectMessagePreview(DirectDraft.EMPTY, russian = true)

@Preview
@Composable
private fun PreviewCandidateDirectMessageEmptyEn160() = DirectMessagePreview(DirectDraft.EMPTY)

@Preview
@Composable
private fun PreviewCandidateDirectMessageGroupRu160() = DirectMessagePreview(DirectDraft.GROUP, russian = true)

@Preview
@Composable
private fun PreviewCandidateDirectMessageGroupEn160() = DirectMessagePreview(DirectDraft.GROUP)

@Preview
@Composable
private fun PreviewCandidateDirectMessageExpandedRu160() = DirectMessagePreview(DirectDraft.EXPANDED, russian = true)

@Preview
@Composable
private fun PreviewCandidateDirectMessageExpandedEn160() = DirectMessagePreview(DirectDraft.EXPANDED)

@Preview
@Composable
private fun PreviewCandidateDirectMessageInvalidRu160() = DirectMessagePreview(DirectDraft.INVALID, russian = true)

@Preview
@Composable
private fun PreviewCandidateDirectMessageInvalidEn160() = DirectMessagePreview(DirectDraft.INVALID)

@Preview
@Composable
private fun PreviewCandidateDirectMessageRemovedRu160() = DirectMessagePreview(DirectDraft.REMOVED, russian = true)

@Preview
@Composable
private fun PreviewCandidateDirectMessageRemovedEn160() = DirectMessagePreview(DirectDraft.REMOVED)

@Preview
@Composable
private fun PreviewCandidateDirectMessageKeyboardRu160() = DirectMessagePreview(DirectDraft.KEYBOARD, russian = true)

@Preview
@Composable
private fun PreviewCandidateDirectMessageKeyboardEn160() = DirectMessagePreview(DirectDraft.KEYBOARD)

@Preview
@Composable
private fun PreviewCandidateDirectMessageExpanded() = DirectMessagePreview(DirectDraft.EXPANDED, narrow = false)

@Preview
@Composable
private fun PreviewCandidateDirectMessageRemoved() = DirectMessagePreview(DirectDraft.REMOVED, narrow = false)
