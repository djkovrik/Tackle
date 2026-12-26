package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.sedsoftware.tackle.compose.designsystem.control.MenuHandle
import com.sedsoftware.tackle.compose.designsystem.control.MenuPresentation
import com.sedsoftware.tackle.compose.designsystem.control.MenuRows
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.ui.reactions.AccountProfileContent
import com.sedsoftware.tackle.compose.ui.reactions.sectionCommands
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.domain.model.type.ProfileSection
import com.sedsoftware.tackle.domain.model.type.ProfileSection.MEDIA
import com.sedsoftware.tackle.domain.model.type.ProfileSection.PINNED
import com.sedsoftware.tackle.domain.model.type.ProfileSection.POSTS
import com.sedsoftware.tackle.domain.model.type.ProfileSection.REPLIES
import com.sedsoftware.tackle.domain.model.type.Timeline
import com.sedsoftware.tackle.root.AccountProfileComponent
import com.sedsoftware.tackle.root.integration.AccountProfileComponentPreview
import com.sedsoftware.tackle.statuslist.integration.StatusListComponentPreview
import org.jetbrains.compose.ui.tooling.preview.Preview

@Preview
@Composable
private fun PreviewCandidateSectionsPosts() = SectionSample(POSTS)

@Preview
@Composable
private fun PreviewCandidateSectionsReplies() = SectionSample(REPLIES)

@Preview
@Composable
private fun PreviewCandidateSectionsMedia() = SectionSample(MEDIA)

@Preview
@Composable
private fun PreviewCandidateSectionsPinned() = SectionSample(PINNED)

@Preview
@Composable
private fun PreviewCandidateSectionsMediaLoading() = SectionSample(MEDIA, loading = true)

@Preview
@Composable
private fun PreviewCandidateSectionsPinnedEmpty() = SectionSample(PINNED, empty = true)

@Preview
@Composable
private fun PreviewCandidateSectionsPinnedError() = SectionSample(PINNED, failed = true)

@Preview
@Composable
private fun PreviewCandidateSectionsRepliesRu160() = SectionSample(REPLIES, narrow = true, ru = true)

@Preview
@Composable
private fun PreviewCandidateSectionsRepliesEn160() = SectionSample(REPLIES, narrow = true)

@Preview
@Composable
private fun PreviewCandidateSectionsErrorRu160() = SectionSample(PINNED, failed = true, narrow = true, ru = true)

@Preview
@Composable
private fun PreviewCandidateSectionsErrorEn160() = SectionSample(PINNED, failed = true, narrow = true)

@Preview
@Composable
private fun PreviewCandidateSectionsMenuRu160() = SectionSheet()

@Preview
@Composable
private fun PreviewCandidateSectionsMenuEn160() = SectionSheet()

@Composable
private fun SectionSheet() = SheetPreview {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        CompositionLocalProvider(LocalDensity provides Density(constraints.maxWidth.toFloat() / NARROW_WIDTH, LARGE_FONT)) {
            MulberryTheme {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    MenuHandle()
                    val commands = sectionCommands(true, REPLIES) {}
                    MenuRows(commands[1].label, listOf(commands), MenuPresentation.Sheet, {}, {}, focusFirst = false)
                }
            }
        }
    }
}

@Composable
private fun SectionSample(
    section: ProfileSection,
    loading: Boolean = false,
    empty: Boolean = false,
    failed: Boolean = false,
    narrow: Boolean = false,
    ru: Boolean = false,
) = ScreenPreview {
    val account = readers.first().copy(headerStatic = "", header = "", displayName = if (ru) "Алекс" else "Alex")
    val sample = if (section == MEDIA) StatusPreviewStubs.statusWithImageAttachments else StatusPreviewStubs.status
    val message = if (ru) "Встречаемся у старого моста в девять." else "Meet at the old bridge at nine."
    val post = sample.copy(
        account = account, content = message, contentAsPlainText = message, pinned = section == PINNED,
        inReplyToId = if (section == REPLIES) "44" else "",
        inReplyToAccountId = if (section == REPLIES) "7" else "",
        mediaAttachments = sample.mediaAttachments.take(1).map { it.copy(url = "", previewUrl = "", description = "Bridge") },
    )
    val feed = StatusListComponentPreview(
        statuses = if (loading || empty || failed) emptyList() else listOf(post),
        timeline = Timeline.Account(account.id, section), emptyPlaceholderVisible = empty, failed = failed,
        initialProgressVisible = loading,
    )
    val model = AccountProfileComponent.Model(
        account = account, loading = false, feed = feed, section = section,
        postsMode = if (section == POSTS) POSTS else REPLIES, selection = if (section == POSTS) 0 else 1,
    )
    BoxWithConstraints {
        val density = if (narrow) Density(constraints.maxWidth.toFloat() / 320, 1.6f) else LocalDensity.current
        CompositionLocalProvider(LocalDensity provides density) {
            AccountProfileContent(AccountProfileComponentPreview(model))
        }
    }
}

private const val NARROW_WIDTH = 320
private const val LARGE_FONT = 1.6f
