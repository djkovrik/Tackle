@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
@file:Suppress("MagicNumber")

package com.sedsoftware.tackle.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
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
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.SessionRevisionSource
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.Filter
import com.sedsoftware.tackle.domain.model.FilterKeyword
import com.sedsoftware.tackle.domain.model.FilterStatus
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.root.RootComponent.Child
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow

class FiltersNavigationTest : PostCommandsFixture() {
    private val post = FilterStatus("rule-01", "114905718401624579")
    private val words = listOf(FilterKeyword("w1", "recap", true), FilterKeyword("w2", "trailer", false))
    private val empty = Filter("0001", "Finale", listOf(FilterContext.HOME), null, FilterAction.WARN, emptyList(), emptyList())
    private var details = listOf(
        empty.copy(statuses = listOf(post)),
        empty.copy(id = "0002", keywords = words),
        empty.copy(id = "0003", keywords = words, statuses = listOf(post, FilterStatus("rule-02", "721"))),
        empty.copy(id = "0004"),
    )
    private val reads = mutableListOf<String>()
    private val removed = mutableListOf<String>()
    private var failList = false
    private var failOpen = false
    private var pending: CompletableDeferred<Filter>? = null

    override fun testSettings(instance: Instance, own: Account): TackleSettings {
        val base = super.testSettings(instance, own)
        account = object : TackleSettings by base, SessionRevisionSource {
            override val sessionRevision = MutableStateFlow(0L)
            override var token = base.token
                set(value) {
                    field = value
                    sessionRevision.value++
                }
        }
        return account
    }

    override fun authorizedApi(default: AuthorizedApi) = object : AuthorizedApi by super.authorizedApi(default) {
        override suspend fun getFilters(): List<Filter> {
            reads += "catalog"
            check(!failList)
            // Identical titles, deliberately stale counts.
            return details.map { it.copy(keywords = words, statuses = emptyList()) }
        }

        override suspend fun getFilter(id: String): Filter {
            reads += id
            check(!failOpen)
            return pending?.await() ?: details.single { it.id == id }
        }

        override suspend fun deleteFilterStatus(id: String) {
            removed += id
        }
    }

    @Test
    fun actualRulesSetInitialTabAndCountsOnEveryOpen() = mounted { root ->
        catalog()
        val cases = listOf(0 to 1, 2 to 0, 2 to 2, 0 to 0)
        for ((index, counts) in cases.withIndex()) {
            val filter = details[index]
            onNodeWithTag("filters.row.${filter.id}").performScrollTo().performClick()
            val keywords = onNodeWithText("Keywords (${counts.first})")
            val posts = onNodeWithText("Posts (${counts.second})")
            if (index == 0) {
                posts.assertIsSelected()
                keywords.assertIsNotSelected()
                onNodeWithText(post.statusId).assertIsDisplayed()
            } else {
                keywords.assertIsSelected()
                posts.assertIsNotSelected()
                if (counts.first > 0) {
                    onNodeWithText("recap").assertIsDisplayed()
                    onNodeWithText("Whole words only").assertIsDisplayed()
                } else {
                    onNodeWithText("No rules yet.", substring = true).assertIsDisplayed()
                }
                posts.requestFocus().key(Key.Enter)
                posts.assertIsSelected()
            }
            runOnIdle {
                val component = assertIs<Child.Filters>(root.childStack.value.active.instance).component
                assertEquals(filter, component.model.value.selected)
                assertTrue(systemBack.back())
            }
            onNodeWithTag("filters.row.${filter.id}").assertIsFocused()
        }
        assertEquals(listOf("catalog", "0001", "0002", "0003", "0004"), reads)
    }

