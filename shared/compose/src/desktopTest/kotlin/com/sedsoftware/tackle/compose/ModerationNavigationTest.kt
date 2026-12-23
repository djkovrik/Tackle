@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
@file:Suppress("MagicNumber")

package com.sedsoftware.tackle.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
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
import com.sedsoftware.tackle.domain.model.AccountPage
import com.sedsoftware.tackle.domain.model.DomainPage
import com.sedsoftware.tackle.domain.model.FollowOptions
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.Relationship
import com.sedsoftware.tackle.domain.model.SafetyRelationship
import com.sedsoftware.tackle.root.RootComponent.Child
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow

abstract class ModerationFixture : PostCommandsFixture() {
    protected var following = false
    protected val domain = "people.example"
    protected var author = other.account.copy(
        id = "007", acct = "alex@$domain", url = "https://api.remote.example/@alex",
        uri = "https://api.remote.example/users/alex", showFeatured = false,
    )
    protected var flags = SafetyRelationship(author.id, false, false, false, false)
    protected val events = mutableListOf<String>()
    protected var failedRead = false
    protected var loseReceipt = false
    protected var refuseWrite = false
    protected var pending: CompletableDeferred<SafetyRelationship>? = null
    protected var blockReceipt: CompletableDeferred<Unit>? = null
    protected var blocked = emptyList<Account>()
    protected var otherDomains = emptyList<String>()
    protected var more = false
    protected var failPage = false

    override fun testSettings(instance: Instance, own: Account): TackleSettings {
        val base = super.testSettings(instance, own)
        account = object : TackleSettings by base, SessionRevisionSource {
            override val sessionRevision = MutableStateFlow(0L)
            override var domainNormalized = "https://api.example.org"
            override var token = base.token
                set(value) {
                    field = value
                    sessionRevision.value++
                }
        }
        rows = listOf(other.copy(account = author))
        return account
    }

    protected fun receipt(event: String, updated: SafetyRelationship): SafetyRelationship {
        events += event
        check(!refuseWrite)
        flags = updated
        check(!loseReceipt)
        return flags
    }

    override fun authorizedApi(default: AuthorizedApi) = object : AuthorizedApi by super.authorizedApi(default) {
        override suspend fun getAccount(id: String) = author.also { check(id == it.id) }
        override suspend fun getRelationships(ids: List<String>) = listOf(Relationship(ids.single(), following = following))

        override suspend fun follow(id: String, options: FollowOptions?): Relationship {
            events += "follow $id"
            return Relationship(id)
        }

        override suspend fun getSafetyRelationship(id: String): SafetyRelationship {
            events += "read $id"
            check(!failedRead)
            return pending?.await() ?: flags
        }

        override suspend fun muteAccount(id: String, notifications: Boolean) =
            receipt("mute $id $notifications", flags.copy(muting = true, mutingNotifications = notifications))

        override suspend fun unmuteAccount(id: String) =
            receipt("unmute $id", flags.copy(muting = false, mutingNotifications = false))

        override suspend fun setAccountBlocked(id: String, blocked: Boolean): SafetyRelationship {
            val result = receipt("block $id $blocked", flags.copy(blocking = blocked))
            blockReceipt?.await()
            return result
        }

        override suspend fun setDomainBlocked(domain: String, blocked: Boolean) {
            if (blocked) following = false
            receipt("domain $domain $blocked", flags.copy(domainBlocking = blocked))
        }

        override suspend fun getMutes(maxId: String?): AccountPage {
            events += "mutes $maxId"
            check(!failedRead)
            if (maxId != null) {
                check(!failPage)
                return AccountPage(listOf(author, author.copy(id = "7", acct = "another@$domain")), null)
            }
            return AccountPage(if (flags.muting) listOf(author) else emptyList(), "0008".takeIf { more })
        }

        override suspend fun getBlocks(maxId: String?): AccountPage {
            events += "blocks $maxId"
            return AccountPage(if (flags.blocking) blocked + author else blocked, null)
        }

        override suspend fun getDomainBlocks(maxId: String?): DomainPage {
            events += "domains $maxId"
            return DomainPage(if (flags.domainBlocking) otherDomains + domain else otherDomains, null)
        }
    }

    protected fun ComposeUiTest.control(id: String) = onNodeWithTag("moderation-$id")

