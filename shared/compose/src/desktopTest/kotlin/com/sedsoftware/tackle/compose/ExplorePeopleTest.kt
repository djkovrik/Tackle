@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.resume
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.compose.preview.readers
import com.sedsoftware.tackle.compose.theme.TackleScreenPreview
import com.sedsoftware.tackle.compose.ui.explore.ExploreTabContent
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.api.DiscoveryApi
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.model.HashTag
import com.sedsoftware.tackle.domain.model.PreviewCard
import com.sedsoftware.tackle.domain.model.Search
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.explore.integration.ExploreTabComponentDefault
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers

class ExplorePeopleTest {
    @Test
    fun englishNarrow() = checkBothThemes(false)

    @Test
    fun russianNarrow() = checkBothThemes(true)

    private fun checkBothThemes(ru: Boolean) {
        val original = Locale.getDefault()
        try {
            Locale.setDefault(if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH)
            for (dark in listOf(false, true)) exercise(ru, dark)
        } finally {
            Locale.setDefault(original)
        }
    }

    private fun androidx.compose.ui.test.ComposeUiTest.checkClear(ru: Boolean, queries: List<String>) {
        val search = onNodeWithTag("explore.query")
        search.requestFocus().performTextInput("clear")
        search.performKeyInput { pressKey(Key.Tab) }
        onNodeWithContentDescription(if (ru) "Очистить запрос" else "Clear search")
            .assertIsFocused().performKeyInput { pressKey(Key.Enter) }
        onNodeWithText("clear").assertDoesNotExist()
        runOnIdle { assertEquals(emptyList(), queries) }
    }

    private fun exercise(ru: Boolean, dark: Boolean) = runSkikoComposeUiTest(
        size = Size(320f, 760f), density = Density(1f, 1.6f),
    ) {
        val lifecycle = LifecycleRegistry()
        val api = PeopleApi()
        val queries = mutableListOf<String>()
        val visible = mutableStateOf(true)
        val component = runOnUiThread {
            lifecycle.resume()
            ExploreTabComponentDefault(
                DefaultComponentContext(lifecycle), DefaultStoreFactory(),
                {
                    queries += it.query
                    Search(emptyList(), emptyList(), emptyList())
                },
                api, { 1 }, TestDispatchers,
            ) { if (it is ComponentOutput.SingleStatus.AuthorRequested) visible.value = false }
        }
        val tags = if (ru) "Теги" else "Tags"
        val people = if (ru) "Люди" else "People"
        val directory = if (ru) "Каталог" else "Directory"
        val local = if (ru) "Только местные" else "Local only"
        val recent = if (ru) "Новые аккаунты" else "New accounts"
        val reset = if (ru) "Сбросить" else "Reset"
        val apply = if (ru) "Применить" else "Apply"
        val filters = "directory.filters"
        try {
            setContent {
                val pages = rememberSaveableStateHolder()
                if (visible.value) pages.SaveableStateProvider("explore") {
                    TackleScreenPreview(darkTheme = dark) { ExploreTabContent(component) }
                }
            }
            onNode(hasText(tags) and hasClickAction()).assertIsSelected().requestFocus().performKeyInput { pressKey(Key.DirectionRight) }
            onNodeWithText(if (ru) "Посты" else "Posts").assertIsSelected().performKeyInput { pressKey(Key.DirectionRight) }
            onNodeWithText(if (ru) "Ссылки" else "Links").assertIsSelected().performKeyInput { pressKey(Key.DirectionRight) }
            onNodeWithText(people).assertIsSelected().assertIsDisplayed()
            onNodeWithText(if (ru) "Кого читать" else "Who to follow").assertIsSelected()
            onNodeWithTag(filters).assertDoesNotExist()
            onNodeWithText(directory).performClick()
            onNodeWithTag(filters).performClick()
            onNodeWithText(local).performScrollTo().performClick()
            onNodeWithText(recent).performScrollTo().performClick()
            onNodeWithText(reset).performScrollTo().performClick()
            onNodeWithText(if (ru) "Отмена" else "Cancel").performScrollTo().performClick()
            onNodeWithTag(filters).assertIsFocused().performClick()
            onNodeWithText(local).performScrollTo().requestFocus().performKeyInput { pressKey(Key.Escape) }
            onNodeWithTag(filters).assertIsFocused().performClick()
            onNodeWithText(local).performScrollTo().performClick()
            onNodeWithText(recent).performScrollTo().performClick()
            runOnIdle { assertEquals(listOf(false to true), api.calls) }
            onNodeWithText(apply).performScrollTo().performClick()
            onNodeWithTag(filters).assertIsFocused()
            onNodeWithContentDescription(if (ru) "Изменено: 2" else "Changed: 2", substring = true).assertIsDisplayed()
            onNodeWithTag(filters).performClick()
            onNodeWithText(reset).performScrollTo().performClick()
            onNodeWithText(if (ru) "Отмена" else "Cancel").performScrollTo().performClick()
            onNodeWithTag("people.list").performScrollToIndex(8)
            val row = "reactions.row.9"
            val position = onNodeWithTag(row).getUnclippedBoundsInRoot().top
            onNodeWithTag(row).performClick()
            onNodeWithTag("people.list").assertDoesNotExist()
            runOnIdle { visible.value = true }
            onNodeWithTag(row).assertIsFocused()
            assertEquals(position, onNodeWithTag(row).getUnclippedBoundsInRoot().top)
            onNodeWithText(people).requestFocus().performKeyInput { pressKey(Key.MoveHome) }
            onNode(hasText(tags) and hasClickAction()).assertIsSelected().performKeyInput { pressKey(Key.MoveEnd) }
            onNodeWithText(directory).assertIsSelected()
            val search = onNodeWithTag("explore.query")
            checkClear(ru, queries)
            search.requestFocus().performTextInput("river")
            search.performKeyInput { pressKey(Key.Enter) }
            runOnIdle {
                assertEquals(listOf("river"), queries)
                visible.value = false
            }
            onNodeWithTag("explore.query").assertDoesNotExist()
            runOnIdle { visible.value = true }
            onNodeWithText("river").assertIsDisplayed()
            search.requestFocus().performTextClearance()
            onNodeWithText(directory).assertIsSelected()
            assertEquals(position, onNodeWithTag(row).getUnclippedBoundsInRoot().top)
            runOnIdle { assertEquals(listOf(false to true, true to false), api.calls) }
        } finally {
            runOnUiThread { lifecycle.destroy() }
        }
    }