    @Test
    fun listAndDetailRetryStayDistinctAcrossRepeatedFailureAndDelayedSuccess() = mounted { root ->
        failList = true
        catalog()
        val retry = onNodeWithTag("filters.retry")
        val reload = retry.assertIsFocused().action()
        failList = false
        retry.key(Key.Enter)
        failOpen = true
        val row = onNodeWithTag("filters.row.0003")
        row.performClick()
        row.assertIsDisplayed()
        val oldRetry = retry.assertIsFocused().action()
        retry.key(Key.Enter)
        retry.assertIsFocused()
        val gate = CompletableDeferred<Filter>()
        failOpen = false
        pending = gate
        val repeat = retry.action()
        runOnIdle {
            reload()
            oldRetry()
            repeat()
            repeat()
        }
        retry.assertDoesNotExist()
        runOnIdle {
            assertEquals(listOf("catalog", "catalog", "0003", "0003", "0003"), reads)
            gate.complete(details[2])
        }
        onNodeWithText("Keywords (2)").assertIsSelected()
        onNodeWithText("Posts (2)").assertIsNotSelected()
        runOnIdle { root.onBack() }
        row.assertIsFocused()
        runOnIdle {
            repeat()
            assertEquals(5, reads.size)
            assertTrue(assertIs<Child.Filters>(root.childStack.value.active.instance).component.model.value.atRoot)
        }
    }

