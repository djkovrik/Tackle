@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
@file:Suppress("MagicNumber")

package com.sedsoftware.tackle.compose

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.AccountReport
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.Rule
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.root.RootComponent
import com.sedsoftware.tackle.root.RootComponent.Child
import com.sedsoftware.tackle.root.WindowClose
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred

class ReportNavigationTest : ModerationFixture() {
    private val original = other.copy(id = "0040", account = author, contentAsPlainText = "Pinned evidence")
    private val normal = original.copy(id = "40", contentAsPlainText = "First line\nSecond line\nThird line")
    private val warned = original.copy(id = "003", spoilerText = "Warning\nPart two\nPart three", contentAsPlainText = "PRIVATE BODY")
    private val another = original.copy(id = "71", account = author.copy(id = "7", acct = "sam@other.example", displayName = "Sam"))
    private var twoAccounts = false
    private var fromBoost = false
    private var rules = listOf(Rule("01", "Respect other members", ""))
    private var first = StatusPage(listOf(normal, warned, own, boost), "0009")
    private var receipt: CompletableDeferred<Unit>? = null
    private var deferred: CompletableDeferred<StatusPage>? = null
    private val reads = mutableListOf<Pair<String, String?>>()

    override fun testSettings(instance: Instance, own: Account): TackleSettings =
        super.testSettings(instance, own).also {
            if (twoAccounts) rows = listOf(original, another)
            if (fromBoost) rows = listOf(boost.copy(id = "wrapper", reblog = original))
        }

    override fun authorizedApi(default: AuthorizedApi): AuthorizedApi = object : AuthorizedApi by super.authorizedApi(default) {
        override suspend fun getRules() = rules

        override suspend fun reportAccount(report: AccountReport) {
            reports.add(report)
            receipt?.await()
        }

        override suspend fun reportStatuses(id: String, maxId: String?): StatusPage {
            reads += id to maxId
            if (maxId == null) {
                if (id == "7") return StatusPage(listOf(normal, another, another.copy(id = "40")), null)
                check(!failedRead)
                return first
            }
            check(!failPage)
            return deferred?.await() ?: StatusPage(listOf(original, normal, original, normal.copy(id = "7")), null)
        }
    }

    private fun RootComponent.moderation() = assertIs<Child.Moderation>(childStack.value.active.instance).component.model.value
    private fun RootComponent.draft() = requireNotNull(moderation().report)
    private fun ComposeUiTest.field(id: String) = onNodeWithTag("report-$id")
    private fun ComposeUiTest.show(id: String) = field(id).also {
        field("list").performScrollToNode(hasTestTag("report-$id"))
        it.performScrollTo().assertIsDisplayed()
    }

    private fun ComposeUiTest.start(ru: Boolean = false) {
        safety(ru)
        control("report").performScrollTo().performClick()
        field("handle").assertTextContains("@${author.acct}")
    }

    @Test
    fun profileRequiresNonblankDetailsOrApplicableReasonAndPreservesDraftOnBack() = mounted { root ->
        start()
        field("OTHER").assertIsSelected()
        field("send").assertIsNotEnabled()
        field("comment").performTextReplacement(" \n  ")
        field("send").assertIsNotEnabled()
        field("comment").performTextReplacement(" Evidence ")
        field("send").assertIsEnabled()
        field("VIOLATION").performClick()
        field("send").assertIsNotEnabled()
        field("rule-01").performClick().assertIsOn()
        field("send").assertIsEnabled()
        field("SPAM").performClick()
        field("OTHER").performClick()
        field("posts").assertTextContains("Selected posts: 0").requestFocus().key(Key.Enter)
        field("post-40").assertIsOff().performClick()
        runOnIdle {
            assertEquals(setOf("40"), root.draft().postIds)
            assertEquals(" Evidence ", root.draft().comment)
            assertTrue(root.draft().ruleIds.isEmpty())
            root.onBack()
        }
        val stale = field("discard").action()
        field("keep").assertIsFocused().key(Key.Escape)
        field("post-40").assertIsOn().requestFocus().key(Key.Escape)
        runOnIdle {
            stale()
            assertTrue(root.draft().discarding)
        }
        field("discard").performClick()
        control("report").performScrollTo().performClick()
        field("send").assertIsNotEnabled()
        runOnIdle {
            assertTrue(root.draft().postIds.isEmpty() && root.draft().comment.isEmpty())
            assertTrue(reports.isEmpty())
        }
    }

    @Test
    fun rapidInputBelongsOnlyToTheRenderedDraft() = mounted { root ->
        start()
        val edit = field("comment").fetchSemanticsNode().config[SemanticsActions.SetText].action!!
        runOnIdle {
            edit(AnnotatedString("a"))
            edit(AnnotatedString("ab"))
            assertEquals("ab", root.draft().comment)
        }
        field("back").performClick()
        field("discard").performClick()
        control("report").performScrollTo().performClick()
        field("send").assertIsNotEnabled()
        runOnIdle {
            edit(AnnotatedString("stale"))
            assertEquals("", root.draft().comment)
            assertTrue(reports.isEmpty())
        }
    }