    protected fun ComposeUiTest.safety(ru: Boolean = false) {
        onNodeWithText("Alex").performClick()
        onNodeWithContentDescription(if (ru) "Действия профиля" else "Profile actions").performClick()
        onNodeWithText(if (ru) "Безопасность" else "Account safety").performClick()
        control("handle").assertTextContains("@${author.acct}")
    }

    protected fun ComposeUiTest.catalog(ru: Boolean = false) {
        onNodeWithContentDescription(if (ru) "Профиль" else "Profile").performClick()
        onNodeWithTag("profile.moderation").performScrollTo().performClick()
        control("title").assertTextContains(if (ru) "Ограничения" else "Restrictions")
    }

    protected fun ComposeUiTest.prompt(action: String, target: String = "@${author.acct}") {
        control(action).performScrollTo().performClick()
        onNode(hasText(target) and hasAnyAncestor(isDialog())).assertIsDisplayed()
    }

    protected fun ComposeUiTest.confirm() = control("confirm").performClick()
}

class ModerationNavigationTest : ModerationFixture() {
    @Test
    fun serverModeChangesAreImmediateButRemovingAMuteNeedsFreshConsent() {
        flags = flags.copy(muting = true, mutingNotifications = true)
        mounted {
            safety()
            control("MUTE_WITH_NOTIFICATIONS").assertIsSelected().performClick()
            control("MUTE").assertIsNotSelected().performClick()
            control("MUTE").assertIsSelected()
            prompt("UNMUTE")
            val old = control("confirm").action()
            control("cancel").performClick()
            control("MUTE").assertIsSelected()
            control("UNMUTE").assertIsNotSelected().assertIsFocused().key(Key.Enter)
            runOnIdle {
                old()
                assertEquals(listOf("read 007", "mute 007 false"), events)
            }
            confirm()
            control("UNMUTE").assertIsSelected()
            control("MUTE_WITH_NOTIFICATIONS").performClick().assertIsSelected()
            assertEquals(listOf("read 007", "mute 007 false", "unmute 007", "mute 007 true"), events)
        }
    }

    @Test
    fun ownProfileCannotEnterSafetyOrRequestItsRelationship() {
        author = own.account.copy(showFeatured = false)
        mounted { root ->
            onNodeWithText("Owner").performClick()
            runOnIdle {
                val child = assertIs<Child.AccountProfile>(root.childStack.value.active.instance)
                assertEquals(credentials.id, child.component.model.value.account?.id)
                assertTrue(!child.component.model.value.canModerate)
                child.component.onSafetyClick()
                assertIs<Child.AccountProfile>(root.childStack.value.active.instance)
                assertTrue(events.isEmpty())
            }
            control("handle").assertDoesNotExist()
        }
    }

    @Test
    fun failedReadKeepsReportAvailableAndLocalProfileNeverOffersADomainAction() {
        author = author.copy(acct = "alex")
        failedRead = true
        mounted {
            safety()
            for (tag in listOf("UNMUTE", "MUTE", "MUTE_WITH_NOTIFICATIONS", "BLOCK", "BLOCK_DOMAIN")) {
                control(tag).assertDoesNotExist()
            }
            control("report").assertIsEnabled()
            runOnIdle { failedRead = false }
            control("retry").performClick()
            control("UNMUTE").assertIsSelected()
            control("BLOCK").assertIsEnabled()
            control("BLOCK_DOMAIN").assertDoesNotExist()
            control("UNBLOCK_DOMAIN").assertDoesNotExist()
            assertEquals(listOf("read 007", "read 007"), events)
        }
    }

    @Test
    fun accountAndDomainConfirmationsAreIndependentAndUseThePublicAddress() = mounted { root ->
        safety()
        prompt("BLOCK")
        val stale = control("confirm").action()
        control("cancel").performClick()
        prompt("BLOCK_DOMAIN", domain)
        onNodeWithText("This may also remove follows.", substring = true).assertIsDisplayed()
        runOnIdle { stale() }
        control("cancel").performClick()
        assertEquals(listOf("read 007"), events)
        prompt("BLOCK")
        confirm()
        control("UNBLOCK").assertIsDisplayed()
        prompt("BLOCK_DOMAIN", domain)
        confirm()
        control("UNBLOCK_DOMAIN").assertIsDisplayed()
        control("UNBLOCK").assertIsDisplayed()
        runOnIdle { root.onBack() }
        runOnIdle { root.onBack() }
        catalog()
        control("undo-007").assertDoesNotExist()
        control("BLOCKED").performClick()
        control("undo-007").assertIsDisplayed()
        control("DOMAINS").performClick()
        control("undo-$domain").assertIsDisplayed()
        assertEquals(
            listOf("read 007", "block 007 true", "domain people.example true", "mutes null", "blocks null", "domains null"),
            events,
        )
    }

