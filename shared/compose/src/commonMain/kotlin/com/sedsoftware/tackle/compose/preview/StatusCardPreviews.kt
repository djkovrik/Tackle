package com.sedsoftware.tackle.compose.preview

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.designsystem.theme.MulberryTheme
import com.sedsoftware.tackle.compose.ui.status.StatusContent
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.compose.ui.status.content.StatusPreviewCard
import com.sedsoftware.tackle.compose.ui.status.content.StatusQuoteCard
import com.sedsoftware.tackle.domain.model.Filter
import com.sedsoftware.tackle.domain.model.FilterResult
import com.sedsoftware.tackle.domain.model.QuoteState
import com.sedsoftware.tackle.domain.model.StatusQuote
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.main.integration.StatusComponentPreview
import org.jetbrains.compose.ui.tooling.preview.Preview

@Composable
private fun CardPreview(content: @Composable () -> Unit) = ScreenPreview {
    MulberryTheme(content)
}

private val trailLink = requireNotNull(StatusPreviewStubs.statusWithPreviewCardLink.card).copy(
    url = "https://trails.example.org/map?route=river%2Fwest&lang=en",
    title = "A new footbridge connects the two river trails",
    image = "https://trails.example.org/bridge.jpg",
    authors = emptyList(),
    providerName = "",
    description = "",
)

@Preview
@Composable
private fun PreviewStatusLinkVariants() = CardPreview {
    val source = StatusPreviewStubs.status
    val post = source.copy(
        account = source.account.copy(avatar = "", avatarStatic = ""),
        content = "Weekend plans",
        contentAsPlainText = "Weekend plans",
        text = "Weekend plans",
        card = trailLink,
    )
    Column {
        StatusContent(StatusComponentPreview(post))
        StatusContent(StatusComponentPreview(post.copy(id = "hidden"), mediaHiddenOverride = true))
        Column(Modifier.padding(horizontal = 16.dp)) {
            StatusPreviewCard(trailLink.copy(image = "", blurhash = "", title = ""), onUrlClick = {})
        }
    }
}

@Preview
@Composable
private fun PreviewStatusQuoteStates() = CardPreview {
    val stale = StatusPreviewStubs.status.copy(contentAsPlainText = "This text must stay hidden.")
    val filter = Filter("1", "Race results", listOf(FilterContext.HOME), null, FilterAction.WARN, emptyList(), emptyList())
    val filtered = stale.copy(filtered = listOf(FilterResult(filter, emptyList(), emptyList())))
    Column(Modifier.padding(horizontal = 16.dp)) {
        QuoteState.entries.filterNot { it == QuoteState.ACCEPTED }.forEach { state ->
            StatusQuoteCard(StatusQuote(state, stale, stale.id), onOpen = {})
        }
        StatusQuoteCard(StatusQuote(QuoteState.ACCEPTED, filtered), onOpen = {})
        StatusQuoteCard(StatusQuote(QuoteState.ACCEPTED, quotedStatusId = "remote"), onOpen = {})
    }
}

@Preview
@Composable
private fun PreviewStatusCardsEn160() = NarrowCards(
    name = "Alexandra Lane · Riverside cycling association",
    body = "The riverside trail is open again. Cross the new bridge and turn left just past the old mill.",
    title = "A new trail for cyclists and pedestrians on the west bank of the river",
)

@Preview
@Composable
private fun PreviewStatusCardsRu160() = NarrowCards(
    name = "Александра Воронцова · Городской велоклуб",
    body = "Дорога вдоль реки снова открыта. Перейдите по новому мосту и поверните налево за старой мельницей.",
    title = "Новая велопешеходная дорожка на западном берегу реки",
)

@Composable
private fun NarrowCards(name: String, body: String, title: String) = CardPreview {
    val source = StatusPreviewStubs.status
    val post = source.copy(
        account = source.account.copy(
            displayName = name,
            acct = "alexandra@urban-photography.social.example",
            avatar = "",
            avatarStatic = "",
        ),
        content = body,
        contentAsPlainText = body,
        text = body,
        quote = StatusQuote(QuoteState.ACCEPTED, quotedStatusId = "nested"),
    )
    BoxWithConstraints {
        val density = Density(constraints.maxWidth.toFloat() / 320, 1.6f)
        CompositionLocalProvider(LocalDensity provides density) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                StatusQuoteCard(StatusQuote(QuoteState.ACCEPTED, post), onOpen = {})
                StatusPreviewCard(trailLink.copy(title = title), onUrlClick = {})
            }
        }
    }
}