    private object TestDispatchers : TackleDispatchers {
        override val main = Dispatchers.Unconfined
        override val io = Dispatchers.Unconfined
        override val unconfined = Dispatchers.Unconfined
    }

    private class PeopleApi : DiscoveryApi {
        val calls = mutableListOf<Pair<Boolean, Boolean>>()
        override suspend fun getTrendingTags(offset: Int, limit: Int) = emptyList<HashTag>()
        override suspend fun getTrendingStatuses(offset: Int, limit: Int) = emptyList<Status>()
        override suspend fun getTrendingLinks(offset: Int, limit: Int) = emptyList<PreviewCard>()
        override suspend fun getSuggestions(limit: Int) = readers
        override suspend fun getDirectory(offset: Int, limit: Int, local: Boolean, active: Boolean) =
            List(18) { readers.first().copy(id = it.toString()) }.also { calls.add(local to active) }

        override suspend fun dismissSuggestion(accountId: String): Nothing = error("Unexpected dismiss")
        override suspend fun getLinkTimeline(url: String, maxId: String?, limit: Int): Nothing = error("Unexpected timeline")
        override suspend fun getTag(name: String): Nothing = error("Unexpected tag")
        override suspend fun followTag(name: String): Nothing = error("Unexpected follow")
        override suspend fun unfollowTag(name: String): Nothing = error("Unexpected unfollow")
        override suspend fun getFollowedTags(maxId: String?, limit: Int): Nothing = error("Unexpected tags")
    }
}

class PeopleRootTest : PostCommandsFixture() {
    private var replacement: Credentials? = null
    override val credentials get() = replacement ?: super.credentials
    private var holdFirst = false
    private val offsets = mutableListOf<Int>()
    private val profiles = mutableListOf<String>()
    private val pending = kotlinx.coroutines.CompletableDeferred<Unit>()

    override fun authorizedApi(default: com.sedsoftware.tackle.domain.api.AuthorizedApi) =
        object : com.sedsoftware.tackle.domain.api.AuthorizedApi by super.authorizedApi(default) {
            override suspend fun getAccount(id: String) = other.account.copy(id = id).also { profiles += id }
        }

    private val dismissed = mutableListOf<String>()

    override fun discoveryApi(default: DiscoveryApi) = object : DiscoveryApi by default {
        override suspend fun getSuggestions(limit: Int) = listOf(other.account)
        override suspend fun dismissSuggestion(accountId: String) {
            dismissed += accountId
            pending.await()
        }
        override suspend fun getDirectory(offset: Int, limit: Int, local: Boolean, active: Boolean) =
            List(limit) { other.account.copy(id = (100 + offset + it).toString()) }.also {
                offsets += offset
                if (holdFirst) pending.await()
                if (offset == 40 && offsets.size == 3) pending.await()
            }
    }

