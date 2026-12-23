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
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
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
import com.sedsoftware.tackle.domain.model.FilterUpdate
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.root.RootComponent.Child
import com.sedsoftware.tackle.root.WindowClose
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow

abstract class FilterNavigationFixture : PostCommandsFixture() {
    protected val post = FilterStatus("rule-01", "114905718401624579")
    protected val words = listOf(FilterKeyword("w1", "recap", true), FilterKeyword("w2", "trailer", false))
    protected val empty = Filter("0001", "Finale", listOf(FilterContext.HOME), null, FilterAction.WARN, emptyList(), emptyList())
    protected var details = listOf(
        empty.copy(statuses = listOf(post)),
        empty.copy(id = "0002", keywords = words),
        empty.copy(id = "0003", keywords = words, statuses = listOf(post, FilterStatus("rule-02", "721"))),
        empty.copy(id = "0004"),
    )
    protected val reads = mutableListOf<String>()
    protected val removed = mutableListOf<String>()
    protected val writes = mutableListOf<String>()
    protected var failPost = false
    protected var pendingPost: CompletableDeferred<FilterStatus>? = null
    protected var failList = false
    protected var failOpen = false
    protected var pending: CompletableDeferred<Filter>? = null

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

        override suspend fun createFilter(update: FilterUpdate): Filter {
            writes += "create ${update.title} ${update.context} ${update.filterAction}"
            return empty.copy(id = "0050", title = update.title, context = update.context, filterAction = update.filterAction)
        }

        override suspend fun updateFilter(id: String, update: FilterUpdate): Filter {
            writes += "update $id ${update.title}"
            return details.single { it.id == id }.copy(title = update.title)
        }

        override suspend fun addFilterKeyword(filterId: String, keyword: String, wholeWord: Boolean): FilterKeyword {
            writes += "word $filterId $keyword $wholeWord"
            return FilterKeyword("w3", keyword, wholeWord)
        }

        override suspend fun updateFilterKeyword(id: String, keyword: String, wholeWord: Boolean): FilterKeyword {
            writes += "edit $id $keyword $wholeWord"
            return FilterKeyword(id, keyword, wholeWord)
        }

        override suspend fun addFilterStatus(filterId: String, statusId: String): FilterStatus {
            writes += "post $filterId $statusId"
            check(!failPost)
            return pendingPost?.await() ?: FilterStatus("rule-03", statusId)
        }

        override suspend fun deleteFilterStatus(id: String) {
            removed += id
        }
    }

    protected fun ComposeUiTest.catalog(ru: Boolean = false) {
        onNodeWithContentDescription(if (ru) "Профиль" else "Profile").performClick()
        onNodeWithTag("profile.filters").performScrollTo().performClick()
    }
}

class FiltersNavigationTest : FilterNavigationFixture() {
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
        onNodeWithTag("filter-input").assertDoesNotExist()
        onNodeWithTag("filter-add-rule").performClick()
        onNodeWithTag("filter-input").performTextReplacement("923")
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
        onNodeWithTag("filter-title").performTextReplacement("Draft")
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
}

class FilterEditorNavigationTest : FilterNavigationFixture() {
    @Test
    fun pendingRuleProtectsDraftOnPushAndDesktopClose() = mounted { root ->
        catalog()
        onNodeWithTag("filters.row.0001").performClick()
        onNodeWithTag("filter-add-rule").performClick()
        val input = onNodeWithTag("filter-input")
        input.performTextReplacement("https://example.org")
        runOnIdle {
            root.onBack()
            root.windowClose.request { error("dirty exit") }
            val prompt = assertIs<WindowClose.Prompt.Confirm>(root.windowClose.prompt.value)
            assertEquals(setOf(WindowClose.Form.FilterChanges), prompt.forms)
            val component = assertIs<Child.Filters>(root.childStack.value.active.instance).component
            assertTrue(!component.model.value.confirmDiscard)
            prompt.stay()
            root.openPushNotifications { true }
        }
        pendingPost = CompletableDeferred()
        input.performTextReplacement("721")
        onNodeWithTag("filter-save").performClick()
        runOnIdle {
            root.windowClose.request { error("pending exit") }
            assertIs<WindowClose.Prompt.Saving>(root.windowClose.prompt.value)
            pendingPost!!.complete(FilterStatus("rule-03", "721"))
        }
        onNodeWithText("Posts (2)").assertIsSelected()
        runOnIdle {
            assertIs<WindowClose.Prompt.Idle>(root.windowClose.prompt.value)
            assertEquals(listOf("post 0001 721"), writes)
        }
    }

