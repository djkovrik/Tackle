package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.sedsoftware.tackle.compose.ui.editor.EditorContent
import com.sedsoftware.tackle.compose.ui.inbox.InboxContent
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.domain.model.Conversation
import com.sedsoftware.tackle.domain.model.Filter
import com.sedsoftware.tackle.domain.model.FilterResult
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.editor.integration.EditorComponentPreview
import com.sedsoftware.tackle.editor.model.EditorInputHintItem
import com.sedsoftware.tackle.inbox.InboxComponent.Model
import com.sedsoftware.tackle.inbox.integration.InboxComponentPreview
import org.jetbrains.compose.ui.tooling.preview.Preview

private const val INBOX_WIDTH = 320
private const val INBOX_SCALE = 1.6f

private val directPost = StatusPreviewStubs.status.copy(
    account = readers.first(),
    contentAsPlainText = "Meet outside the library at ten? We can cycle along the river from there.",
    visibility = StatusVisibility.DIRECT,
)
private val inbox = Model(
    conversations = listOf(
        Conversation("1", true, readers, directPost),
        Conversation("2", false, listOf(readers[2]), null),
        Conversation(
            "3", false, listOf(readers.last()),
            directPost.copy(id = "another", account = readers.last(), spoilerText = "Film spoilers"),
        ),
    ),
    hasMore = true,
)

@Composable
private fun InboxPreview(model: Model) = ScreenPreview { InboxSurface(model) }

@Composable
private fun InboxSurface(model: Model) {
    InboxContent(InboxComponentPreview(model))
}

@Preview
@Composable
private fun PreviewInbox() = InboxPreview(inbox)

@Preview
@Composable
private fun PreviewInboxEmpty() = InboxPreview(Model())

@Preview
@Composable
private fun PreviewInboxError() = InboxPreview(Model(failed = true))

@Preview
@Composable
private fun PreviewInboxPageError() = InboxPreview(inbox.copy(failed = true, conversations = inbox.conversations.take(1)))

@Preview
@Composable
private fun PreviewInboxRemove() = InboxPreview(inbox.copy(removing = inbox.conversations.first()))

@Preview
@Composable
private fun PreviewInboxEditor() = ScreenPreview {
    EditorContent(
        EditorComponentPreview(
            direct = true,
            nickname = "tackle",
            domain = "mastodon.social",
            selectedLocale = AppLocale("English", "en"),
            emojisButtonAvailable = true,
            statusText = "@alex",
            statusCharactersLeft = 495,
            suggestions = listOf(
                EditorInputHintItem.Account("", "alex", "alex@cycling.social"),
                EditorInputHintItem.Account("", "alex", "alex"),
            ),
        )
    )
}

private val longRecipient = readers[2].copy(acct = "riverside@verylongcommunityname.example")
private val unread = Conversation("long", true, listOf(longRecipient), directPost.copy(id = "post", account = longRecipient))
private val oneConversation = Model(conversations = listOf(unread), hasMore = true)
private val protectedMessages = Model(
    conversations = listOf(
        inbox.conversations.last(),
        Conversation("missing", true, listOf(readers.first()), null),
        Conversation("sensitive", false, listOf(readers.first()), directPost.copy(sensitive = true)),
    ),
)
private val filteredMessages = Model(
    conversations = listOf(FilterAction.HIDE, FilterAction.WARN).mapIndexed { index, action ->
        val filter = Filter(action.name, "Race spoilers", listOf(FilterContext.THREAD), null, action, emptyList(), emptyList())
        val post = directPost.copy(
            id = "post-$index",
            account = readers[index],
            filtered = listOf(FilterResult(filter, emptyList(), emptyList())),
        )
        Conversation("conversation-$index", index == 0, listOf(post.account), post)
    },
)

@Composable
private fun NarrowInbox(model: Model) = ScreenPreview {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalDensity provides Density(constraints.maxWidth.toFloat() / INBOX_WIDTH, INBOX_SCALE)) {
            InboxSurface(model)
        }
    }
}

@Preview
@Composable
private fun PreviewCandidateInboxGroupRu160() = NarrowInbox(inbox)

@Preview
@Composable
private fun PreviewCandidateInboxGroupEn160() = NarrowInbox(inbox)

@Preview
@Composable
private fun PreviewCandidateInboxProtectedRu160() = NarrowInbox(protectedMessages)

@Preview
@Composable
private fun PreviewCandidateInboxProtectedEn160() = NarrowInbox(protectedMessages)

@Preview
@Composable
private fun PreviewCandidateInboxFilteredRu160() = NarrowInbox(filteredMessages)

@Preview
@Composable
private fun PreviewCandidateInboxFilteredEn160() = NarrowInbox(filteredMessages)

@Preview
@Composable
private fun PreviewCandidateInboxPendingRu160() = NarrowInbox(oneConversation.copy(busyId = unread.id))

@Preview
@Composable
private fun PreviewCandidateInboxPendingEn160() = NarrowInbox(oneConversation.copy(busyId = unread.id))

@Preview
@Composable
private fun PreviewCandidateInboxReadRu160() = NarrowInbox(oneConversation.copy(conversations = listOf(unread.copy(unread = false))))

@Preview
@Composable
private fun PreviewCandidateInboxReadEn160() = NarrowInbox(oneConversation.copy(conversations = listOf(unread.copy(unread = false))))

@Preview
@Composable
private fun PreviewCandidateInboxPageRetryRu160() = NarrowInbox(oneConversation.copy(failed = true))

@Preview
@Composable
private fun PreviewCandidateInboxPageRetryEn160() = NarrowInbox(oneConversation.copy(failed = true))

@Preview
@Composable
private fun PreviewCandidateInboxLoadErrorRu160() = NarrowInbox(Model(failed = true))

@Preview
@Composable
private fun PreviewCandidateInboxLoadErrorEn160() = NarrowInbox(Model(failed = true))

@Preview
@Composable
private fun PreviewCandidateInboxEmptyRu160() = NarrowInbox(Model())

@Preview
@Composable
private fun PreviewCandidateInboxEmptyEn160() = NarrowInbox(Model())

@Preview
@Composable
private fun PreviewCandidateInboxRemoveRu160() = NarrowInbox(oneConversation.copy(removing = unread))

@Preview
@Composable
private fun PreviewCandidateInboxRemoveEn160() = NarrowInbox(oneConversation.copy(removing = unread))

@Preview
@Composable
private fun PreviewCandidateInboxLoadingRu160() = NarrowInbox(Model(loading = true))

@Preview
@Composable
private fun PreviewCandidateInboxLoadingEn160() = NarrowInbox(Model(loading = true))
