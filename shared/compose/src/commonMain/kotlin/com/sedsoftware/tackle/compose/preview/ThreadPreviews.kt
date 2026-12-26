package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.compose.ui.thread.ThreadContent
import com.sedsoftware.tackle.domain.model.StatusMention
import com.sedsoftware.tackle.thread.integration.ThreadComponentPreview
import org.jetbrains.compose.ui.tooling.preview.Preview

private fun post(author: String, body: String) = StatusPreviewStubs.status.run {
    copy(
        id = author,
        account = account.copy(id = author, displayName = author, acct = author.lowercase(), avatar = "", avatarStatic = ""),
        content = body,
        contentAsPlainText = body,
        text = body,
        repliesCount = 0,
    )
}

@Preview
@Composable
private fun PreviewThreadPosts() = ScreenPreview {
    ThreadContent(
        ThreadComponentPreview(
            statuses = listOf(
                post("Alex", "Is the riverside path open again?").copy(repliesCount = 1),
                post("Jo", "Yes! I cycled there this morning. The new bridge is open to pedestrians and bikes.").copy(
                    inReplyToId = "Alex", inReplyToAccountId = "Alex",
                    mentions = listOf(StatusMention("Alex", "alex", "", "alex")),
                    repliesCount = 1240, reblogsCount = 12600, favouritesCount = 1234567,
                ),
                post("Alexandra", "Thanks for the update!").copy(favouritesCount = 1234567),
            ),
            focusIndex = 1,
        )
    )
}

@Preview
@Composable
private fun PreviewThreadError() = ScreenPreview {
    ThreadContent(ThreadComponentPreview(failed = true))
}

@Preview
@Composable
private fun PreviewThreadUnavailable() = ScreenPreview {
    ThreadContent(ThreadComponentPreview(unavailable = true))
}

@Preview
@Composable
private fun PreviewThreadNoVisibleReplies() = ScreenPreview {
    val selected = post("Mira", "The new bridge is open.").copy(
        repliesCount = 1240, application = null, editedAt = null, editedAtPretty = null,
    )
    ThreadContent(ThreadComponentPreview(statuses = listOf(selected)))
}

@Preview
@Composable
private fun PreviewThreadRu160() = NarrowThread("Мира", "Мост снова открыт!")

@Preview
@Composable
private fun PreviewThreadEn160() = NarrowThread("Mira", "The bridge is open!")

@Composable
private fun NarrowThread(author: String, body: String) = ScreenPreview {
    val selected = post(author, body).copy(repliesCount = 0, reblogsCount = 12600, favouritesCount = 1234567)
    BoxWithConstraints {
        val density = Density(constraints.maxWidth.toFloat() / 320, 1.6f)
        CompositionLocalProvider(LocalDensity provides density) {
            ThreadContent(ThreadComponentPreview(statuses = listOf(selected)))
        }
    }
}
