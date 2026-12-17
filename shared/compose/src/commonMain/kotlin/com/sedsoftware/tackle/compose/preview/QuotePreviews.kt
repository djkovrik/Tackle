package com.sedsoftware.tackle.compose.preview

import androidx.compose.runtime.Composable
import com.sedsoftware.tackle.compose.ui.main.MainContent
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.domain.model.QuoteState
import com.sedsoftware.tackle.domain.model.StatusQuote
import com.sedsoftware.tackle.home.integration.HomeTabComponentPreview
import com.sedsoftware.tackle.main.MainComponent
import com.sedsoftware.tackle.main.integration.MainComponentPreview
import org.jetbrains.compose.ui.tooling.preview.Preview

// Match HomeTimeline so the quote is the only difference in the first row.
@Composable
private fun QuoteTimelinePreview(quote: StatusQuote) = ScreenPreview {
    val statuses = listOf(StatusPreviewStubs.status.copy(quote = quote), StatusPreviewStubs.statusWithLongTexts)
        .mapIndexed { index, status ->
            status.copy(id = "preview-$index", account = status.account.copy(avatar = "", avatarStatic = ""))
        }
    MainContent(MainComponentPreview(MainComponent.Child.HomeTab(HomeTabComponentPreview(statuses))))
}

@Preview
@Composable
private fun PreviewStatusQuoteAccepted() {
    val body = "The riverside trail is open again. The new footbridge is just past the old mill."
    val status = StatusPreviewStubs.status
    val quoted = status.copy(
        id = "quoted",
        quote = StatusQuote(QuoteState.ACCEPTED, quotedStatusId = "nested"),
        account = status.account.copy(
            id = "author",
            displayName = "Alex Reed",
            username = "alex",
            acct = "alex@example.org",
            avatar = "",
            avatarStatic = "",
        ),
        content = body,
        contentAsPlainText = body,
        text = body,
    )
    QuoteTimelinePreview(StatusQuote(QuoteState.ACCEPTED, quoted, quoted.id))
}

@Preview
@Composable
private fun PreviewStatusQuoteRevoked() = QuoteTimelinePreview(StatusQuote(QuoteState.REVOKED))

@Preview
@Composable
private fun PreviewStatusQuoteUnavailable() = QuoteTimelinePreview(StatusQuote(QuoteState.UNAUTHORIZED))