    @Test
    fun cancelReturnsToClippedKeywordAndGroupSaveKeepsPostsAndCatalogOrigin() = mounted {
        val many = List(70) { FilterKeyword("key-$it", "episode $it", true) }
        details = listOf(details[2].copy(keywords = many))
        catalog()
        val row = onNodeWithTag("filters.row.0003")
        row.requestFocus().key(Key.Enter)
        val list = onNodeWithTag("filters.rules").performScrollToIndex(23)
        list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 12f) }
        val word = onNodeWithTag("filter-keyword-key-20")
        val top = word.getUnclippedBoundsInRoot().top
        assertTrue(top < list.getUnclippedBoundsInRoot().top)
        word.performTouchInput { click() }
        onNodeWithTag("filter-input").assertIsFocused().key(Key.Escape)
        assertEquals(top, word.assertIsFocused().getUnclippedBoundsInRoot().top)
        list.performScrollToIndex(0)
        val posts = onNodeWithText("Posts (2)")
        posts.performClick()
        onNodeWithContentDescription("Filter actions").performClick()
        onNodeWithText("Edit filter").performClick()
        onNodeWithTag("filter-title").performTextReplacement("Season")
        val duration = onNodeWithTag("filter-duration")
        duration.performScrollTo().performClick()
        onNodeWithTag("filter-expiry-HOUR").performClick()
        val stale = onNodeWithTag("filter-done").action()
        onNodeWithTag("filter-cancel").performClick()
        duration.performClick()
        runOnIdle { stale() }
        onNodeWithTag("filter-expiry-NEVER").assertIsSelected()
        onNodeWithTag("filter-cancel").performClick()
        assertTrue(writes.isEmpty())
        onNodeWithTag("filter-save").performClick()
        posts.assertIsSelected()
        onNodeWithContentDescription("Close screen").performClick()
        row.assertIsFocused()
        assertEquals(listOf("update 0003 Season"), writes)
        assertEquals(listOf("catalog", "0003"), reads)
    }

    @Test
    fun createAndEditKeywordRequireValidInputAndUseWholeWordAndRuleIdentity() = mounted {
        catalog()
        onNodeWithText("New filter").performClick()
        val save = onNodeWithTag("filter-save")
        save.assertIsNotEnabled()
        onNodeWithTag("filter-title").assertIsFocused().performTextReplacement("  Season  ")
        val home = onNodeWithTag("filter-context-HOME")
        home.performScrollTo().performClick()
        save.assertIsNotEnabled()
        home.performClick()
        save.performClick()
        onNodeWithText("Keywords (0)").assertIsSelected()
        onNodeWithTag("filter-add-rule").requestFocus().key(Key.Enter)
        val input = onNodeWithTag("filter-input")
        input.assertIsFocused().performTextReplacement("  ")
        save.assertIsNotEnabled()
        input.performTextReplacement("  teaser  ")
        val stale = save.action()
        val toggle = onNodeWithTag("filter-whole").action()
        runOnIdle {
            toggle()
            stale()
        }
        assertEquals(listOf("create Season [HOME] WARN"), writes)
        save.requestFocus().key(Key.Enter)
        onNodeWithText("Keywords (1)").assertIsSelected()
        onNodeWithTag("filter-keyword-w3").assertIsFocused().key(Key.Enter)
        save.assertIsNotEnabled()
        onNodeWithTag("filter-whole").performClick()
        save.performClick()
        onNodeWithText("Whole words only").assertIsDisplayed()
        onNodeWithTag("filter-keyword-w3").assertIsFocused()
        onNodeWithTag("filter-add-rule").performClick()
        input.performTextReplacement("TEASER")
        save.assertIsNotEnabled()
        assertEquals(listOf("create Season [HOME] WARN", "word 0050 teaser false", "edit w3 teaser true"), writes)
    }

    @Test
    fun postCheckReadsExactGroupBeforeSeparateRetryAndRemovalUsesReturnedRecord() = mounted {
        catalog()
        onNodeWithTag("filters.row.0003").performClick()
        onNodeWithText("Posts (2)").performClick()
        onNodeWithTag("filter-add-rule").performClick()
        val input = onNodeWithTag("filter-input").assertIsFocused()
        val save = onNodeWithTag("filter-save")
        for (bad in listOf("0", "01", "-2", "https://example.org/@alex/77", "9223372036854775808", "721")) {
            input.performTextReplacement(bad)
            save.assertIsNotEnabled()
        }
        input.performTextReplacement(" 923 ")
        assertTrue(writes.isEmpty())
        failPost = true
        val stale = save.action()
        save.performClick()
        failPost = false
        val check = save.action()
        runOnIdle {
            stale()
            check()
            check()
        }
        assertEquals(listOf("catalog", "0003", "0003"), reads)
        assertEquals(listOf("post 0003 923"), writes)
        save.performClick()
        onNodeWithText("Posts (3)").assertIsSelected()
        onNodeWithTag("filter-post-rule-03").assertIsFocused()
        onNodeWithContentDescription("Remove “923” from this filter").performClick()
        onNodeWithText("Delete").performClick()
        onNodeWithText("Posts (2)").assertIsSelected()
        assertEquals(List(2) { "post 0003 923" }, writes)
        assertEquals(listOf("rule-03"), removed)
    }

    @Test
    fun mismatchedPostReplyIsReconciledByReadingTheSavedRecordWithoutAnotherWrite() = mounted {
        catalog()
        onNodeWithTag("filters.row.0001").performClick()
        onNodeWithTag("filter-add-rule").performClick()
        onNodeWithTag("filter-input").performTextReplacement("923")
        val gate = CompletableDeferred<FilterStatus>()
        pendingPost = gate
        val save = onNodeWithTag("filter-save")
        save.performClick()
        runOnIdle {
            val original = details.first()
            details = listOf(original.copy(statuses = original.statuses + FilterStatus("confirmed", "923")))
            gate.complete(FilterStatus("mismatch", "789"))
        }
        onNodeWithTag("filter-post-mismatch").assertDoesNotExist()
        val check = save.assertIsFocused().action()
        runOnIdle {
            check()
            check()
        }
        onNodeWithText("Posts (2)").assertIsSelected()
        onNodeWithTag("filter-post-confirmed").assertIsFocused()
        assertEquals(listOf("catalog", "0001", "0001"), reads)
        assertEquals(listOf("post 0001 923"), writes)
    }

    @Test
    fun restoredSessionCannotCompleteOrResubmitCapturedEditor() = mounted { root ->
        catalog()
        onNodeWithTag("filters.row.0001").performClick()
        onNodeWithTag("filter-add-rule").performClick()
        val gate = CompletableDeferred<FilterStatus>()
        pendingPost = gate
        onNodeWithTag("filter-input").performTextReplacement("76543")
        val save = onNodeWithTag("filter-save").action()
        runOnIdle {
            save()
            save()
            account.token = "other"
            account.token = credentials.token
            gate.complete(FilterStatus("stale", "76543"))
            save()
        }
        onNodeWithText("76543", substring = true, useUnmergedTree = true).assertDoesNotExist()
        onNodeWithTag("filter-input", useUnmergedTree = true).assertDoesNotExist()
        runOnIdle {
            save()
            val model = assertIs<Child.Filters>(root.childStack.value.active.instance).component.model.value
            assertTrue(model.expiredSession && model.filters.isEmpty() && model.draft == null)
            assertEquals(listOf("post 0001 76543"), writes)
        }
    }

    @Test
    fun sheetDismissActionProtectsDirtyPostAndReturnsToTab() = mounted(sheet = true) {
        catalog()
        onNodeWithTag("filters.row.0001").performClick()
        val add = onNodeWithTag("filter-add-rule")
        add.performScrollTo().performClick()
        val input = onNodeWithTag("filter-input")
        input.performTextReplacement("923")
        val handle = onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss), useUnmergedTree = true)
        handle.performSemanticsAction(SemanticsActions.Dismiss)
        onNodeWithText("Discard unsaved changes?").assertIsDisplayed()
        onNode(hasText("Cancel") and !hasTestTag("filter-cancel")).performClick()
        input.assertTextContains("923").assertIsFocused()
        handle.performSemanticsAction(SemanticsActions.Dismiss)
        onNodeWithText("Discard").performClick()
        input.assertDoesNotExist()
        onNodeWithText("Posts (1)").assertIsSelected()
        add.assertIsFocused()
        assertTrue(writes.isEmpty())
    }

    @Test
    fun sheetUsesKeyboardAndKeepsActionsReachableAtLargeTextInBothThemesAndLocales() {
        for (ru in listOf(false, true)) for (dark in listOf(false, true)) {
            mounted(sheet = true, locale = if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH, dark = dark) {
                catalog(ru)
                onNodeWithText(if (ru) "Новый фильтр" else "New filter").requestFocus().key(Key.Enter)
                onNodeWithTag("filter-title").assertIsFocused()
                val duration = onNodeWithTag("filter-duration")
                duration.performScrollTo().assertIsDisplayed().requestFocus().key(Key.Enter)
                onNodeWithTag("filter-expiry-NEVER").assertIsFocused()
                onNodeWithTag("filter-expiry-HOUR").performScrollTo().performClick()
                onNodeWithTag("filter-cancel").performScrollTo().assertIsDisplayed().performClick()
                duration.assertIsFocused().key(Key.Escape)
                onNodeWithTag("filters.row.0001").requestFocus().key(Key.Enter)
                val add = onNodeWithTag("filter-add-rule")
                add.performScrollTo().requestFocus().key(Key.Enter)
                val input = onNodeWithTag("filter-input")
                input.assertIsFocused().key(Key.Escape)
                add.assertIsFocused().key(Key.Enter)
                input.performTextReplacement("00")
                val save = onNodeWithTag("filter-save")
                save.assertIsNotEnabled()
                input.performTextReplacement("721")
                val bounds = save.performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp).getUnclippedBoundsInRoot()
                assertTrue(bounds.left >= 0.dp && bounds.right <= 320.dp)
                save.requestFocus().key(Key.Enter)
                onNodeWithText(if (ru) "Посты (2)" else "Posts (2)").assertIsSelected()
                onNodeWithTag("filter-post-rule-03").assertIsFocused()
                onNodeWithText(if (ru) "Слова (0)" else "Keywords (0)").performClick()
                add.performScrollTo().performClick()
                input.assertIsFocused().performTextReplacement("  ")
                save.assertIsNotEnabled()
                onNodeWithTag("filter-whole").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp)
            }
        }
        assertEquals(List(4) { "post 0001 721" }, writes)
    }
}