    @Test
    fun partlyClippedRowRetainsItsExactOffsetAndFocusThroughResizeAndRetry() {
        val width = mutableStateOf(480.dp)
        details = List(40) { empty.copy(id = "0$it", title = "Summer festival highlights and interviews", statuses = listOf(post)) }
        mounted(wrap = { content -> Box(Modifier.width(width.value)) { content() } }) { root ->
            catalog()
            val list = onNodeWithTag("filters.catalog").performScrollToIndex(12)
            list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 17f) }
            val row = onNodeWithTag("filters.row.011")
            val clipped = row.getUnclippedBoundsInRoot()
            val top = list.getUnclippedBoundsInRoot().top
            assertTrue(clipped.top < top && clipped.bottom > top)
            failOpen = true
            row.performTouchInput { click() }
            failOpen = false
            onNodeWithTag("filters.retry").assertIsFocused().key(Key.Enter)
            onNodeWithText("Posts (1)").assertIsSelected()
            runOnIdle { width.value = 320.dp }
            runOnIdle { root.onBack() }
            assertEquals(clipped.top, row.assertIsFocused().getUnclippedBoundsInRoot().top)
            runOnIdle { width.value = 480.dp }
            assertEquals(clipped.top, row.assertIsFocused().getUnclippedBoundsInRoot().top)
            assertEquals(listOf("catalog", "011", "011"), reads)
        }
    }

    @Test
    fun bottomClippedOriginAndSeparateTopAnchorSurviveBack() {
        val height = mutableStateOf(1200.dp)
        details = List(40) { empty.copy(id = "0$it", statuses = listOf(post)) }
        mounted(wrap = { content -> Box(Modifier.height(height.value)) { content() } }) {
            catalog()
            val list = onNodeWithTag("filters.catalog").performScrollToIndex(10)
            list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 17f) }
            val anchor = onNodeWithTag("filters.row.09")
            val row = onNodeWithTag("filters.row.012")
            val bottom = row.getUnclippedBoundsInRoot().bottom
            runOnIdle { height.value = bottom - 20.dp }
            val top = anchor.getUnclippedBoundsInRoot().top
            val viewport = list.getUnclippedBoundsInRoot()
            assertTrue(top < viewport.top && row.getUnclippedBoundsInRoot().top < viewport.bottom && bottom > viewport.bottom)
            row.performTouchInput { click() }
            onNodeWithText("Posts (1)").assertIsSelected()
            onNodeWithContentDescription("Close screen").performClick()
            assertEquals(bottom, row.assertIsFocused().getUnclippedBoundsInRoot().bottom)
            assertEquals(top, anchor.getUnclippedBoundsInRoot().top)
            assertEquals(listOf("catalog", "012"), reads)
        }
    }

    @Test
    fun shorterWindowKeepsAnchorAndDoesNotStealFocusWhenOldRowBecomesVisible() {
        val height = mutableStateOf(1200.dp)
        details = List(40) { empty.copy(id = "0$it", statuses = listOf(post)) }
        mounted(wrap = { content -> Box(Modifier.height(height.value)) { content() } }) { root ->
            catalog()
            val list = onNodeWithTag("filters.catalog").performScrollToIndex(8)
            list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 17f) }
            val anchor = onNodeWithTag("filters.row.07")
            val y = anchor.getUnclippedBoundsInRoot().top
            val row = onNodeWithTag("filters.row.014")
            row.requestFocus().key(Key.Enter)
            onNodeWithText("Posts (1)").assertIsSelected()
            runOnIdle { height.value = 410.dp }
            mainClock.autoAdvance = false
            try {
                runOnUiThread { root.onBack() }
                repeat(2) { mainClock.advanceTimeByFrame() }
                runOnUiThread { height.value = 320.dp }
                repeat(8) { mainClock.advanceTimeByFrame() }
            } finally {
                mainClock.autoAdvance = true
            }
            assertEquals(y, anchor.getUnclippedBoundsInRoot().top)
            val nearest = onNodeWithTag("filters.row.010").assertIsDisplayed()
            val bounds = nearest.getUnclippedBoundsInRoot()
            val bottom = list.getUnclippedBoundsInRoot().bottom
            assertTrue(bounds.top < bottom && bounds.bottom > bottom)
            nearest.assertIsFocused().key(Key.Tab)
            list.performScrollToIndex(15)
            row.assertIsDisplayed().assertIsNotFocused()
        }
    }

    @Test
    fun narrowKeyboardTargetsWorkInBothLocalesAndThemes() {
        for (ru in listOf(false, true)) for (dark in listOf(false, true)) {
            mounted(sheet = true, locale = if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH, dark = dark) {
                catalog(ru)
                val row = onNodeWithTag("filters.row.0001")
                row.assertHeightIsAtLeast(48.dp).requestFocus().key(Key.Enter)
                val posts = onNodeWithText(if (ru) "Посты (1)" else "Posts (1)")
                val wordsTab = onNodeWithText(if (ru) "Слова (0)" else "Keywords (0)")
                posts.assertIsSelected().assertHeightIsAtLeast(48.dp)
                wordsTab.assertHeightIsAtLeast(48.dp).requestFocus().key(Key.Enter)
                wordsTab.assertIsSelected()
                posts.requestFocus().key(Key.Enter)
                val bounds = onNodeWithText(post.statusId).performScrollTo().assertIsDisplayed().getUnclippedBoundsInRoot()
                assertTrue(bounds.left >= 0.dp && bounds.right <= 320.dp)
                val label = if (ru) "Убрать «${post.statusId}» из фильтра" else "Remove “${post.statusId}” from this filter"
                onNodeWithContentDescription(label).assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).requestFocus()
                    .assertIsFocused()
                runOnIdle { assertTrue(systemBack.back()) }
                row.assertIsFocused()
            }
        }
    }

    @Test
    fun removingLastPostUsesRuleIdAndStaysOnPosts() = mounted {
        catalog()
        onNodeWithTag("filters.row.0001").performClick()
        onNodeWithContentDescription("Remove “${post.statusId}” from this filter").performClick()
        assertTrue(removed.isEmpty())
        onNodeWithText("Delete").performClick()
        onNodeWithText("Posts (0)").assertIsSelected()
        onNodeWithText("No rules yet.", substring = true).assertIsDisplayed()
        assertEquals(listOf(post.id), removed)
    }

    @Test
    fun restoredTokenCannotRevealPendingDetailOrReuseCatalogActions() = mounted { root ->
        val gate = CompletableDeferred<Filter>()
        pending = gate
        catalog()
        val row = onNodeWithTag("filters.row.0001")
        val stale = row.action()
        row.performClick()
        runOnIdle {
            account.token = "other"
            account.token = credentials.token
            stale()
            gate.complete(details.first())
        }
        onNodeWithText(post.statusId, useUnmergedTree = true).assertDoesNotExist()
        onNodeWithText("Finale", useUnmergedTree = true).assertDoesNotExist()
        runOnIdle {
            stale()
            val model = assertIs<Child.Filters>(root.childStack.value.active.instance).component.model.value
            assertTrue(model.expiredSession && model.filters.isEmpty() && model.selected == null)
            assertEquals(listOf("catalog", "0001"), reads)
        }
    }

    @Test
    fun restoredSessionCannotConfirmOrRevealPreviouslyLoadedRules() = mounted {
        catalog()
        onNodeWithTag("filters.row.0001").performClick()
        onNodeWithContentDescription("Remove “${post.statusId}” from this filter").performClick()
        val stale = onNodeWithText("Delete").action()
        runOnIdle {
            account.token = "other"
            account.token = credentials.token
            stale()
        }
        for (raw in listOf(false, true)) {
            onNodeWithText(post.statusId, substring = true, useUnmergedTree = raw).assertDoesNotExist()
            onNodeWithContentDescription(post.statusId, substring = true, useUnmergedTree = raw).assertDoesNotExist()
            onNodeWithText("Delete", useUnmergedTree = raw).assertDoesNotExist()
        }
        runOnIdle {
            stale()
            assertTrue(removed.isEmpty())
        }
    }

    @Test
    fun discardReturnsToChosenTabAndEscapeRestoresCatalogFocus() = mounted {
        catalog()
        val row = onNodeWithTag("filters.row.0003")
        row.requestFocus().key(Key.Enter)
        val stale = onNodeWithText("Add keyword").action()
        val posts = onNodeWithText("Posts (2)")
        val select = posts.action()
        runOnIdle {
            select()
            stale()
        }
        posts.assertIsSelected()
        runOnIdle { stale() }
        onNodeWithText("Add post").performClick()
        runOnIdle { assertTrue(systemBack.back()) }
        onNodeWithText("Discard").performClick()
        posts.assertIsSelected().requestFocus().key(Key.Escape)
        row.assertIsFocused()
        assertEquals(listOf("catalog", "0003"), reads)
    }

    @Test
    fun successfulReadFocusSupportsKeyboardImmediately() = mounted { root ->
        failList = true
        catalog()
        onNodeWithTag("filters.retry").assertIsFocused()
        failList = false
        onNodeWithTag("filters.retry").key(Key.Enter)
        onNodeWithText("New filter").assertIsFocused().key(Key.Enter)
        runOnIdle { root.onBack() }
        onNodeWithText("Discard").performClick()
        val row = onNodeWithTag("filters.row.0001")
        row.requestFocus().key(Key.Enter)
        onNodeWithContentDescription("Close screen").assertIsFocused().key(Key.Escape)
        row.assertIsFocused()
        assertEquals(listOf("catalog", "catalog", "0001"), reads)
    }

    @Test
    fun destroyedBrowserReleasesDataAndCannotActOnReusedIdentifiers() {
        lateinit var stale: () -> Boolean
        lateinit var old: com.sedsoftware.tackle.profile.safety.FiltersComponent
        mounted { root ->
            catalog()
            old = assertIs<Child.Filters>(root.childStack.value.active.instance).component
            stale = onNodeWithTag("filters.row.0001").action()
            runOnIdle { stale() }
            onNodeWithText("Posts (1)").assertIsSelected()
            runOnIdle { root.onBack() }
            runOnIdle { root.onBack() }
            runOnIdle {
                account.token = "other"
                assertTrue(old.model.value.expiredSession)
                assertTrue(old.model.value.filters.isEmpty())
                assertTrue(old.model.value.draft == null && old.model.value.selected == null)
            }
        }
        details = listOf(empty.copy(title = "New session"))
        mounted {
            catalog()
            runOnIdle {
                old.onReload()
                old.onOpen("0001")
                stale()
            }
            onNodeWithText("New session").assertIsDisplayed()
            assertEquals(listOf("catalog", "0001", "catalog"), reads)
        }
    }

    private fun ComposeUiTest.catalog(ru: Boolean = false) {
        onNodeWithContentDescription(if (ru) "Профиль" else "Profile").performClick()
        onNodeWithTag("profile.filters").performScrollTo().performClick()
    }
}
