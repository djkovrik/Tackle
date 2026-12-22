@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.value.MutableValue
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalReadingPreferences
import com.sedsoftware.tackle.compose.ui.status.StatusContent
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.model.Filter
import com.sedsoftware.tackle.domain.model.FilterResult
import com.sedsoftware.tackle.domain.model.QuoteState
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.domain.model.StatusQuote
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.main.StatusComponent
import com.sedsoftware.tackle.main.integration.StatusComponentPreview
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StatusQuoteCardTest : NavigationTestSession() {
    private val source = StatusPreviewStubs.status
    private val body = "Private race results"
    private val nested = "Includes another quote"
    private val original = source.copy(
        id = "72",
        account = source.account.copy(id = "3", avatar = "", displayName = "Jo", acct = "jo"),
        content = body, contentAsPlainText = body,
        quote = StatusQuote(QuoteState.ACCEPTED, source.copy(id = "73", contentAsPlainText = "Nested secret")),
    )
    private val accepted = StatusQuote(QuoteState.ACCEPTED, original, "74")
    private val outer = source.copy(
        id = "71", account = source.account.copy(id = "2", avatar = ""),
        content = "Outer", contentAsPlainText = "Outer", quote = accepted,
    )
    private val warning = Filter("1", "Racing", emptyList(), null, FilterAction.WARN, emptyList(), emptyList())
    private val match = FilterResult(warning, emptyList(), emptyList())
    private val requests = mutableListOf<String>()

    override fun authorizedApi(default: AuthorizedApi): AuthorizedApi = object : AuthorizedApi by default {
        override suspend fun getHomeTimeline(maxId: String?, sinceId: String?, minId: String?, limit: Int?): StatusPage =
            StatusPage(listOf(outer), null)

        override suspend fun getStatus(id: String): Status = original.also { requests += id }
    }

    @Test
    fun tapOpensOnlyOriginalThroughTheRealRow() = withSession {
        onNodeWithText(body, useUnmergedTree = true).performTouchInput { click() }
        onNodeWithText("Thread").assertIsDisplayed()
        runOnIdle { assertEquals(listOf("72"), requests) }
    }

    @Test
    fun enterOpensOnlyTheQuoteAndNestedPostHasNoCard() = render {
        onNodeWithText(nested).requestFocus().assertIsFocused().performKeyInput { pressKey(Key.Enter) }
        absent("Nested secret")
        assertEquals(1, layout(nested).lineCount)
        runOnIdle { assertEquals(listOf(true), clicks) }
        replaceQuote(StatusQuote(QuoteState.ACCEPTED, quotedStatusId = "72"))
        absent(body, nested)
        onNodeWithText("Open quoted post").performTouchInput { click() }
        runOnIdle { assertEquals(listOf(true, true), clicks) }
    }

    @Test
    fun naturalTabAndShiftTabReachTheQuoteAndLinkWithoutOpeningThePost() = render {
        val card = checkNotNull(StatusPreviewStubs.statusWithPreviewCardLink.card)
            .copy(title = "Route", image = "", url = "https://trails.example/@rider?next=https://other.example")
        runOnIdle {
            row.model.value = row.model.value.copy(
                status = outer.copy(card = card, editedAt = null, editedAtPretty = null, sensitive = false),
            )
        }
        repeat(3) { onRoot().performKeyInput { pressKey(Key.Tab) } }
        onNodeWithText(body).assertIsFocused().performKeyInput { pressKey(Key.Tab) }
        onNodeWithText("Route").assertIsFocused().performKeyInput {
            pressKey(Key.Enter)
            keyDown(Key.ShiftLeft)
            pressKey(Key.Tab)
            keyUp(Key.ShiftLeft)
        }
        onNodeWithText(body).assertIsFocused().performKeyInput { pressKey(Key.Enter) }
        runOnIdle {
            assertEquals(listOf(card.url), urls)
            assertEquals(listOf(true), clicks)
        }
    }

    @Test
    fun unbrokenAuthorAndHandleStayInsideTheQuote() = render {
        val name = "A".repeat(90)
        val handle = "r".repeat(64)
        val domain = "@example.org"
        val account = original.account.copy(displayName = name, acct = handle + domain)
        replaceQuote(accepted.copy(quotedStatus = original.copy(account = account)))
        val address = "@$handle\n$domain"
        assertEquals(1, layout(name).lineCount)
        assertFalse(layout(address).hasVisualOverflow)
        val bounds = onNodeWithText(address, useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(bounds.left >= 60.dp && bounds.right <= 292.dp)
    }

    @Test
    fun staleContentIsRemovedAndReasonDoesNotActivateParent() = render {
        val reasons = mapOf(
            QuoteState.PENDING to "Quote awaiting approval",
            QuoteState.REJECTED to "Quote declined",
            QuoteState.REVOKED to "Quote permission revoked",
            QuoteState.DELETED to "Quoted post deleted",
            QuoteState.BLOCKED_ACCOUNT to "Quoted account blocked",
            QuoteState.BLOCKED_DOMAIN to "Quoted domain blocked",
            QuoteState.MUTED_ACCOUNT to "Quoted account muted",
            QuoteState.UNAUTHORIZED to "No permission to view quoted post",
        )
        for ((state, reason) in reasons) {
            replaceQuote(accepted)
            onNodeWithText(body).assertIsDisplayed()
            val stale = original.copy(
                account = original.account.copy(avatar = "https://avatar.invalid/stale"),
                contentAsPlainText = "$body https://private.invalid",
            )
            replaceQuote(accepted.copy(state = state, quotedStatus = stale))
            checkReason(reason)
        }
        replaceQuote(StatusQuote(QuoteState.ACCEPTED))
        checkReason("Quoted post unavailable")
        for (action in FilterAction.entries) {
            val filter = match.copy(filter = warning.copy(filterAction = action))
            replaceQuote(accepted.copy(quotedStatus = original.copy(filtered = listOf(filter))))
            checkReason("Filtered post")
        }
        replaceQuote(accepted)
        onNodeWithText(body).assertIsDisplayed()
        replaceQuote(accepted.copy(quotedStatus = original.copy(filtered = listOf(match))))
        checkReason("Filtered post")
    }

    @Test
    fun readingPreferenceRevealsAndConcealsQuotedSpoiler() = render {
        replaceQuote(accepted.copy(quotedStatus = original.copy(spoilerText = "Results warning")))
        for (expanded in listOf(false, true, false)) {
            runOnIdle { expand.value = expanded }
            if (expanded) {
                onNodeWithText(body).assertIsDisplayed()
                onNodeWithText(nested).assertIsDisplayed()
                absent("Results warning")
            } else {
                onNodeWithText("Results warning").assertIsDisplayed()
                absent(body, nested)
            }
            absent("Nested secret")
        }
    }

    @Test
    fun outerWarningsRemoveTheEntireSubtreeAgainAfterHide() = render {
        runOnIdle { row.model.value = row.model.value.copy(filters = listOf(match)) }
        absent(body, nested, "@jo")
        onNodeWithText("Show").performClick()
        onNodeWithText(body).assertIsDisplayed()
        onNodeWithText("Hide").performClick()
        absent(body, nested, "@jo")
        runOnIdle { row.model.value = row.model.value.copy(filters = emptyList(), status = outer.copy(spoilerText = "CW")) }
        absent(body, nested, "@jo")
        onNodeWithText("CW", useUnmergedTree = true).performTouchInput { click() }
        onNodeWithText(body).assertIsDisplayed()
        mainClock.advanceTimeBy(1000)
        onNodeWithText("CW", useUnmergedTree = true).performTouchInput { click() }
        absent(body, nested, "@jo")
        val hide = match.copy(filter = warning.copy(filterAction = FilterAction.HIDE))
        runOnIdle { row.model.value = row.model.value.copy(filters = listOf(hide), status = outer) }
        absent("Outer", body, nested, "@jo")
        runOnIdle { assertTrue(clicks.isEmpty()) }
    }

    @Test
    fun englishHeader() = render { checkLayout("An exceptionally long display name", nested) }

    @Test
    fun russianHeader() = render(Locale.forLanguageTag("ru")) {
        checkLayout("Очень длинное имя участника", "Содержит ещё одну цитату")
    }

    private fun ComposeUiTest.checkLayout(name: String, label: String) {
        val shortName = onNodeWithText("Jo", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val shortHandle = onNodeWithText("@jo", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(shortName.right < shortHandle.left && shortName.bottom > shortHandle.top)
        val domain = "@community-of-cyclists.example.org"
        val account = original.account.copy(displayName = name, acct = "alexandra$domain")
        val text = "$name ".repeat(12)
        replaceQuote(accepted.copy(quotedStatus = original.copy(account = account, contentAsPlainText = text)))
        val address = "@alexandra\n$domain"
        val bounds = listOf(name, address, text, label).map {
            onNodeWithText(it, useUnmergedTree = true).assertIsDisplayed().getUnclippedBoundsInRoot()
        }
        assertTrue(bounds.all { it.left >= 28.dp && it.right <= 292.dp && it.bottom <= 1280.dp })
        assertTrue(bounds.zipWithNext().all { (a, b) -> a.bottom <= b.top })
        assertEquals(60.dp, bounds.first().left)
        assertEquals(TextOverflow.Ellipsis, layout(name).layoutInput.overflow)
        assertTrue(layout(name).didOverflowHeight)
        assertEquals(1, layout(name).lineCount)
        assertFalse(layout(address).hasVisualOverflow)
        assertEquals(4, layout(text).lineCount)
        assertEquals(TextOverflow.Ellipsis, layout(text).layoutInput.overflow)
        assertTrue(layout(text).didOverflowHeight)
        assertEquals(1, layout(label).lineCount)
    }

    private fun ComposeUiTest.layout(text: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        onNodeWithText(text, useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.single()
    }

    private fun ComposeUiTest.absent(vararg labels: String) {
        for (unmerged in listOf(true, false)) {
            labels.forEach { onNodeWithText(it, substring = true, useUnmergedTree = unmerged).assertDoesNotExist() }
        }
    }

    private fun ComposeUiTest.checkReason(reason: String) {
        absent(body, nested, "@jo", "Nested secret", "private.invalid", "avatar.invalid")
        onNodeWithText(reason).assertIsDisplayed().assert(!hasClickAction()).performTouchInput { click() }
        runOnIdle { assertTrue(clicks.isEmpty()) }
    }

    private fun ComposeUiTest.replaceQuote(quote: StatusQuote) = runOnIdle {
        row.model.value = row.model.value.copy(status = outer.copy(quote = quote))
    }

    private val urls = mutableListOf<String>()
    private val clicks = mutableListOf<Boolean>()
    private val expand = mutableStateOf(false)
    private val preview = StatusComponentPreview(outer)
    private val row = object : StatusComponent by preview {
        override val model = MutableValue(preview.model.value)
        override fun onUrlClick(url: String) { urls += url }
        override fun onStatusClick(quoted: Boolean) { clicks += quoted }
        override fun onSpoilerExpandedChange(expanded: Boolean) {
            model.value = model.value.copy(spoilerExpandedOverride = expanded)
        }
        override fun onFilterToggle(action: FilterAction) {
            val current = model.value.expandedFilters
            model.value = model.value.copy(expandedFilters = if (action in current) current - action else current + action)
        }
    }

    private fun render(locale: Locale = Locale.ENGLISH, block: ComposeUiTest.() -> Unit) {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(locale)
            runSkikoComposeUiTest(size = Size(320f, 1280f), density = Density(1f)) {
                setContent {
                    CompositionLocalProvider(
                        LocalInspectionMode provides true,
                        LocalDensity provides Density(1f, 1.6f),
                        LocalReadingPreferences provides UserPreferences(expandSpoilers = expand.value),
                    ) {
                        TackleTheme { StatusContent(row, Modifier.width(320.dp)) }
                    }
                }
                block()
            }
        } finally {
            Locale.setDefault(previous)
        }
    }
}