    @Test
    fun retryAppliesNewWarningToExistingEvidenceWithoutMovingOrUncheckingIt() {
        first = StatusPage(listOf(normal.copy(contentAsPlainText = "PRIVATE BODY"), warned), "0009")
        failPage = true
        mounted { root ->
            start()
            field("posts").performClick()
            show("post-40").assertTextContains("PRIVATE BODY").performClick()
            show("more").performClick()
            runOnIdle {
                failPage = false
                deferred = CompletableDeferred(StatusPage(listOf(warned.copy(id = "40")), null))
            }
            show("retry").performClick()
            show("post-40").assertIsOn().assertTextContains(warned.spoilerText)
            show("expand-40").performClick()
            for (tree in listOf(false, true)) {
                onNodeWithText("PRIVATE BODY", substring = true, useUnmergedTree = tree).assertDoesNotExist()
            }
            runOnIdle {
                assertEquals(listOf("40", "003"), root.draft().evidence.map { it.id })
                assertTrue(root.draft().posts.none { "PRIVATE BODY" in it.label })
                assertEquals(setOf("40"), root.draft().postIds)
                assertTrue(reports.isEmpty())
            }
        }
    }

    @Test
    fun dirtyWindowCloseReplacesDiscardAndPendingSubmissionCannotExit() = mounted { root ->
        start()
        field("comment").performTextReplacement("  ")
        field("back").performClick()
        field("discard").assertExists()
        runOnIdle {
            root.windowClose.request { error("dirty exit") }
            val prompt = assertIs<WindowClose.Prompt.Confirm>(root.windowClose.prompt.value)
            assertEquals(setOf(WindowClose.Form.Report), prompt.forms)
            assertTrue(!root.draft().discarding)
            prompt.stay()
            prompt.discard()
            assertEquals("  ", root.draft().comment)
            assertTrue(reports.isEmpty())
            receipt = CompletableDeferred()
        }
        field("discard").assertDoesNotExist()
        field("SPAM").performClick()
        runOnIdle {
            val child = assertIs<Child.Moderation>(root.childStack.value.active.instance)
            child.component.onSend()
            root.windowClose.request { error("pending exit") }
            assertIs<WindowClose.Prompt.Saving>(root.windowClose.prompt.value)
            checkNotNull(receipt).complete(Unit)
        }
        runOnIdle {
            assertIs<WindowClose.Prompt.Idle>(root.windowClose.prompt.value)
            assertEquals(1, reports.size)
        }
    }

    @Test
    fun boostPinsOriginalOnlyAndExplicitRetryEnrichesItWithoutLosingSelections() {
        fromBoost = true
        failPage = true
        mounted { root ->
            trigger().performClick()
            onNodeWithText("Report post").performScrollTo().performClick()
            field("handle").assertTextContains("@${author.acct}")
            field("posts").assertTextContains("Selected posts: 1 · Original post selected").performClick()
            field("post-0040").assertIsOn().performClick().assertIsOff()
            field("posts").assertTextContains("Selected posts: 0")
            field("post-0040").performClick().assertIsOn()
            field("post-40").performClick()
            show("more").performClick()
            field("more").assertDoesNotExist()
            val retry = show("retry").action()
            runOnIdle {
                assertEquals(listOf("007" to null, "007" to "0009"), reads)
                assertEquals(setOf("0040", "40"), root.draft().postIds)
                failPage = false
            }
            field("retry").requestFocus().key(Key.Enter)
            field("post-7").assertIsFocused().assertIsOff()
            show("post-0040").assertIsOn().assertTextContains("Pinned evidence")
            show("posts").assertTextContains("Selected posts: 2 · Original post selected")
            runOnIdle {
                retry()
                assertEquals(listOf("007" to null, "007" to "0009", "007" to "0009"), reads)
                assertEquals(listOf("0040", "40", "003", "7"), root.draft().evidence.map { it.id })
                assertEquals(setOf("0040", "40"), root.draft().postIds)
                assertTrue(reports.isEmpty())
            }
        }
    }

    @Test
    fun lateOriginalStaysUncheckedAndNoRulesHidesViolation() {
        fromBoost = true
        rules = emptyList()
        mounted { root ->
            trigger().performClick()
            onNodeWithText("Report post").performScrollTo().performClick()
            field("VIOLATION").assertDoesNotExist()
            field("SPAM").performClick()
            field("posts").performClick()
            field("post-0040").performClick().assertIsOff()
            show("more").performClick()
            show("post-0040").assertIsOff().assertTextContains("Pinned evidence")
            show("posts").assertTextContains("Selected posts: 0")
            field("send").assertIsEnabled()
            runOnIdle {
                assertTrue(root.draft().postIds.isEmpty())
                assertEquals(1, root.draft().evidence.count { it.id == "0040" })
                assertTrue(reports.isEmpty())
            }
        }
    }