    @Test
    fun hidingSuggestionProtectsExitUntilFailure() = mounted { root ->
        onNodeWithContentDescription("Explore").performClick()
        onNodeWithText("People").performClick()
        runOnIdle {
            val main = (root.childStack.value.active.instance as com.sedsoftware.tackle.root.RootComponent.Child.Main).component
            val tab = main.childStack.value.active.instance as com.sedsoftware.tackle.main.MainComponent.Child.ExploreTab
            tab.component.discovery.onDismissSuggestion(other.account.id)
            root.assertSavingTwice()
            pending.completeExceptionally(IllegalStateException("offline"))
        }
        runOnIdle {
            root.assertNoQueuedExit()
            assertEquals(listOf(other.account.id), dismissed)
        }
    }

    @Test
    fun directoryChoiceIsProtectedUntilRevertedWithoutApplying() = mounted { root ->
        onNodeWithContentDescription("Explore").performClick()
        onNodeWithText("People").performClick()
        onNodeWithText("Directory").performClick()
        onNodeWithTag("directory.filters").performClick()
        val local = onNodeWithText("Local only")
        local.performClick()
        runOnIdle { root.windowClose.request { error("lost filters") } }
        onNodeWithText("Changes to the directory filters will be lost.").assertIsDisplayed()
        onNodeWithText("Stay").assertIsFocused().performClick()
        onNodeWithText("All servers").performClick()
        var exits = 0
        runOnIdle {
            root.windowClose.request { exits++ }
            assertEquals(1, exits)
            assertEquals(listOf(0), offsets)
        }
    }

    @Test
    fun replacingRootDuringDirectoryLoadStartsWithFreshSuggestions() {
        holdFirst = true
        mounted {
            onNodeWithContentDescription("Explore").performClick()
            onNodeWithText("People").performClick()
            onNodeWithText("Directory").performClick()
            onNodeWithTag("directory.filters").performClick()
            onNodeWithText("Local only").performClick()
            runOnIdle { assertEquals(listOf(0), offsets) }
        }
        replacement = Credentials("8", "replacement", "next")
        holdFirst = false
        mounted {
            onNodeWithContentDescription("Explore").performClick()
            runOnIdle { pending.complete(Unit) }
            onNodeWithText("Tags").assertIsSelected()
            onNodeWithText("People").performClick()
            onNodeWithText("Who to follow").assertIsSelected()
            onNodeWithTag("directory.filters").assertDoesNotExist()
            onNodeWithText("Retry").assertDoesNotExist()
            onNodeWithText("Local only").assertDoesNotExist()
            onNodeWithTag("reactions.row.100").assertDoesNotExist()
            runOnIdle { assertEquals(listOf(0), offsets) }
        }
    }

    @Test
    fun directoryProfileBackAndInterruptedAppendKeepPageTwo() = mounted {
        onNodeWithContentDescription("Explore").performClick()
        onNodeWithText("People").performClick()
        onNodeWithText("Who to follow").assertIsSelected()
        onNodeWithText("Directory").performClick()
        val list = onNodeWithTag("people.list")
        list.performScrollToIndex(20)
        onNodeWithText("Load more").performClick()
        list.performScrollToIndex(40)
        onNodeWithText("Load more").performClick()
        list.performScrollToIndex(20)
        list.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.ScrollBy) { it(0f, 17f) }
        val anchor = onNodeWithTag("reactions.row.120")
        val y = anchor.getUnclippedBoundsInRoot().top
        onNodeWithText("Tags").performClick()
        onNodeWithText("People").performClick()
        onNodeWithText("Directory").assertIsSelected()
        assertEquals(y, anchor.getUnclippedBoundsInRoot().top)
        val row = onNodeWithTag("reactions.row.122")
        row.requestFocus().performKeyInput { pressKey(Key.Enter) }
        onNodeWithContentDescription("Close screen").performClick()
        row.assertIsFocused()
        assertEquals(y, anchor.getUnclippedBoundsInRoot().top)
        onNodeWithContentDescription("Home").performClick()
        onNodeWithContentDescription("Explore").performClick()
        assertEquals(y, anchor.getUnclippedBoundsInRoot().top)
        list.performScrollToIndex(40)
        onNodeWithText("Load more").performClick()
        runOnIdle {
            assertEquals(listOf("122"), profiles)
            assertEquals(listOf(0, 20, 40, 40), offsets)
        }
    }
}
