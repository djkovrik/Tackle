package com.sedsoftware.tackle.compose.preview

import androidx.compose.runtime.Composable
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.compose.ui.thread.ThreadContent
import com.sedsoftware.tackle.thread.integration.ThreadComponentPreview
import org.jetbrains.compose.ui.tooling.preview.Preview

private fun post(author: String, body: String) = StatusPreviewStubs.status.run {
    copy(
        id = author,
        account = account.copy(displayName = author, acct = author.lowercase(), avatar = "", avatarStatic = ""),
        content = body,
        contentAsPlainText = body,
        text = body,
        repliesCount = 1,
    )
}

@Preview
@Composable
private fun PreviewThreadPosts() = ScreenPreview {
    ThreadContent(
        ThreadComponentPreview(
            statuses = listOf(
                post("Alex", "Is the riverside path open again?"),
                post("Jo", "Yes! I cycled there this morning. The new bridge is open to pedestrians and bikes."),
                post("Alexandra", "Thanks for the update!"),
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