    @Test
    fun pendingBlockCannotBeRepeatedAndItsReceiptExpiresWithTheSession() {
        val gate = CompletableDeferred<Unit>()
        blockReceipt = gate
        mounted { root ->
            safety()
            prompt("BLOCK")
            val submit = control("confirm").action()
            confirm()
            control("BLOCK").assertIsNotEnabled()
            control("MUTE").assertIsNotEnabled()
            runOnIdle {
                submit()
                account.token = "other"
                account.token = credentials.token
                gate.complete(Unit)
                submit()
            }
            control("UNBLOCK").assertDoesNotExist()
            runOnIdle {
                val child = assertIs<Child.Moderation>(root.childStack.value.active.instance)
                assertTrue(child.component.model.value.expiredSession)
                assertEquals(listOf("read 007", "block 007 true"), events)
            }
        }
    }
}

class ModerationDomainNavigationTest : ModerationFixture() {
    @Test
    fun domainUnblockDoesNotRestoreFollowingOrRemoveOtherRestrictions() {
        following = true
        otherDomains = listOf("another.example")
        mounted { root ->
            safety()
            prompt("BLOCK_DOMAIN", domain)
            confirm()
            control("UNBLOCK_DOMAIN").assertExists()
            prompt("BLOCK")
            confirm()
            runOnIdle { root.onBack() }
            runOnIdle { root.onBack() }
            catalog()
            control("DOMAINS").performClick()
            prompt("undo-$domain", domain)
            confirm()
            control("undo-another.example").assertIsDisplayed()
            control("BLOCKED").performClick()
            control("undo-007").assertIsDisplayed()
            runOnIdle { root.onBack() }
            onNodeWithContentDescription("Home").performClick()
            onNodeWithText("Alex").performClick()
            runOnIdle {
                val profile = assertIs<Child.AccountProfile>(root.childStack.value.active.instance)
                assertEquals(false, profile.component.model.value.relationship?.following)
                assertTrue(events.none { it.startsWith("follow ") })
            }
        }
    }

    @Test
    fun removingOneDomainKeepsOtherDomainsAndPersonalBlocksWithoutFollowingAgain() {
        flags = flags.copy(blocking = true, domainBlocking = true)
        otherDomains = listOf("another.example")
        val width = mutableStateOf(480.dp)
        mounted(wrap = { content -> Box(Modifier.width(width.value)) { content() } }) {
            catalog()
            control("DOMAINS").performClick()
            prompt("undo-$domain", domain)
            onNodeWithText(
                "Individual account blocks will remain. Previous follows will not be restored.", substring = true,
            ).assertIsDisplayed()
            control("cancel").performClick()
            assertEquals(listOf("mutes null", "domains null"), events)
            prompt("undo-$domain", domain)
            confirm()
            control("undo-$domain").assertDoesNotExist()
            control("DOMAINS").assertIsSelected()
            runOnIdle { width.value = 160.dp }
            control("menu").assertTextContains("Blocked domains")
            control("undo-another.example").assertIsDisplayed()
            runOnIdle { width.value = 480.dp }
            control("DOMAINS").assertIsSelected()
            control("BLOCKED").performClick()
            control("undo-007").assertIsDisplayed()
            control("DOMAINS").performClick()
            control("undo-another.example").assertIsDisplayed()
            control("undo-$domain").assertDoesNotExist()
            assertEquals(
                listOf("mutes null", "domains null", "domain people.example false", "blocks null", "domains null"), events,
            )
        }
    }

