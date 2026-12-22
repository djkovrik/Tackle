package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.control.MenuHandle
import com.sedsoftware.tackle.compose.designsystem.control.MenuPresentation
import com.sedsoftware.tackle.compose.designsystem.control.MenuRows
import com.sedsoftware.tackle.compose.designsystem.control.MenuWidth
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.designsystem.theme.TackleShapes
import com.sedsoftware.tackle.compose.ui.editor.EditorContent
import com.sedsoftware.tackle.compose.ui.quotes.QuotesContent
import com.sedsoftware.tackle.compose.ui.quotes.RevokePrompt
import com.sedsoftware.tackle.compose.ui.quotes.quoteCommands
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.domain.model.Filter
import com.sedsoftware.tackle.domain.model.FilterResult
import com.sedsoftware.tackle.domain.model.QuoteTarget
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.editor.integration.EditorComponentPreview
import com.sedsoftware.tackle.quotes.QuotesComponent.Failure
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
private fun PreviewQuotesFiltered() {
    val warning = Filter("1", "Sports", listOf(FilterContext.THREAD), null, FilterAction.WARN, emptyList(), emptyList())
    val rows = ownQuotes.statuses.mapIndexed { index, status ->
        val filter = if (index == 0) warning else warning.copy(filterAction = FilterAction.BLUR)
        status.copy(filtered = listOf(FilterResult(filter, emptyList(), emptyList())))
    }
    val spoiler = quotePost("cw", "Mira", "mira@example.org", "Hidden ending").copy(spoilerText = "The final episode")
    val media = quotePost("media", "Alexandra", "alexandra@example.org", "")
    QuotesPreview(Model(statuses = rows + spoiler + media, loading = false))
}

@Preview
@Composable
private fun PreviewQuotesOwner() = QuotesPreview(ownQuotes)

@Preview
@Composable
private fun PreviewQuotesConfirmRevoke() = ScreenPreview {
    MulberryTheme {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            RevokePrompt(ownQuotes.statuses.first().account.acct, {}, {})
        }
    }
}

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

@Preview
@Composable
private fun PreviewQuotesLimited() = QuotesPreview(ownQuotes.copy(canChangePolicy = false))

@Preview
@Composable
private fun PreviewQuotesBusy() = QuotesPreview(ownQuotes.copy(saving = true, busyIds = setOf("alex")))

@Preview
@Composable
private fun PreviewQuotesRetry() = QuotesPreview(
    ownQuotes.copy(revokeFailures = mapOf("alex" to Failure("alex", uncertain = false))),
)

@Preview
@Composable
private fun PreviewQuotesCheck() = QuotesPreview(
    ownQuotes.copy(revokeFailures = mapOf("jo" to Failure("jo", uncertain = true))),
)

@Preview
@Composable
private fun PreviewQuotesRu160() = NarrowQuotes("Мира Левина", "В субботу идём этим маршрутом. Кто с нами? ")

@Preview
@Composable
private fun PreviewQuotesEn160() = NarrowQuotes("Mira Levin", "We’re hiking this trail on Saturday. Who’s coming? ")

@Composable
private fun NarrowQuotes(author: String, body: String) = ScreenPreview {
    val row = quotePost("mira", author, "mira@neighbourhood.social.example", body.repeat(4))
    BoxWithConstraints {
        val density = Density(constraints.maxWidth.toFloat() / 320, 1.6f)
        CompositionLocalProvider(LocalDensity provides density) {
            QuotesContent(QuotesComponentPreview(ownQuotes.copy(statuses = listOf(row), policy = "followers")))
        }
    }
}

@Preview
@Composable
private fun PreviewQuotesDropdown() = QuoteMenuPreview(MenuPresentation.Dropdown)

@Preview
@Composable
private fun PreviewQuotesSheet() = QuoteMenuPreview(MenuPresentation.Sheet)

@Composable
private fun QuoteMenuPreview(presentation: MenuPresentation) = ScreenPreview {
    val sheet = presentation == MenuPresentation.Sheet
    MulberryTheme {
        Box(Modifier.fillMaxSize().padding(8.dp), contentAlignment = if (sheet) Alignment.BottomCenter else Alignment.TopEnd) {
            Surface(shape = if (sheet) TackleShapes.sheet else TackleShapes.media, shadowElevation = 3.dp) {
                Column(
                    Modifier.width(if (sheet) 320.dp else MenuWidth).padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (sheet) MenuHandle()
                    MenuRows("@alex@example.org", quoteCommands({}, {}, {}), presentation, {}, {}, focusFirst = false)
                }
            }
        }
    }
}
