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
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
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
import java.io.IOException
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred

abstract class ReportFixture : ModerationFixture() {
    protected val original = other.copy(id = "0040", account = author, contentAsPlainText = "Pinned evidence")
    protected val normal = original.copy(id = "40", contentAsPlainText = "First line\nSecond line\nThird line")
    protected val warned = original.copy(id = "003", spoilerText = "Warning\nPart two\nPart three", contentAsPlainText = "PRIVATE BODY")
    protected val another = original.copy(id = "71", account = author.copy(id = "7", acct = "sam@other.example", displayName = "Sam"))
    protected var twoAccounts = false
    protected var fromBoost = false
    protected var rules = listOf(Rule("01", "Respect other members", ""))
    protected var first = StatusPage(listOf(normal, warned, own, boost), "0009")
    protected var receipt: CompletableDeferred<Unit>? = null
    protected var deferred: CompletableDeferred<StatusPage>? = null
    protected val reads = mutableListOf<Pair<String, String?>>()

    override fun testSettings(instance: Instance, own: Account): TackleSettings =
        super.testSettings(instance, own).also {
            if (twoAccounts) rows = listOf(original, another)
            if (fromBoost) rows = listOf(boost.copy(id = "wrapper", reblog = original))
        }

    override fun authorizedApi(default: AuthorizedApi): AuthorizedApi = object : AuthorizedApi by super.authorizedApi(default) {
        override suspend fun getRules() = rules

        override suspend fun reportAccount(report: AccountReport) {
            events += "report ${report.accountId}"
            reports.add(report)
            receipt?.await()
            if (loseReceipt) throw IOException("Response lost")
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

    protected fun RootComponent.moderation() = assertIs<Child.Moderation>(childStack.value.active.instance).component.model.value
    protected fun RootComponent.draft() = requireNotNull(moderation().report)
    protected fun ComposeUiTest.field(id: String) = onNodeWithTag("report-$id")
    protected fun ComposeUiTest.show(id: String) = field(id).also {
        field("list").performScrollToNode(hasTestTag("report-$id"))
        it.performScrollTo().assertIsDisplayed()
    }

    protected fun ComposeUiTest.start(ru: Boolean = false) {
        safety(ru)
        control("report").performScrollTo().performClick()
        field("handle").assertTextContains("@${author.acct}")
    }

    protected fun ComposeUiTest.summary(reason: String, count: Int, ru: Boolean = false) {
        field("cancel").assertIsFocused()
        field("target").assertTextEquals("@${author.acct}")
        field("summary-reason").assertTextEquals(reason)
        field("summary-count").assertTextEquals(count.toString())
        field("recipient").assertTextEquals(if (ru) "Модераторы вашего сервера" else "Moderators of your server")
    }

}

class ReportConfirmationTest : ReportFixture() {
    @Test
    fun confirmedProfileReportInvalidatesOldRestrictionsAndRetryOnlyReads() = mounted { root ->
        start()
        field("VIOLATION").performClick()
        field("rule-01").performClick()
        field("comment").performTextReplacement(" Details ")
        field("posts").performClick()
        show("post-40").performClick()
        val before = runOnIdle { root.draft() }
        val offset = field("post-40").getUnclippedBoundsInRoot().top
        field("send").requestFocus().key(Key.Enter)
        summary("Server rule violation", 1)
        runOnIdle {
            assertEquals("https://api.example.org", account.domainNormalized)
            assertEquals("example.org", account.domainShort)
        }
        val obsolete = field("confirm").action()
        field("cancel").performClick()
        field("send").assertIsFocused()
        assertEquals(offset, field("post-40").getUnclippedBoundsInRoot().top)
        runOnIdle { assertEquals(before, root.draft()) }
        field("send").key(Key.Enter)
        runOnIdle {
            obsolete()
            assertTrue(root.draft().confirming)
            assertEquals(listOf("read 007"), events)
            failedRead = true
            receipt = CompletableDeferred()
        }
        val submit = field("confirm").action()
        runOnIdle {
            submit()
            submit()
            root.onBack()
        }
        field("send").assertIsNotEnabled()
        runOnIdle {
            assertTrue(root.moderation().sendingReport)
            assertEquals(AccountReport("007", "violation", "Details", listOf("01"), listOf("40")), reports.single())
            checkNotNull(receipt).complete(Unit)
        }
        control("sent").assertIsDisplayed().assertIsFocused()
        control("MUTE").assertDoesNotExist()
        field("send").assertDoesNotExist()
        val retry = control("retry").action()
        runOnIdle {
            assertEquals(listOf("read 007", "report 007", "read 007"), events)
            failedRead = false
        }
        control("retry").performClick()
        control("sent").assertIsDisplayed().assertIsFocused()
        control("UNMUTE").assertIsSelected()
        control("BLOCK").assertIsEnabled()
        control("retry").assertDoesNotExist()
        runOnIdle {
            retry()
            submit()
            assertEquals(listOf("read 007", "report 007", "read 007", "read 007"), events)
            assertEquals(1, reports.size)
            assertEquals(1, reads.size)
        }
    }

    @Test
    fun lostResponseKeepsEvidenceAndReadsCannotProveDeliveryOrResend() {
        fromBoost = true
        loseReceipt = true
        mounted { root ->
            trigger().performClick()
            onNodeWithText("Report post").performScrollTo().performClick()
            field("comment").performTextReplacement(" Evidence ")
            field("posts").performClick()
            show("post-40").performClick()
            field("send").performClick()
            summary("Other reason", 2)
            val submit = field("confirm").action()
            field("confirm").performClick()
            field("unconfirmed").assertIsDisplayed()
            control("sent").assertDoesNotExist()
            runOnIdle {
                submit()
                val component = assertIs<Child.Moderation>(root.childStack.value.active.instance).component
                component.onRetry()
                assertEquals(" Evidence ", root.draft().comment)
                assertEquals(setOf("0040", "40"), root.draft().postIds)
                assertEquals(AccountReport("007", "other", "Evidence", emptyList(), listOf("0040", "40")), reports.single())
                assertEquals(listOf("report 007"), events)
            }
            show("more").performClick()
            show("post-0040").assertIsOn()
            show("post-40").assertIsOn()
            show("unconfirmed")
            field("back").performClick()
            field("discard").performClick()
            control("UNMUTE").assertIsSelected()
            control("sent").assertDoesNotExist()
            control("report").performScrollTo().performClick()
            field("send").assertIsNotEnabled()
            runOnIdle {
                submit()
                assertTrue(!root.moderation().reportSent)
                assertEquals(listOf("report 007", "read 007"), events)
                assertEquals(listOf("007" to null, "007" to "0009", "007" to null), reads)
                assertEquals(1, reports.size)
            }
        }
    }

    @Test
    fun anotherAttemptRequiresFreshConsentForTheEditedValidDraft() = mounted { root ->
        start()
        field("SPAM").performClick()
        field("send").performClick()
        summary("Spam", 0)
        val firstSubmit = field("confirm").action()
        runOnIdle { loseReceipt = true }
        field("confirm").performClick()
        field("unconfirmed").assertIsDisplayed()
        field("send").performClick()
        val prior = field("confirm").action()
        runOnIdle { root.onBack() }
        field("send").assertIsFocused()
        field("OTHER").performClick()
        field("send").assertIsNotEnabled()
        field("comment").performTextReplacement("Updated")
        field("posts").performClick()
        show("post-003").performClick()
        field("send").performClick()
        summary("Other reason", 1)
        runOnIdle {
            firstSubmit()
            prior()
            assertTrue(root.draft().confirming)
            assertEquals(listOf("read 007", "report 007"), events)
            loseReceipt = false
        }
        field("confirm").performClick()
        control("sent").assertIsDisplayed()
        runOnIdle {
            assertEquals(listOf("read 007", "report 007", "report 007", "read 007"), events)
            assertEquals(AccountReport("007", "other", "Updated", emptyList(), listOf("003")), reports.last())
            assertEquals(2, reports.size)
        }
    }

    @Test
    fun eachLostReceiptReturnsToTheWarningOnlyAfterExplicitConsent() {
        first = StatusPage(List(30) { normal.copy(id = "p$it") }, null)
        loseReceipt = true
        mounted { root ->
            start()
            field("SPAM").performClick()
            field("posts").performClick()
            repeat(2) { index ->
                show("post-p29")
                field("send").performClick()
                field("cancel").assertIsFocused()
                runOnIdle { assertEquals(index, reports.size) }
                field("confirm").performClick()
                field("unconfirmed").assertIsDisplayed()
                runOnIdle {
                    assertTrue(root.draft().unconfirmed)
                    assertEquals(index + 1, reports.size)
                }
            }
        }
    }

    @Test
    fun reportConfirmationExpiresEvenWhenTheOriginalTokenReturns() = mounted { root ->
        start()
        field("SPAM").performClick()
        field("send").performClick()
        val submit = field("confirm").action()
        runOnIdle {
            account.token = "other"
            account.token = credentials.token
            submit()
        }
        field("confirm").assertDoesNotExist()
        field("target").assertDoesNotExist()
        runOnIdle {
            submit()
            assertTrue(root.moderation().expiredSession)
            assertTrue(reports.isEmpty())
            assertEquals(listOf("read 007"), events)
        }
    }

}

class ReportNavigationTest : ReportFixture() {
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
        field("send").performClick()
        val stale = field("confirm").action()
        runOnIdle {
            root.windowClose.request { error("dirty exit") }
            assertTrue(!root.draft().confirming)
            assertIs<WindowClose.Prompt.Confirm>(root.windowClose.prompt.value).stay()
            stale()
            assertTrue(reports.isEmpty())
        }
        field("send").performClick()
        field("confirm").performClick()
        runOnIdle {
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
            show("SPAM").performClick()
            field("send").performClick()
            summary("Spam", 2)
            field("confirm").performClick()
            control("sent").assertIsDisplayed()
            assertEquals(AccountReport("007", "spam", "", emptyList(), listOf("0040", "40")), reports.single())
            assertEquals(listOf("report 007", "read 007"), events)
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
            field("send").assertIsEnabled().performClick()
            summary("Spam", 0)
            field("cancel").key(Key.Escape)
            field("send").assertIsFocused()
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
            field("SPAM").performClick()
            val staleSelect = field("post-40").action()
            val staleBack = field("back").action()
            field("send").performClick()
            val staleConfirm = field("confirm").action()
            field("cancel").performClick()
            field("back").performClick()
            field("discard").performClick()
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
            field("SPAM").performClick()
            field("send").performClick()
            field("target").assertTextEquals("@sam@other.example")
            runOnIdle {
                staleConfirm()
                assertTrue(root.draft().confirming)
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
                show("SPAM").performClick()
                field("send").performClick()
                summary(if (ru) "Спам" else "Spam", 1, ru)
                for (tag in listOf("target", "summary-reason", "summary-count", "recipient", "confirm", "cancel")) {
                    val node = field(tag)
                    if (tag != "cancel" && tag != "confirm") node.performScrollTo()
                    node.assertIsDisplayed()
                    val bounds = node.getUnclippedBoundsInRoot()
                    assertTrue(bounds.left >= 0.dp && bounds.right <= 320.dp)
                    if (tag == "cancel" || tag == "confirm") node.assertHeightIsAtLeast(48.dp)
                }
                val layouts = mutableListOf<TextLayoutResult>()
                field("target").performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
                assertTrue(layouts.single().let { it.lineCount > 1 && !it.hasVisualOverflow })
                field("cancel").performClick()
                field("send").assertIsFocused()
                assertTrue(reports.isEmpty())
            }
        }
    }
}