    @Test
    fun actualListsRemoveOnlyTheChosenRestrictionAndProfileReopensWithUpdatedServerState() {
        flags = flags.copy(blocking = true, domainBlocking = true)
        mounted { root ->
            safety()
            control("UNMUTE").assertIsSelected()
            control("MUTE").performClick().assertIsSelected()
            control("UNBLOCK").assertExists()
            control("UNBLOCK_DOMAIN").assertExists()
            runOnIdle { root.onBack() }
            runOnIdle { root.onBack() }
            catalog()
            control("MUTED").assertIsSelected()
            prompt("undo-007")
            confirm()
            control("undo-007").assertDoesNotExist()
            control("BLOCKED").performClick()
            prompt("undo-007")
            confirm()
            control("undo-007").assertDoesNotExist()
            control("DOMAINS").performClick()
            prompt("undo-$domain", domain)
            confirm()
            control("undo-$domain").assertDoesNotExist()
            control("MUTED").performClick()
            control("undo-007").assertDoesNotExist()
            runOnIdle { root.onBack() }
            onNodeWithContentDescription("Home").performClick()
            safety()
            control("UNMUTE").assertIsSelected()
            control("BLOCK").assertExists()
            control("BLOCK_DOMAIN").assertExists()
            assertEquals(
                listOf(
                    "read 007", "mute 007 false", "mutes null", "unmute 007", "blocks null", "block 007 false",
                    "domains null", "domain people.example false", "mutes null", "read 007",
                ),
                events,
            )
        }
    }

    @Test
    fun rejectedMuteRequiresSuccessfulReadThenExplicitChoiceAndLostReceiptDoesNotRepeat() {
        refuseWrite = true
        mounted {
            safety()
            val stale = control("MUTE").action()
            control("MUTE").performClick()
            runOnIdle {
                failedRead = true
                stale()
            }
            control("check").performClick()
            runOnIdle {
                failedRead = false
                refuseWrite = false
                loseReceipt = true
            }
            control("check").performClick()
            control("UNMUTE").assertIsSelected()
            runOnIdle {
                stale()
                assertEquals(listOf("read 007", "mute 007 false", "read 007", "read 007"), events)
            }
            control("MUTE").performClick()
            control("check").performClick()
            control("MUTE").assertIsSelected()
            assertEquals(listOf("read 007", "mute 007 false", "read 007", "read 007", "mute 007 false", "read 007"), events)
        }
    }

    @Test
    fun unconfirmedRemovalKeepsItsTargetUntilTheAffectedListIsRead() {
        flags = flags.copy(domainBlocking = true)
        loseReceipt = true
        mounted {
            catalog()
            control("DOMAINS").performClick()
            prompt("undo-$domain", domain)
            val obsolete = control("confirm").action()
            confirm()
            control("undo-$domain").assertExists()
            runOnIdle { obsolete() }
            control("check").performClick()
            control("undo-$domain").assertDoesNotExist()
            control("DOMAINS").assertIsSelected()
            assertEquals(listOf("mutes null", "domains null", "domain $domain false", "domains null"), events)
        }
    }

    @Test
    fun firstPageAndContinuationRetryKeepOpaqueCursorAndDistinctAccounts() {
        failedRead = true
        flags = flags.copy(muting = true)
        more = true
        failPage = true
        mounted {
            catalog()
            onNodeWithText("No muted accounts").assertDoesNotExist()
            runOnIdle { failedRead = false }
            control("retry").performClick()
            control("more").performClick()
            control("undo-007").assertIsDisplayed()
            runOnIdle { failPage = false }
            control("retry").performClick()
            control("undo-007").assertIsDisplayed()
            control("undo-7").assertIsDisplayed()
            control("more").assertDoesNotExist()
            assertEquals(listOf("mutes null", "mutes null", "mutes 0008", "mutes 0008"), events)
        }
    }

    @Test
    fun staleListConfirmationAndActionAreInertAcrossSessionRoundTrip() {
        flags = flags.copy(muting = true)
        mounted { root ->
            catalog()
            val undo = control("undo-007").action()
            prompt("undo-007")
            val confirm = control("confirm").action()
            runOnIdle {
                account.token = "other"
                account.token = credentials.token
                confirm()
                undo()
            }
            onNodeWithText("@${author.acct}", useUnmergedTree = true).assertDoesNotExist()
            control("confirm").assertDoesNotExist()
            runOnIdle {
                confirm()
                undo()
                val model = assertIs<Child.Moderation>(root.childStack.value.active.instance).component.model.value
                assertTrue(model.expiredSession && model.entries.isEmpty() && model.confirmation == null)
                assertEquals(listOf("mutes null"), events)
            }
        }
    }

