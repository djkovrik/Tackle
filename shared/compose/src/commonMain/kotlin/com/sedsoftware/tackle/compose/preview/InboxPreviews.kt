package com.sedsoftware.tackle.compose.preview

import androidx.compose.runtime.Composable
import com.sedsoftware.tackle.compose.ui.editor.EditorContent
import com.sedsoftware.tackle.compose.ui.inbox.InboxContent
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.domain.model.Conversation
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.editor.integration.EditorComponentPreview
import com.sedsoftware.tackle.editor.model.EditorInputHintItem
import com.sedsoftware.tackle.inbox.InboxComponent.Model
import com.sedsoftware.tackle.inbox.integration.InboxComponentPreview
import org.jetbrains.compose.ui.tooling.preview.Preview

private val directPost = StatusPreviewStubs.status.copy(
    account = readers.first(),
    contentAsPlainText = "Meet outside the library at ten? We can cycle along the river from there.",
    visibility = StatusVisibility.DIRECT,
)
private val inbox = Model(
    conversations = listOf(
        Conversation("1", true, readers.take(2), directPost),
        Conversation("2", false, listOf(readers[2]), null),
        Conversation("3", false, listOf(readers.last()), directPost.copy(id = "another", spoilerText = "Film spoilers")),
    ),
    hasMore = true,
)

@Composable
private fun InboxPreview(model: Model) = ScreenPreview {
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
