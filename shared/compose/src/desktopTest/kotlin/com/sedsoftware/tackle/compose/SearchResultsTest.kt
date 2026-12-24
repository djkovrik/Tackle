@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class, com.arkivanov.decompose.ExperimentalDecomposeApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.requestFocus
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.AccountCollection
import com.sedsoftware.tackle.domain.model.HashTag
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.Relationship
import com.sedsoftware.tackle.domain.model.SafetyRelationship
import com.sedsoftware.tackle.domain.model.Search
import com.sedsoftware.tackle.domain.model.SearchRequestBundle
import com.sedsoftware.tackle.domain.model.StatusContext
import com.sedsoftware.tackle.root.RootComponent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

class SearchResultsTest : PostCommandsFixture() {
    private val requests = mutableListOf<SearchRequestBundle>()
    private val opened = mutableListOf<String>()
    private val empty = Search(emptyList(), emptyList(), emptyList())
    private var answer: suspend (SearchRequestBundle) -> Search = { empty }
    private val people = List(40) { other.account.copy(id = "1$it", acct = "reader$it@example.org", avatarStatic = "") }
    private val posts = List(20) { other.copy(id = "2$it", contentAsPlainText = "River $it") }

    override fun testSettings(instance: Instance, own: Account): TackleSettings {
        val base = super.testSettings(instance, own)
        account = object : TackleSettings by base {
            override var token = base.token
        }
        return account
    }

    override fun authorizedApi(default: AuthorizedApi) = object : AuthorizedApi by super.authorizedApi(default) {
        override suspend fun search(bundle: SearchRequestBundle): Search {
            requests += bundle
            return answer(bundle)
        }

        override suspend fun getRelationships(ids: List<String>) = ids.map { Relationship(it, following = true) }
        override suspend fun getSafetyRelationship(id: String) = SafetyRelationship(id, false, false, false, false)
        override suspend fun getAccount(id: String) = people.single { it.id == id }.also { opened += id }
        override suspend fun getStatus(id: String) = posts.single { it.id == id }.also { opened += id }
        override suspend fun getStatusContext(id: String) = StatusContext(emptyList(), emptyList())
    }

    private fun ComposeUiTest.start(type: String? = null) {
        onNodeWithContentDescription("Explore").performClick()
        val field = onNodeWithTag("explore.query")
        field.requestFocus().performTextInput("river")
        if (type != null) onNodeWithText(type).performClick()
        field.requestFocus().key(Key.Escape)
        onNodeWithText("river").assertIsDisplayed()
        onNodeWithText(type ?: "All").assertIsSelected()
        runOnIdle { assertTrue(requests.isEmpty()) }
        field.requestFocus().key(Key.Enter)
    }

    @Test
    fun allShowsTwoVisibleMatchesInOrderAndEveryCollection() {
        val tags = List(3) { HashTag("tag$it", "", emptyList(), false, true, true, false) }
        val groups = List(3) { AccountCollection("$it", "2", "Club $it") }
        answer = { Search(people.take(3), posts.take(3), tags, groups) }
        mounted(version = 10) {
            start()
            val ids = listOf("reactions.row.10", "reactions.row.11", "tag-tag0", "tag-tag1", "post-20", "post-21")
            val positions = ids.map { onNodeWithTag(it).assertIsDisplayed().getUnclippedBoundsInRoot().top }
            assertEquals(positions.sorted(), positions)
            listOf("reactions.row.12", "post-22", "tag-tag2").forEach { onNodeWithTag(it).assertDoesNotExist() }
            groups.forEach { onNodeWithText(it.name).assertIsDisplayed() }
            listOf("People", "Tags", "Posts").forEach { onNodeWithContentDescription("All · $it").assertIsDisplayed() }
            onNodeWithContentDescription("All · Collections").assertDoesNotExist()
            onNodeWithContentDescription("All · People").performClick()
            onNodeWithText("People").assertIsSelected().assertIsFocused()
            onNodeWithTag("reactions.row.12").assertIsDisplayed()
            onNodeWithText("Club 0").assertDoesNotExist()
            assertEquals(listOf(null, "accounts"), requests.map { it.type })
            assertEquals(listOf("river", "river"), requests.map { it.query })
        }
    }

