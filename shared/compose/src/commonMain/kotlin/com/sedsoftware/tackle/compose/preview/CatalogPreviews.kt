package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DatePicker
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.custom.LoadingDotsText
import com.sedsoftware.tackle.compose.custom.RotatingProgress
import com.sedsoftware.tackle.compose.custom.shimmerEffectBrush
import com.sedsoftware.tackle.compose.designsystem.icon.AtlasIcon
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.ui.editor.child.attachment.EditorAttachmentsContent
import com.sedsoftware.tackle.compose.ui.editor.child.attachment.content.AttachmentPreviewImageStub
import com.sedsoftware.tackle.compose.ui.editor.child.header.content.LanguageSelectorItem
import com.sedsoftware.tackle.compose.ui.editor.child.header.content.VisibilitySelectorItem
import com.sedsoftware.tackle.compose.ui.editor.child.poll.content.CustomPollDurationItem
import com.sedsoftware.tackle.compose.ui.editor.content.InputHintAccount
import com.sedsoftware.tackle.compose.ui.editor.content.InputHintEmoji
import com.sedsoftware.tackle.compose.ui.editor.content.InputHintHashTag
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.compose.ui.status.content.StatusPreviewCard
import com.sedsoftware.tackle.compose.ui.statuslist.content.StatusLoadMoreIndicator
import com.sedsoftware.tackle.compose.widget.TackleAppBarButton
import com.sedsoftware.tackle.compose.widget.TackleButton
import com.sedsoftware.tackle.compose.widget.TackleCheckbox
import com.sedsoftware.tackle.compose.widget.TackleFileProgress
import com.sedsoftware.tackle.compose.widget.TackleIconButton
import com.sedsoftware.tackle.compose.widget.TackleImageProgress
import com.sedsoftware.tackle.compose.widget.StatusCount
import com.sedsoftware.tackle.compose.widget.TackleStatusButton
import com.sedsoftware.tackle.compose.widget.TackleStatusRichText
import com.sedsoftware.tackle.compose.widget.TackleTextField
import com.sedsoftware.tackle.compose.widget.TackleToolbarButton
import com.sedsoftware.tackle.compose.widget.TackleWarningContainer
import com.sedsoftware.tackle.domain.model.PlatformFileWrapper
import com.sedsoftware.tackle.editor.attachments.EditorAttachmentsComponent
import com.sedsoftware.tackle.editor.attachments.model.AttachedFile
import com.sedsoftware.tackle.editor.model.EditorInputHintItem
import org.jetbrains.compose.ui.tooling.preview.Preview
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.editor_back
import tackle.shared.compose.generated.resources.editor_content_description_send
import tackle.shared.compose.generated.resources.editor_language
import tackle.shared.compose.generated.resources.editor_send
import tackle.shared.compose.generated.resources.editor_status_visibility_direct
import tackle.shared.compose.generated.resources.editor_status_visibility_direct_desc
import tackle.shared.compose.generated.resources.editor_status_visibility_private
import tackle.shared.compose.generated.resources.editor_status_visibility_private_desc
import tackle.shared.compose.generated.resources.editor_status_visibility_public
import tackle.shared.compose.generated.resources.editor_status_visibility_public_desc
import tackle.shared.compose.generated.resources.editor_status_visibility_unlisted
import tackle.shared.compose.generated.resources.editor_status_visibility_unlisted_desc
import tackle.shared.compose.generated.resources.status_content_description_back
import tackle.shared.compose.generated.resources.visibility_direct
import tackle.shared.compose.generated.resources.visibility_private
import tackle.shared.compose.generated.resources.visibility_public
import tackle.shared.compose.generated.resources.visibility_unlisted

@Composable
private fun CatalogColumn(content: @Composable () -> Unit) = ScreenPreview {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        content()
    }
}

@Preview
@Composable
private fun PreviewCatalogButtons() = CatalogColumn {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        TackleButton("Follow")
        TackleButton("Follow", enabled = false)
    }
    for (enabled in listOf(true, false)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TackleIconButton(Res.drawable.editor_send, enabled = enabled)
            TackleIconButton(Res.drawable.editor_send, enabled = enabled, borderWidth = 1.dp)
            TackleIconButton(Res.drawable.editor_language, additionalText = "English", enabled = enabled)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TackleAppBarButton(Res.drawable.editor_back, Res.string.status_content_description_back, enabled = enabled)
            TackleToolbarButton(Res.drawable.editor_send, Res.string.editor_content_description_send, isEnabled = enabled)
            TackleToolbarButton(Res.drawable.editor_send, Res.string.editor_content_description_send, isActive = true, isEnabled = enabled)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TackleStatusButton(AtlasIcon.STATUS_REPLY, "Reply", {}, count = StatusCount("3", "3"), enabled = enabled)
            TackleStatusButton(
                AtlasIcon.STATUS_REBLOG_ACTIVE, "Undo boost", {}, count = StatusCount("12", "12"), checked = true, enabled = enabled,
            )
            TackleStatusButton(AtlasIcon.STATUS_FAVORITE, "Add to favourites", {}, checked = false, enabled = enabled)
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        listOf(
            Icons.Default.Check, Icons.Default.Close, Icons.Default.ExpandLess, Icons.Default.ExpandMore,
            Icons.Default.OpenInNew, Icons.Default.Search, Icons.AutoMirrored.Filled.KeyboardArrowRight,
        ).forEach { Icon(it, contentDescription = null) }
    }
}