    @Test
    fun expansionNeverSelectsOrRevealsContentBehindWarning() = mounted { root ->
        start()
        field("posts").performClick()
        val short = show("post-40").getUnclippedBoundsInRoot().let { it.bottom - it.top }
        show("expand-40").requestFocus().key(Key.Enter)
        assertTrue(field("post-40").assertIsOff().getUnclippedBoundsInRoot().let { it.bottom - it.top } > short)
        field("post-40").performClick()
        show("expand-40").performClick()
        field("post-40").assertIsOn()
        show("expand-003").performClick()
        field("post-003").assertIsOff().assertTextContains(warned.spoilerText)
        onNodeWithText("PRIVATE BODY", substring = true, useUnmergedTree = true).assertDoesNotExist()
        show("posts").performClick().assertTextContains("Selected posts: 1").performClick()
        runOnIdle {
            val draft = root.draft()
            assertEquals(setOf("40"), draft.postIds)
            assertEquals(setOf("003"), draft.expanded)
            assertEquals(listOf("40", "003"), draft.posts.map { it.id })
            assertTrue(draft.posts.none { "PRIVATE BODY" in it.label })
            assertTrue(reports.isEmpty())
        }
    }

    @Test
    fun failedInitialReadAndEmptyEvidenceDoNotRequireAttachments() {
        first = StatusPage(emptyList(), null)
        failedRead = true
        mounted {
            start()
            field("posts").performClick()
            onNodeWithText("No visible posts to attach.").assertDoesNotExist()
            field("SPAM").performClick()
            field("send").assertIsEnabled()
            runOnIdle { failedRead = false }
            show("retry").performClick()
            onNodeWithText("No visible posts to attach.").assertIsDisplayed()
            field("send").assertIsEnabled()
            assertEquals(listOf<Pair<String, String?>>("007" to null, "007" to null), reads)
            assertTrue(reports.isEmpty())
        }
    }

    @Test
    fun oldCallbacksCannotCrossTargetsWithOverlappingEvidenceIds() {
        twoAccounts = true
        mounted { root ->
            trigger().performClick()
            onNodeWithText("Report post").performScrollTo().performClick()
            field("posts").performClick()
            val staleSelect = field("post-40").action()
            val staleBack = field("back").action()
            field("back").performClick()
            control("handle").assertTextContains("@${author.acct}")
            runOnIdle { root.onBack() }
            trigger(1).performScrollTo().performClick()
            onNodeWithText("Report post").performScrollTo().performClick()
            field("handle").assertTextContains("@sam@other.example")
            field("posts").performClick()
            field("post-71").assertIsOn()
            field("post-40").assertIsOff().assertTextContains("Pinned evidence")
            runOnIdle {
                staleSelect()
                staleBack()
                assertEquals(listOf<Pair<String, String?>>("007" to null, "7" to null), reads)
                assertEquals(setOf("71"), root.draft().postIds)
                assertEquals(listOf("71", "40"), root.draft().evidence.map { it.id })
                assertTrue(reports.isEmpty())
            }
        }
    }

    @Test
    fun lateEvidenceAndOldActionsAreInertAfterSessionRoundTrip() {
        val gate = CompletableDeferred<StatusPage>()
        deferred = gate
        mounted { root ->
            start()
            field("posts").performClick()
            val old = field("post-40").action()
            val close = field("back").action()
            show("more").performClick()
            runOnIdle {
                assertTrue(root.moderation().busy)
                account.token = "another"
                account.token = credentials.token
                old()
                close()
                gate.complete(StatusPage(listOf(original), null))
            }
            field("handle").assertDoesNotExist()
            field("posts").assertDoesNotExist()
            runOnIdle {
                old()
                val model = root.moderation()
                assertTrue(model.expiredSession && model.report == null && model.handle == null)
                assertTrue(reports.isEmpty())
            }
        }
    }

    @Test
    fun narrowReportKeepsSendVisibleAndRowsReachableInBothThemesAndLocales() {
        author = author.copy(acct = "alexander.long.name@community.federated.example")
        for (ru in listOf(false, true)) for (dark in listOf(false, true)) {
            mounted(sheet = true, locale = if (ru) Locale("ru") else Locale.ENGLISH, dark = dark) {
                start(ru)
                for (tag in listOf("handle", "OTHER", "comment", "posts")) {
                    val bounds = show(tag).getUnclippedBoundsInRoot()
                    assertTrue(bounds.left >= 0.dp && bounds.right <= 320.dp)
                    field("send").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
                }
                field("posts").assertTextContains(if (ru) "Выбрано постов: 0" else "Selected posts: 0").performClick()
                show("post-40").assertHeightIsAtLeast(48.dp).requestFocus().key(Key.Enter)
                show("expand-40").assertHeightIsAtLeast(48.dp).performClick()
                show("post-40").assertIsOn()
                field("send").assertIsDisplayed().assertIsNotEnabled()
                assertTrue(reports.isEmpty())
            }
        }
    }
}