    @Test
    fun noContinuationForAnExactPairOrSpeculativePostOffset() = mounted {
        answer = { empty.copy(accounts = people.take(2), statuses = posts.take(2)) }
        start()
        onNodeWithTag("post-21").assertIsDisplayed()
        onNodeWithTag("reactions.row.11").assertIsDisplayed()
        onNodeWithText("Tags").assertIsDisplayed()
        onNodeWithText("Collections").assertDoesNotExist()
        listOf("People", "Posts", "Tags").forEach { onNodeWithContentDescription("All · $it").assertDoesNotExist() }
        onNodeWithText("Load more").assertDoesNotExist()
    }

    @Test
    fun explicitRetryAndProfileReturnPreservePageTwoAndPartialOffset() = mounted(dark = true) {
        val retry = CompletableDeferred<Search>()
        answer = {
            when (requests.size) {
                1 -> empty.copy(accounts = people.take(20))
                2 -> throw TackleException.RemoteServerException(null, 503, null)
                3 -> retry.await()
                else -> empty.copy(accounts = people.drop(20))
            }
        }
        start("People")
        val list = onNodeWithTag("search.results")
        list.performScrollToIndex(20)
        onNodeWithText("Load more").performClick()
        list.performScrollToIndex(20)
        onNodeWithText("Couldn’t load more results").assertIsDisplayed()
        onNodeWithText("river").assertIsDisplayed()
        onNodeWithTag("reactions.row.119").assertIsDisplayed()
        val again = onNodeWithText("Retry").action()
        runOnIdle {
            assertEquals(2, requests.size)
            again()
            again()
            assertEquals(listOf(null, 20, 20), requests.map { it.offset })
            assertEquals(requests[1], requests[2])
            retry.completeExceptionally(TackleException.RemoteServerException(null, 503, null))
        }
        onNodeWithText("Couldn’t load more results").assertIsDisplayed()
        onNodeWithTag("reactions.row.119").assertIsDisplayed()
        runOnIdle { assertEquals(3, requests.size) }
        onNodeWithText("Retry").performScrollTo().assertIsDisplayed().performClick()
        runOnIdle {
            assertEquals(listOf(null, 20, 20, 20), requests.map { it.offset })
            assertEquals(requests[1], requests[3])
        }
        checkReturn("People", 20, "reactions.row.120", "reactions.row.122")
        runOnIdle {
            assertEquals(listOf("122"), opened)
            assertEquals(4, requests.size)
        }
    }

