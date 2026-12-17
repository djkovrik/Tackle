package com.sedsoftware.tackle.compose.preview

import androidx.compose.runtime.Composable
import com.sedsoftware.tackle.compose.ui.editor.EditorContent
import com.sedsoftware.tackle.compose.ui.quotes.QuotesContent
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.domain.model.QuoteTarget
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.editor.integration.EditorComponentPreview
import com.sedsoftware.tackle.quotes.QuotesComponent.Model
import com.sedsoftware.tackle.quotes.integration.QuotesComponentPreview
import org.jetbrains.compose.ui.tooling.preview.Preview

private const val QUOTE_CHARACTER_LIMIT = 500

@Preview
@Composable
private fun PreviewPostEditorQuote() = ScreenPreview {
    val comment = "Good news for everyone who rides along the river."
    EditorContent(
        EditorComponentPreview(
            nickname = "tackle",
            domain = "mastodon.social",
            selectedLocale = AppLocale("English", "en"),
            emojisButtonAvailable = true,
            statusText = comment,
            statusCharactersLeft = QUOTE_CHARACTER_LIMIT - comment.length,
            quoteTarget = QuoteTarget("original", "alex@example.org", StatusVisibility.PUBLIC, manual = true),
            quotesSupported = true,
            quoteApprovalPolicy = "followers",
        )
    )
}

@Preview
@Composable
private fun PreviewPostEditorQuotePolicy() = ScreenPreview {
    EditorContent(
        EditorComponentPreview(
            nickname = "tackle",
            domain = "mastodon.social",
            selectedLocale = AppLocale("English", "en"),
            emojisButtonAvailable = true,
            statusCharactersLeft = QUOTE_CHARACTER_LIMIT,
            quotesSupported = true,
        )
    )
}

private fun quotePost(id: String, name: String, acct: String, body: String) = StatusPreviewStubs.status.run {
    copy(
        id = id,
        account = account.copy(id = id, displayName = name, acct = acct, avatar = "", avatarStatic = ""),
        content = body,
        contentAsPlainText = body,
        text = body,
    )
}

private val ownQuotes = Model(
    statuses = listOf(
        quotePost("alex", "Alex Reed", "alex@example.org", "The new footbridge makes this a great route for weekend rides."),
        quotePost("jo", "Jo", "jo@mastodon.social", "We should try this on Sunday!"),
    ),
    loading = false,
    hasMore = true,
    isOwn = true,
    canChangePolicy = true,
    policy = "public",
)

@Composable
private fun QuotesPreview(model: Model) = ScreenPreview {
    QuotesContent(QuotesComponentPreview(model))
}

@Preview
@Composable
private fun PreviewQuotesOwner() = QuotesPreview(ownQuotes)

@Preview
@Composable
private fun PreviewQuotesConfirmRevoke() = QuotesPreview(ownQuotes.copy(revokingId = "alex"))

@Preview
@Composable
private fun PreviewQuotesPageError() = QuotesPreview(
    Model(statuses = ownQuotes.statuses, loading = false, failed = true, hasMore = true)
)

@Preview
@Composable
private fun PreviewQuotesLoading() = QuotesPreview(Model())

@Preview
@Composable
private fun PreviewQuotesEmpty() = QuotesPreview(Model(loading = false))

@Preview
@Composable
private fun PreviewQuotesError() = QuotesPreview(Model(loading = false, failed = true))