    @Test
    fun lateRelationshipAndCapturedMuteCannotActAfterTokenRoundTrip() = mounted { root ->
        safety()
        val mute = control("MUTE").action()
        val gate = CompletableDeferred<SafetyRelationship>()
        runOnIdle {
            root.onBack()
            pending = gate
        }
        onNodeWithContentDescription("Profile actions").performClick()
        onNodeWithText("Account safety").performClick()
        control("UNMUTE").assertDoesNotExist()
        runOnIdle {
            account.token = "other"
            account.token = credentials.token
            gate.complete(flags.copy(muting = true))
            mute()
        }
        control("handle").assertDoesNotExist()
        control("MUTE").assertDoesNotExist()
        runOnIdle {
            val model = assertIs<Child.Moderation>(root.childStack.value.active.instance).component.model.value
            assertTrue(model.expiredSession && model.handle == null && model.relationship == null)
            assertEquals(listOf("read 007", "read 007"), events)
        }
    }

    @Test
    fun cancelRestoresPartlyClippedActionAndAdaptiveSelectorRetainsBlockedSection() {
        val width = mutableStateOf(480.dp)
        blocked = List(48) { author.copy(id = "b$it", acct = "person$it@$domain") }
        mounted(wrap = { content -> Box(Modifier.width(width.value)) { content() } }) {
            catalog()
            control("BLOCKED").performClick()
            val list = control("list").performScrollToIndex(12)
            val undo = control("undo-b12")
            val top = list.getUnclippedBoundsInRoot().top
            val delta = undo.getUnclippedBoundsInRoot().top - top
            list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, delta.value + 8f) }
            val clipped = undo.getUnclippedBoundsInRoot()
            assertTrue(clipped.top < top && clipped.bottom > top)
            undo.performTouchInput { click() }
            control("cancel").performClick()
            assertEquals(clipped.top, undo.assertIsFocused().getUnclippedBoundsInRoot().top)
            runOnIdle { width.value = 160.dp }
            control("menu").assertIsDisplayed().assertTextContains("Blocked accounts")
            undo.assertIsDisplayed()
            runOnIdle { width.value = 480.dp }
            control("menu").assertDoesNotExist()
            control("BLOCKED").assertIsSelected()
            assertEquals(clipped.top, undo.assertIsFocused().getUnclippedBoundsInRoot().top)
            assertEquals(listOf("mutes null", "blocks null"), events)
        }
    }

    @Test
    fun fullAddressesAndControlsFitLargeTextInBothLocalesAndThemes() {
        author = author.copy(acct = "alexander.long.name@community.federated.example")
        flags = flags.copy(muting = true)
        for (ru in listOf(false, true)) for (dark in listOf(false, true)) {
            mounted(sheet = true, locale = if (ru) Locale("ru") else Locale.ENGLISH, dark = dark) { root ->
                safety(ru)
                control("MUTE").assertIsSelected()
                for (tag in listOf("handle", "UNMUTE", "MUTE", "MUTE_WITH_NOTIFICATIONS", "BLOCK", "BLOCK_DOMAIN", "report")) {
                    val node = control(tag).performScrollTo().assertIsDisplayed()
                    val bounds = node.getUnclippedBoundsInRoot()
                    assertTrue(bounds.left >= 0.dp && bounds.right <= 320.dp)
                    if (tag != "handle") node.assertHeightIsAtLeast(48.dp)
                }
                runOnIdle { root.onBack() }
                runOnIdle { root.onBack() }
                catalog(ru)
                onNodeWithText("@${author.acct}").assertIsDisplayed()
                control("undo-007").assertHeightIsAtLeast(48.dp).requestFocus().key(Key.Enter)
                control("cancel").performClick()
                control("undo-007").assertIsFocused()
                if (ru || onAllNodes(hasTestTag("moderation-menu")).fetchSemanticsNodes().isNotEmpty()) {
                    control("menu").performClick()
                }
                control("MUTED").assertIsSelected()
                control("BLOCKED").performClick()
                control("undo-007").assertDoesNotExist()
                assertEquals(listOf("read 007", "mutes null", "blocks null"), events.takeLast(3))
            }
        }
    }
}