    @Test
    fun shorterWindowRestoresClippedAnchorWithoutStealingFocusOnLaterScroll() {
        val height = mutableStateOf(1200.dp)
        answer = { empty.copy(accounts = people.take(20)) }
        mounted(wrap = { content -> Box(Modifier.height(height.value)) { content() } }) {
            start("People")
            val list = onNodeWithTag("search.results")
            list.performScrollToIndex(3)
            list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 17f) }
            val first = onNodeWithTag("reactions.row.13")
            val y = first.getUnclippedBoundsInRoot().top
            assertTrue(y < list.getUnclippedBoundsInRoot().top)
            val target = onNodeWithTag("reactions.row.112")
            target.requestFocus().key(Key.Enter)
            list.assertDoesNotExist()
            runOnIdle { height.value = 500.dp }
            onNodeWithContentDescription("Close screen").performClick()
            assertEquals(y, first.getUnclippedBoundsInRoot().top)
            onNodeWithTag("reactions.row.14").requestFocus().key(Key.Tab)
            onNodeWithTag("reactions.row.15").assertIsFocused()
            list.performScrollToIndex(12)
            target.assertIsDisplayed().assertIsNotFocused()
            runOnIdle { assertEquals(1, requests.size) }
        }
    }

    @Test
    fun readerMenuOpensReactionsForTheSelectedPost() = mounted { root ->
        answer = { empty.copy(statuses = posts.take(1)) }
        start("Posts")
        onNodeWithTag("post-20").performClick()
        onNodeWithText("Selected post").assertIsDisplayed()
        openReaderReactions(root, posts.first().id)
        assertEquals(listOf(posts.first().id), opened)
    }

    @Test
    fun threadReturnKeepsClippedPostAndFilter() = mounted(sheet = true) { root ->
        answer = { empty.copy(statuses = posts) }
        start("Posts")
        val main = runOnIdle { (root.childStack.value.active.instance as RootComponent.Child.Main).component }
        checkReturn("Posts", 5, "post-25", "post-27") { main.removeStatus(posts.first().id) }
        runOnIdle {
            assertEquals(listOf("27"), opened)
            assertEquals("statuses", requests.single().type)
        }
    }

    private fun ComposeUiTest.checkReturn(
        type: String,
        index: Int,
        first: String,
        target: String,
        whileAway: () -> Unit = {},
    ) {
        val list = onNodeWithTag("search.results")
        list.performScrollToIndex(index)
        list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 17f) }
        val anchor = onNodeWithTag(first)
        val bounds = anchor.getUnclippedBoundsInRoot()
        val top = list.getUnclippedBoundsInRoot().top
        assertTrue(bounds.top < top && bounds.bottom > top)
        val row = onNodeWithTag(target)
        row.requestFocus().key(Key.Enter)
        list.assertDoesNotExist()
        runOnIdle { whileAway() }
        onNodeWithContentDescription("Close screen").performClick()
        onNodeWithText("river").assertIsDisplayed()
        onNodeWithText(type).assertIsSelected()
        row.assertIsFocused()
        assertEquals(bounds.top, anchor.getUnclippedBoundsInRoot().top)
        onNodeWithContentDescription("Home").performClick()
        onNodeWithContentDescription("Explore").performClick()
        assertEquals(bounds.top, anchor.getUnclippedBoundsInRoot().top)
    }

    @Test
    fun changingFilterThenEditingRejectsBothLateCompletions() = mounted {
        val first = CompletableDeferred<Search>()
        val second = CompletableDeferred<Search>()
        answer = {
            when (requests.size) {
                1 -> withContext(NonCancellable) { first.await() }
                2 -> withContext(NonCancellable) { second.await() }
                else -> empty.copy(accounts = people.takeLast(1))
            }
        }
        start()
        onNodeWithText("People").performClick()
        val field = onNodeWithTag("explore.query")
        field.requestFocus().performTextReplacement("trail")
        runOnIdle { assertEquals(2, requests.size) }
        field.key(Key.Enter)
        runOnIdle {
            first.complete(empty.copy(accounts = people.take(1)))
            second.completeExceptionally(TackleException.RemoteServerException(null, 401, null))
        }
        onNodeWithText("trail").assertIsDisplayed()
        onNodeWithText("People").assertIsSelected()
        onNodeWithTag("reactions.row.139").assertIsDisplayed()
        onNodeWithTag("reactions.row.10").assertDoesNotExist()
        onNodeWithText("Retry").assertDoesNotExist()
        runOnIdle { assertEquals(listOf("river", "river", "trail"), requests.map { it.query }) }
    }

    @Test
    fun accountChangeRejectsCapturedRowAndClearsResults() = mounted {
        answer = { empty.copy(accounts = people.take(1)) }
        start("People")
        val click = onNodeWithTag("reactions.row.10").action()
        runOnIdle {
            account.ownId = "new-owner"
            click()
            assertTrue(opened.isEmpty())
        }
        onNodeWithText("river").assertDoesNotExist()
        onNodeWithTag("reactions.row.10").assertDoesNotExist()
        onNodeWithText("Tags").assertIsSelected()
    }

    @Test
    fun tokenReplacementDropsPendingPageAndOldRows() = mounted {
        val pending = CompletableDeferred<Search>()
        answer = { if (it.offset == null) empty.copy(accounts = people.take(20)) else pending.await() }
        start("People")
        onNodeWithTag("search.results").performScrollToIndex(20)
        onNodeWithText("Load more").performClick()
        runOnIdle {
            account.token = "replacement"
            pending.complete(empty.copy(accounts = people.drop(20)))
        }
        onNodeWithText("river").assertDoesNotExist()
        onNodeWithTag("search.results").assertDoesNotExist()
        runOnIdle { assertEquals(2, requests.size) }
    }
}
