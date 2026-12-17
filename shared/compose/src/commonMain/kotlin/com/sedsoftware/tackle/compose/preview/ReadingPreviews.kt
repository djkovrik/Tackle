package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalReadingPreferences
import com.sedsoftware.tackle.compose.ui.status.StatusContent
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.domain.model.QuoteState
import com.sedsoftware.tackle.domain.model.StatusQuote
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.main.integration.StatusComponentPreview
import org.jetbrains.compose.ui.tooling.preview.Preview

@Preview
@Composable
private fun PreviewReadingCollapsed() = ReadingPreview(UserPreferences(expandMedia = "hide_all"))

@Preview
@Composable
private fun PreviewReadingExpanded() = ReadingPreview(UserPreferences(expandMedia = "show_all", expandSpoilers = true))

@Composable
private fun ReadingPreview(preferences: UserPreferences) = ScreenPreview {
    val source = StatusPreviewStubs.status
    val author = source.account.copy(avatar = "", avatarStatic = "")
    val post = source.copy(account = author, spoilerText = "Race results", contentAsPlainText = "Mina won the final.")
    val file = StatusPreviewStubs.statusWithFileAttachments.mediaAttachments.first().copy(url = "https://example.org/results.pdf")
    val reply = source.copy(
        id = "reply",
        account = author,
        contentAsPlainText = "The full results are attached.",
        mediaAttachments = listOf(file),
        quote = StatusQuote(QuoteState.ACCEPTED, post),
    )
    CompositionLocalProvider(LocalReadingPreferences provides preferences) {
        Column {
            StatusContent(StatusComponentPreview(post))
            StatusContent(StatusComponentPreview(reply))
        }
    }
}
