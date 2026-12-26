@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class, com.arkivanov.decompose.ExperimentalDecomposeApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.model.Filter
import com.sedsoftware.tackle.domain.model.FilterResult
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.domain.model.QuoteState
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.StatusContext
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.domain.model.StatusQuote
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.root.RootComponent
import kotlinx.coroutines.CompletableDeferred
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class QuotesNavigationTest : PostCommandsFixture() {
    private var original = own.copy(quotesCount = 2)
    private var quotes = listOf(quote(51), quote(52))
    private val writes = mutableListOf<Pair<String, String>>()
    private val threads = mutableListOf<String>()
    private val pages = mutableListOf<String?>()
    private val reads = mutableListOf<String>()
    private var includeParent = true
    private var more = false
    private var failPage = false
    private var delayedPage: CompletableDeferred<StatusPage>? = null

    private fun quote(number: Int): Status {
        val body = "Comment $number"
        return other.copy(
            id = "$number", content = body, contentAsPlainText = body,
            account = other.account.copy(id = "author$number", displayName = "Author $number", acct = "writer$number@remote.example"),
            quote = StatusQuote(QuoteState.ACCEPTED, original),
        )
    }

    override fun authorizedApi(default: AuthorizedApi): AuthorizedApi {
        val base = super.authorizedApi(default)
        return object : AuthorizedApi by base {
            override suspend fun getStatus(id: String): Status {
                reads += id
                return if (id == original.id) original else quotes.single { it.id == id }
            }

            override suspend fun getStatusContext(id: String): StatusContext {
                threads += id
                return StatusContext(if (includeParent) listOf(original) else emptyList(), emptyList())
            }

            override suspend fun getQuotes(id: String, maxId: String?): StatusPage {
                pages += maxId
                check(id == original.id && !failPage)
                if (maxId == null) return StatusPage(quotes, if (more) "next" else null)
                return delayedPage?.await() ?: StatusPage(listOf(quote(99)), null)
            }

            override suspend fun revokeQuote(id: String, quotingStatusId: String): Status {
                writes += id to quotingStatusId
                response.await()
                original = original.copy(quotesCount = original.quotesCount - 1)
                val revoked = quotes.single { it.id == quotingStatusId }.copy(quote = StatusQuote(QuoteState.REVOKED))
                quotes = quotes.map { if (it.id == quotingStatusId) revoked else it }
                return revoked
            }

            override suspend fun updateQuotePolicy(id: String, policy: String): Status {
                writes += id to policy
                error("Unexpected policy change")
            }
        }
    }

    @Test
    fun ownerDismissesWithoutWritingAndOnlyRetriesTheFailedQuote() {
        rows = listOf(original, quotes.last())
        mounted { root ->
            val feed = root.timeline()
            openQuotes()
            onNodeWithTag("quotes.policy").assertIsDisplayed()
            val menu = onNodeWithTag("quotes.actions.52")
            val row = onNodeWithTag("quotes.row.52")
            val top = row.getUnclippedBoundsInRoot().top
            val beforeCancel = reads.toList()
            for (key in listOf(Key.Enter, Key.Escape, Key.Back)) {
                prompt()
                onNodeWithTag("quotes.cancel").assertIsFocused().key(key)
                onNodeWithTag("quotes.confirm").assertDoesNotExist()
                menu.assertIsFocused()
            }
            prompt()
            runOnIdle { root.onBack() }
            onNodeWithTag("quotes.confirm").assertDoesNotExist()
            menu.assertIsFocused()
            prompt()
            onNodeWithTag("quotes.actions.51").performTouchInput { click() }
            onNodeWithTag("quotes.confirm").assertDoesNotExist()
            runOnIdle { assertTrue(writes.isEmpty()); assertEquals(beforeCancel, reads) }
            prompt()
            onNodeWithTag("quotes.cancel").key(Key.Tab)
            val confirm = onNodeWithTag("quotes.confirm").assertIsFocused()
            val stale = confirm.action()
            confirm.key(Key.Enter)
            row.assertIsDisplayed()
            runOnIdle {
                stale()
                assertEquals(listOf(original.id to "52"), writes)
                response.completeExceptionally(TackleException.RemoteServerException(null, 403, null))
            }
            val retry = onNodeWithTag("quotes.retry.52").assertIsDisplayed().assertIsFocused()
            onNodeWithTag("quotes.retry.51").assertDoesNotExist()
            assertEquals(top, row.getUnclippedBoundsInRoot().top)
            runOnIdle {
                response = CompletableDeferred()
                stale()
                assertEquals(1, writes.size)
            }
            val repeatRetry = retry.action()
            retry.performClick()
            row.assertIsDisplayed()
            runOnIdle {
                repeatRetry()
                assertEquals(List(2) { original.id to "52" }, writes)
                response.complete(Unit)
            }
            row.assertDoesNotExist()
            onNodeWithTag("quotes.row.51").assertIsDisplayed().assertIsFocused()
            runOnIdle {
                assertTrue(threads.isEmpty())
                val items = feed.items.value.items
                assertEquals(1, items.single { it.id == original.id }.quotesCount)
                assertEquals(QuoteState.REVOKED, items.single { it.id == "52" }.quote?.state)
            }
        }
    }

    @Test
    fun onlyRowReturnsKeyboardFocusToBack() {
        rows = listOf(original)
        quotes = listOf(quote(52))
        mounted {
            openQuotes()
            prompt()
            onNodeWithTag("quotes.cancel").key(Key.Tab)
            onNodeWithTag("quotes.confirm").key(Key.Enter)
            runOnIdle { response.complete(Unit) }
            onNodeWithTag("quotes.row.52").assertDoesNotExist()
            onNodeWithContentDescription("Close screen").assertIsFocused()
        }
    }

    @Test
    fun privateOwnerCanRevokeButCannotChangePolicy() {
        original = original.copy(visibility = StatusVisibility.PRIVATE)
        quotes = listOf(quote(51), quote(52), quote(53))
        rows = listOf(original)
        mounted {
            openQuotes()
            onNodeWithTag("quotes.policy").assertDoesNotExist()
            prompt()
            onNodeWithTag("quotes.confirm").performClick()
            runOnIdle {
                assertEquals(listOf(original.id to "52"), writes)
                response.complete(Unit)
            }
            onNodeWithTag("quotes.row.52").assertDoesNotExist()
            onNodeWithTag("quotes.row.53").assertIsFocused()
        }
    }

    @Test
    fun readerRetainsOffsetDuringPageRetryAndAfterVisitingTheQuotingThread() {
        original = other.copy(quotesCount = 30)
        rows = listOf(original)
        quotes = (51..79).map(::quote)
        more = true
        mounted { root ->
            openQuotes()
            onNodeWithTag("quotes.policy").assertDoesNotExist()
            onNodeWithTag("quotes.actions.51").assertDoesNotExist()
            val retained = (root.childStack.value.active.instance as RootComponent.Child.Quotes).component
            val list = onNodeWithTag("quotes.list")
            list.performScrollToIndex(quotes.lastIndex)
            val row = onNodeWithTag("quotes.row.78")
            val before = row.assertIsDisplayed().getUnclippedBoundsInRoot().top
            runOnIdle { failPage = true }
            onNodeWithText("Load more").performClick()
            onNodeWithText("Could not load quotes").assertIsDisplayed()
            assertEquals(before, row.getUnclippedBoundsInRoot().top)
            runOnIdle { failPage = false }
            onNodeWithText("Retry").performClick()
            assertEquals(before, row.getUnclippedBoundsInRoot().top)
            list.performScrollToIndex(13)
            list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 17f) }
            val anchor = onNodeWithTag("quotes.row.64")
            val offset = anchor.assertIsDisplayed().getUnclippedBoundsInRoot().top
            onNodeWithTag("quotes.row.65").performTouchInput { click() }
            onNodeWithText("Selected post").assertIsDisplayed()
            runOnIdle {
                val thread = (root.childStack.value.active.instance as RootComponent.Child.Thread).component
                assertEquals("65", thread.model.value.statusId)
                assertEquals("65", thread.items.value.items[thread.model.value.focusIndex].id)
                assertEquals(listOf("65"), threads)
                val hide = Filter("1", "Words", listOf(FilterContext.THREAD), null, FilterAction.HIDE, emptyList(), emptyList())
                retained.updateStatus(quote(51).copy(filtered = listOf(FilterResult(hide, emptyList(), emptyList()))))
                retained.updateStatus(quote(65).copy(spoilerText = "Updated warning"))
                retained.updateStatus(quote(65))
                assertTrue(retained.model.value.statuses.none { it.id == "51" })
                root.onBack()
            }
            assertEquals(offset, anchor.assertIsDisplayed().getUnclippedBoundsInRoot().top)
            onNodeWithText("Updated warning", useUnmergedTree = true).assertIsDisplayed()
            for (unmerged in listOf(true, false)) {
                onNodeWithText("Comment 65", substring = true, useUnmergedTree = unmerged).assertDoesNotExist()
            }
            runOnIdle {
                assertEquals(listOf(null, "next", "next"), pages)
                assertTrue(writes.isEmpty())
            }
        }
    }

    @Test
    fun readerMenuOpensReactionsForTheSelectedPost() {
        original = other.copy(quotesCount = 1)
        rows = listOf(original)
        quotes = listOf(quote(51))
        includeParent = false
        mounted { root ->
            openQuotes()
            onNodeWithTag("quotes.row.51").performTouchInput { click() }
            onNodeWithText("Selected post").assertIsDisplayed()
            openReaderReactions(root, "51")
            assertTrue(writes.isEmpty())
        }
    }

    @Test
    fun quoteSummaryKeepsDescriptionsPrivateUntilItsThreadOpens() {
        original = other.copy(quotesCount = 1)
        rows = listOf(original)
        val photo = MediaAttachment(
            "1", MediaAttachmentType.IMAGE, "https://example.invalid/quote", "https://example.invalid/secret-preview",
            "", "Crossing the bridge", "", null,
        )
        quotes = listOf(quote(51).copy(sensitive = true, mediaAttachments = listOf(photo)))
        mounted { root ->
            openQuotes()
            val row = onNodeWithTag("quotes.row.51")
            val top = row.assertIsDisplayed().getUnclippedBoundsInRoot().top
            onNodeWithText("ALT").assertDoesNotExist()
            onNodeWithText(photo.description).assertDoesNotExist()
            onNodeWithText(photo.description, useUnmergedTree = true).assertDoesNotExist()
            row.performTouchInput { click() }
            onNodeWithText("Selected post").assertIsDisplayed()
            val alt = onNodeWithText("ALT").performScrollTo()
            val position = alt.getUnclippedBoundsInRoot().top
            alt.performClick()
            onNodeWithText(photo.description).assertIsDisplayed()
            runOnIdle { root.onBack() }
            assertEquals(position, alt.assertIsFocused().getUnclippedBoundsInRoot().top)
            runOnIdle { root.onBack() }
            assertEquals(top, row.assertIsDisplayed().getUnclippedBoundsInRoot().top)
            onNodeWithText(photo.description).assertDoesNotExist()
            onNodeWithText(photo.description, useUnmergedTree = true).assertDoesNotExist()
            runOnIdle { root.onBack() }
            trigger().assertIsDisplayed()
        }
    }

    @Test
    fun latePageDoesNotReinsertRevokedQuote() {
        rows = listOf(original)
        more = true
        val pending = CompletableDeferred<StatusPage>()
        val stale = quotes.last()
        delayedPage = pending
        mounted {
            openQuotes()
            onNodeWithText("Load more").performClick()
            runOnIdle { assertEquals(listOf(null, "next"), pages) }
            prompt()
            onNodeWithTag("quotes.confirm").performClick()
            runOnIdle { response.complete(Unit) }
            onNodeWithTag("quotes.row.52").assertDoesNotExist()
            runOnIdle { pending.complete(StatusPage(listOf(stale, quote(53)), null)) }
            onNodeWithTag("quotes.row.53").assertIsDisplayed()
            onNodeWithTag("quotes.row.52").assertDoesNotExist()
            runOnIdle { assertEquals(listOf(original.id to "52"), writes) }
        }
    }

    @Test
    fun ambiguousResponseOnlyAllowsCheckingBeforeAnExplicitRetry() {
        rows = listOf(original)
        mounted {
            openQuotes()
            prompt()
            onNodeWithTag("quotes.confirm").performClick()
            runOnIdle {
                response.completeExceptionally(TackleException.NetworkException(IllegalStateException("Disconnected")))
                reads.clear()
            }
            onNodeWithTag("quotes.retry.52").assertDoesNotExist()
            onNodeWithTag("quotes.check.52").performClick()
            onNodeWithTag("quotes.retry.52").assertIsDisplayed()
            runOnIdle {
                assertTrue("52" in reads)
                assertEquals(listOf(original.id to "52"), writes)
            }
        }
    }

    @Test
    fun disposedDialogCannotSendInCurrentSession() {
        rows = listOf(original)
        mounted { root ->
            openQuotes()
            prompt()
            val stale = onNodeWithTag("quotes.confirm").action()
            val before = reads.toList()
            runOnIdle {
                root.onBack()
                root.onBack()
            }
            runOnIdle {
                assertTrue(root.childStack.value.active.instance is RootComponent.Child.Main)
                stale()
                assertEquals(before, reads)
                assertTrue(writes.isEmpty())
            }
        }
    }

    @Test
    fun capturedConfirmationCannotWriteAfterAccountSwitchOrDisposal() {
        rows = listOf(original)
        mounted { root ->
            openQuotes()
            prompt()
            val stale = onNodeWithTag("quotes.confirm").action()
            runOnIdle {
                account.ownId = "switched"
                stale()
                assertTrue(writes.isEmpty())
                account.ownId = credentials.id
                root.onBack()
                root.onBack()
            }
            runOnIdle {
                assertTrue(root.childStack.value.active.instance is RootComponent.Child.Main)
                stale()
                assertTrue(writes.isEmpty())
            }
        }
    }

    private fun ComposeUiTest.openQuotes(ru: Boolean = false) {
        if (ru) onNodeWithContentDescription("Действия с публикацией").performScrollTo().performClick()
        else trigger().performScrollTo().performClick()
        onNodeWithText(if (ru) "Цитаты" else "Quotes").performScrollTo().performClick()
        onNodeWithTag("quotes.list").assertIsDisplayed()
    }

    private fun ComposeUiTest.prompt() {
        onNodeWithTag("quotes.actions.52").requestFocus().key(Key.Enter)
        onNodeWithText("View post").assertIsFocused().key(Key.DirectionDown)
        onNodeWithText("Revoke quote").assertIsFocused().key(Key.Enter)
        onNodeWithText("Your post will no longer appear in this post by @writer52@remote.example. Their own text will remain.")
            .assertIsDisplayed()
        onNodeWithTag("quotes.cancel").assertIsFocused()
    }

    @Test
    fun filteredSpoilerAndMediaSummariesExcludeProtectedTextInBothTrees() {
        val warning = Filter("1", "Words", listOf(FilterContext.THREAD), null, FilterAction.WARN, emptyList(), emptyList())
        val photo = StatusPreviewStubs.statusWithImageAttachments.mediaAttachments.first().copy(description = "secret alt")
        quotes = listOf(
            quote(51).copy(
                filtered = listOf(FilterResult(warning, emptyList(), emptyList())), spoilerText = "secret warning",
                contentAsPlainText = "secret body @hidden@example.org", mediaAttachments = listOf(photo),
            ),
            quote(52).copy(spoilerText = "Read carefully", contentAsPlainText = "secret CW body", mediaAttachments = listOf(photo)),
            quote(53).copy(contentAsPlainText = "", mediaAttachments = listOf(photo)),
        )
        rows = listOf(original)
        mounted {
            openQuotes()
            for (label in listOf("Hidden by your filters", "Read carefully", "View post")) {
                onNodeWithText(label, useUnmergedTree = true).assertIsDisplayed()
            }
            for (unmerged in listOf(false, true)) {
                for (forbidden in listOf("secret", "hidden@example.org", "Comment", "Original text")) {
                    onNodeWithText(forbidden, substring = true, useUnmergedTree = unmerged).assertDoesNotExist()
                    onNodeWithContentDescription(forbidden, substring = true, useUnmergedTree = unmerged).assertDoesNotExist()
                }
            }
            runOnIdle { assertTrue(writes.isEmpty()) }
        }
    }

    @Test
    fun narrowSheetAndLargeTypeKeepActionsAndAddressAccessible() {
        rows = listOf(original)
        for (ru in listOf(false, true)) {
            val name = if (ru) "Очень длинное имя пользователя" else "A very long member name"
            val body = "$name ".repeat(20).trim()
            val address = "alexandra@a-long-community-domain.example.org"
            quotes = listOf(quote(51).copy(
                contentAsPlainText = body, account = other.account.copy(displayName = name, acct = address),
            ))
            val language = if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH
            for (dark in listOf(false, true)) {
                mounted(sheet = true, locale = language, dark = dark) {
                    openQuotes(ru)
                    onNodeWithTag("quotes.policy").assertIsDisplayed()
                    val layout = mutableListOf<TextLayoutResult>()
                    onNodeWithText(body, useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layout) }
                    assertEquals(5, layout.single().lineCount)
                    val menu = onNodeWithTag("quotes.actions.51")
                    menu.assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).requestFocus().key(Key.Enter)
                    onNodeWithText(if (ru) "Открыть публикацию" else "View post").assertIsFocused().key(Key.DirectionDown)
                    onNodeWithText(if (ru) "Отозвать цитату" else "Revoke quote").assertIsFocused().key(Key.Enter)
                    val phrase = if (ru) "В публикации @$address" else "in this post by @$address"
                    onNodeWithText(phrase, substring = true, useUnmergedTree = true).assertExists()
                    onNodeWithTag("quotes.cancel").assertIsFocused().key(Key.Tab)
                    onNodeWithTag("quotes.confirm").assertIsFocused().assertIsDisplayed().key(Key.Escape)
                    menu.assertIsFocused()
                    runOnIdle { assertTrue(writes.isEmpty()) }
                }
            }
        }
    }
}