@Preview
@Composable
private fun PreviewCatalogFields() = CatalogColumn {
    TackleTextField("", {}, label = { Text("Server") })
    TackleTextField("social.example", {}, label = { Text("Server") })
    TackleTextField("https://", {}, isError = true, label = { Text("Server") })
    TackleTextField("social.example", {}, enabled = false, label = { Text("Server") })
    TackleTextField(TextFieldValue("A ride along the river.\n#Cycling"), {}, minLines = 3)
    val colors = MaterialTheme.colorScheme
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        for (multiple in listOf(false, true)) {
            for (selected in listOf(false, true)) {
                TackleCheckbox(
                    checked = selected, voted = false, expired = false, multiselect = multiple,
                    size = 24.dp, borderWidth = 1.dp,
                    backgroundColorUnchecked = Color.Transparent, backgroundColorChecked = colors.tertiary,
                    borderColorUnchecked = colors.tertiary.copy(alpha = 0.75f), borderColorChecked = colors.tertiary,
                    checkmarkColor = colors.surface,
                )
            }
        }
    }
    TackleWarningContainer { Text("Race results", Modifier.padding(16.dp)) }
    TackleStatusRichText("Thanks @alex@cycling.social for the route! #Cycling", emptyList())
}

@Preview
@Composable
private fun PreviewCatalogProgress() = CatalogColumn {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        TackleFileProgress(0.45f)
        TackleImageProgress(0.7f)
        RotatingProgress(0.3f, active = false)
    }
    LoadingDotsText("Loading")
    Box(Modifier.fillMaxWidth().height(48.dp).background(shimmerEffectBrush()))
    StatusLoadMoreIndicator()
}

@Preview
@Composable
private fun PreviewCatalogCards() = CatalogColumn {
    val photo = requireNotNull(StatusPreviewStubs.statusWithPreviewCardImage.card)
    val link = requireNotNull(StatusPreviewStubs.statusWithPreviewCardLink.card)
    val video = requireNotNull(StatusPreviewStubs.statusWithPreviewCardVideo.card)
    MulberryTheme {
        StatusPreviewCard(photo.copy(image = "", description = ""), onUrlClick = {})
        StatusPreviewCard(link.copy(description = ""), onUrlClick = {}, showImage = false)
        StatusPreviewCard(video.copy(image = "", description = "", authors = emptyList()), onUrlClick = {})
    }
}

@Preview
@Composable
private fun PreviewCatalogSuggestions() = CatalogColumn {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        InputHintAccount(EditorInputHintItem.Account("", "alex", "Alex"))
        InputHintEmoji(EditorInputHintItem.Emoji("banana", ""))
        InputHintHashTag(EditorInputHintItem.HashTag("cycling"))
    }
    LanguageSelectorItem(checked = true, default = true, language = "English", code = "en")
    LanguageSelectorItem(checked = false, default = false, language = "Deutsch", code = "de")
    VisibilitySelectorItem(
        Res.drawable.visibility_public,
        Res.string.editor_status_visibility_public,
        Res.string.editor_status_visibility_public_desc,
    )
    VisibilitySelectorItem(
        Res.drawable.visibility_unlisted,
        Res.string.editor_status_visibility_unlisted,
        Res.string.editor_status_visibility_unlisted_desc,
    )
    VisibilitySelectorItem(
        Res.drawable.visibility_private,
        Res.string.editor_status_visibility_private,
        Res.string.editor_status_visibility_private_desc,
    )
    VisibilitySelectorItem(
        Res.drawable.visibility_direct,
        Res.string.editor_status_visibility_direct,
        Res.string.editor_status_visibility_direct_desc,
    )
    CustomPollDurationItem("1 day", checked = true)
    CustomPollDurationItem("3 days", checked = false)
}

@Preview
@Composable
private fun PreviewCatalogAttachments() = CatalogColumn {
    val photo = PlatformFileWrapper("river.jpg", "jpg", "", "image/jpeg", 1048576L, "1 MB") { ByteArray(0) }
    val audio = photo.copy(name = "song.mp3", extension = "mp3", mimeType = "audio/mpeg")
    val other = photo.copy(name = "route.pdf", extension = "pdf", mimeType = "application/pdf")
    EditorAttachmentsContent(
        model = EditorAttachmentsComponent.Model(
            attachments = listOf(
                AttachedFile("1", photo, AttachedFile.Status.LOADING, 0.75f),
                AttachedFile("2", photo, AttachedFile.Status.LOADED, 1f),
                AttachedFile("3", audio, AttachedFile.Status.LOADED, 1f),
                AttachedFile("4", other, AttachedFile.Status.LOADED, 1f),
            ),
            attachmentsButtonAvailable = true,
            attachmentsContentVisible = true,
        ),
        previewImage = { AttachmentPreviewImageStub() },
    )
}

// Dialog windows are separate surfaces. Capture the same Material controls inline.
@Preview
@Composable
private fun PreviewCatalogPickers() = CatalogColumn {
    DatePicker(state = rememberDatePickerState(initialSelectedDateMillis = 1_704_067_200_000L))
    TimeInput(state = rememberTimePickerState(initialHour = 14, initialMinute = 30, is24Hour = true))
}
