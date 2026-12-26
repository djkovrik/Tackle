@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.requestFocus
import com.sedsoftware.tackle.domain.TackleException.RemoteServerException
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.SessionRevisionSource
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.FollowOptions
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.Relationship
import com.sedsoftware.tackle.root.RootComponent
import com.sedsoftware.tackle.root.WindowClose
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.pause
import com.arkivanov.essenty.lifecycle.resume
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow

class ProfileDetailsNavigationTest : PostCommandsFixture() {
    private var server = Relationship("2", note = "only me")
    private val notes = mutableListOf<Pair<String, String>>()
    private val removals = mutableListOf<String>()
    private val subscriptions = mutableListOf<String>()
    private var reads = 0
    private var reject = false
    private var lost = false
    private var offline = false
    private var guest = false
    private var gate: CompletableDeferred<Unit>? = null

    override fun testSettings(instance: Instance, own: Account): TackleSettings {
        val base = super.testSettings(instance, own)
        account = object : TackleSettings by base, SessionRevisionSource {
            override var ownId = base.ownId
                get() = if (guest) "" else field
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
        override suspend fun getAccount(id: String) = other.account.copy(
            id = id, showFeatured = false, followersCount = 947, followingCount = 218,
        )

        override suspend fun getFamiliarFollowers(id: String) = emptyList<Account>()

        override suspend fun getRelationships(ids: List<String>): List<Relationship> {
            reads++
            check(ids == listOf("2") && !offline)
            return listOf(server)
        }

        override suspend fun setAccountNote(id: String, note: String): Relationship {
            notes += id to note
            return write(server.copy(note = note))
        }

        override suspend fun removeFollower(id: String): Relationship {
            removals += id
            return write(server.copy(followedBy = false))
        }

        override suspend fun unfollow(id: String) = server.also { subscriptions += "unfollow/$id" }
        override suspend fun follow(id: String, options: FollowOptions?) = server.also { subscriptions += "follow/$id" }
    }

    private suspend fun write(result: Relationship): Relationship {
        gate?.await()
        if (reject) throw RemoteServerException(null, REJECTED, null)
        server = result
        check(!lost)
        return result
    }

    private fun RootComponent.profile() = (childStack.value.active.instance as RootComponent.Child.AccountProfile).component

    private fun ComposeUiTest.openRemoval() {
        onNodeWithContentDescription("Profile actions").performClick()
        onNodeWithText("Remove follower").performScrollTo().performClick()
        onNodeWithTag("detail.address").assertTextContains("@alex@example.org")
        onNodeWithTag("detail.cancel").assertIsFocused()
    }

    private fun ComposeUiTest.hidden() {
        onNodeWithText("only me", substring = true).assertDoesNotExist()
        onNodeWithContentDescription("only me", substring = true).assertDoesNotExist()
        onNodeWithText("only me", substring = true, useUnmergedTree = true).assertDoesNotExist()
        onNodeWithContentDescription("only me", substring = true, useUnmergedTree = true).assertDoesNotExist()
        onNodeWithTag("note.text").assertDoesNotExist()
    }

    @Test
    fun replacingIdleSessionClosesNoteAndInvalidatesCapturedSave() {
        rows = listOf(other)
        mounted(version = 10) { root ->
            onNodeWithText("Alex").performClick()
            onNodeWithTag("note.row").performScrollTo().performClick()
            onNodeWithTag("note.text").performTextReplacement("only me draft")
            val save = onNodeWithTag("detail.confirm").action()
            runOnIdle { account.token = "replacement" }
            hidden()
            runOnIdle {
                assertEquals(null, root.profile().model.value.detail)
                assertEquals("", root.profile().model.value.relationship?.note)
                account.token = credentials.token
                save()
            }
            hidden()
            runOnIdle { assertTrue(notes.isEmpty()) }
        }
    }

    @Test
    fun windowCloseProtectsPrivateDraftAndDoesNotQueueExitWhileSaving() {
        rows = listOf(other)
        val pending = CompletableDeferred<Unit>()
        gate = pending
        mounted(version = 10) { root ->
            onNodeWithText("Alex").performClick()
            onNodeWithTag("note.row").performScrollTo().performClick()
            val field = onNodeWithTag("note.text")
            field.performTextReplacement("private draft")
            runOnIdle {
                root.openPushNotifications { true }
                assertEquals("private draft", root.profile().model.value.detail?.draft)
                root.onBack()
                root.windowClose.request { error("unexpected exit") }
                val prompt = root.windowClose.prompt.value as WindowClose.Prompt.Confirm
                assertEquals(setOf(WindowClose.Form.PrivateNote), prompt.forms)
                prompt.stay()
                prompt.discard()
            }
            field.assertTextContains("private draft")
            onNodeWithTag("detail.confirm").performScrollTo().performClick()
            runOnIdle {
                root.openPushNotifications { true }
                assertTrue(root.profile().model.value.relationshipBusy)
                root.windowClose.request { error("unexpected exit") }
                assertSame(WindowClose.Prompt.Saving, root.windowClose.prompt.value)
                pending.complete(Unit)
            }
            runOnIdle {
                assertSame(WindowClose.Prompt.Idle, root.windowClose.prompt.value)
                assertEquals(listOf("2" to "private draft"), notes)
            }
        }
    }

    @Test
    fun unchangedNoteAllowsPushAndWindowClose() {
        rows = listOf(other)
        mounted { root ->
            onNodeWithText("Alex").performClick()
            onNodeWithTag("note.row").performScrollTo().performClick()
            runOnIdle {
                var closed = false
                root.windowClose.request { closed = true }
                assertTrue(closed)
                root.openPushNotifications { true }
                assertTrue(root.childStack.value.active.instance is RootComponent.Child.Main)
                assertTrue(notes.isEmpty())
            }
        }
    }

    @Test
    fun failedResumeInNoteKeepsDraftUntilReadAndExplicitSave() = failedResume(false)

    @Test
    fun failedResumeInRemovalRequiresNewConfirmationAfterRead() = failedResume(true)

    private fun failedResume(remove: Boolean) {
        rows = listOf(other)
        server = server.copy(followedBy = true)
        val lifecycle = LifecycleRegistry()
        mounted(version = 10, lifecycle = lifecycle) { root ->
            onNodeWithText("Alex").performClick()
            if (remove) openRemoval() else {
                onNodeWithTag("note.row").performScrollTo().performClick()
                onNodeWithTag("note.text").performTextReplacement("keep draft")
            }
            val old = onNodeWithTag("detail.confirm").action()
            runOnIdle {
                offline = true
                lifecycle.pause()
                lifecycle.resume()
            }
            val check = onNodeWithTag("detail.check")
            check.performClick()
            runOnIdle {
                offline = false
                old()
                assertTrue(root.profile().model.value.relationshipFailed)
                assertTrue(notes.isEmpty() && removals.isEmpty())
            }
            check.performClick()
            if (!remove) onNodeWithTag("note.text").assertTextContains("keep draft")
            runOnIdle {
                old()
                assertTrue(notes.isEmpty() && removals.isEmpty())
            }
            onNodeWithTag("detail.confirm").performClick()
            runOnIdle {
                if (remove) assertEquals(listOf("2"), removals)
                else assertEquals(listOf("2" to "keep draft"), notes)
            }
        }
    }

    @Test
    fun hiddenWithoutFollowingAndOnlyLatestDraftIsWritten() {
        rows = listOf(other)
        reject = true
        mounted(version = 10) { root ->
            onNodeWithText("Alex").performClick()
            hidden()
            val row = onNodeWithTag("note.row")
            row.performScrollTo().requestFocus().key(Key.Enter)
            val field = onNodeWithTag("note.text")
            field.assertIsFocused().assertTextContains("only me")
            val save = onNodeWithTag("detail.confirm")
            save.assertIsNotEnabled()
            field.performTextReplacement("x".repeat(OVER_LIMIT))
            save.assertIsNotEnabled()
            field.performTextReplacement("first")
            save.performScrollTo().performClick()
            val stale = onNodeWithTag("detail.retry").performScrollTo().action()
            val latest = "  changed & +\nстрока  "
            field.performTextReplacement(latest)
            onNodeWithTag("detail.retry").assertDoesNotExist()
            runOnIdle {
                stale()
                assertEquals("only me", root.profile().model.value.relationship?.note)
                assertEquals(listOf("2" to "first"), notes)
                reject = false
            }
            save.performScrollTo().performClick()
            row.assertIsFocused()
            field.assertDoesNotExist()
            row.performClick()
            field.assertTextContains(latest)
            onNodeWithTag("note.delete").performScrollTo().performClick()
            onNodeWithTag("detail.cancel").assertIsFocused().key(Key.Enter)
            field.assertTextContains(latest).performTextReplacement("")
            save.performScrollTo().performClick()
            runOnIdle { assertEquals(2, notes.size) }
            save.performScrollTo().performClick()
            row.assertDoesNotExist()
            runOnIdle {
                assertEquals(listOf("2" to "first", "2" to latest, "2" to ""), notes)
                assertEquals("", root.profile().model.value.relationship?.note)
                assertTrue(subscriptions.isEmpty() && removals.isEmpty())
            }
        }
    }

    @Test
    fun firstNoteFromRussianSheetKeepsDraftThroughCancelledDiscard() {
        rows = listOf(other)
        server = server.copy(note = "")
        mounted(sheet = true, dark = true, locale = Locale.forLanguageTag("ru")) {
            onNodeWithText("Alex").performClick()
            onNodeWithTag("note.row").assertDoesNotExist()
            onNodeWithContentDescription("Действия профиля").performClick()
            onNodeWithText("Личная заметка").performScrollTo().performClick()
            val field = onNodeWithTag("note.text")
            field.assertIsFocused().performTextReplacement("встреча")
            runOnIdle { assertTrue(systemBack.back()) }
            onNodeWithTag("detail.cancel").assertIsFocused().key(Key.Enter)
            field.assertTextContains("встреча").requestFocus().key(Key.Escape)
            onNodeWithTag("detail.confirm").performScrollTo().performClick()
            field.assertDoesNotExist()
            runOnIdle { assertTrue(notes.isEmpty()) }
            onNodeWithContentDescription("Действия профиля").performClick()
            onNodeWithText("Личная заметка").performScrollTo().performClick()
            field.performTextReplacement("встреча")
            onNodeWithTag("detail.confirm").performScrollTo().performClick()
            onNodeWithTag("note.row").assertExists()
            runOnIdle { assertEquals(listOf("2" to "встреча"), notes) }
        }
    }

    @Test
    fun mutualCancelRejectRetryAndLostReceiptNeverWithdrawOrReplay() {
        rows = listOf(other)
        server = server.copy(following = true, followedBy = true)
        mounted(version = 10) { root ->
            onNodeWithText("Alex").performClick()
            val before = runOnIdle { root.profile().model.value }
            openRemoval()
            onNodeWithText("You will still follow this account.").assertExists()
            val confirm = onNodeWithTag("detail.confirm")
            val cancelled = confirm.action()
            onNodeWithTag("detail.cancel").key(Key.Enter)
            onNodeWithContentDescription("Profile actions").assertIsFocused()
            openRemoval()
            runOnIdle {
                cancelled()
                reject = true
                assertTrue(removals.isEmpty())
            }
            confirm.performClick()
            val retry = onNodeWithTag("detail.retry")
            val stale = retry.action()
            runOnIdle {
                assertEquals(before.account, root.profile().model.value.account)
                assertEquals(before.relationship, root.profile().model.value.relationship)
                reject = false
                offline = true
                lost = true
            }
            retry.performClick()
            val check = onNodeWithTag("detail.check")
            check.performClick()
            runOnIdle {
                stale()
                assertEquals(before.account, root.profile().model.value.account)
                assertEquals(READS_OFFLINE, reads)
                offline = false
            }
            check.performClick()
            onNodeWithText("Follows you").assertDoesNotExist()
            onNodeWithTag("follow.status").assertTextContains("Following")
            onNodeWithContentDescription("Profile actions").performClick()
            onNodeWithText("Remove follower").assertDoesNotExist()
            runOnIdle {
                val after = root.profile().model.value
                assertEquals(before.account?.copy(followingCount = 217), after.account)
                assertEquals(before.relationship?.copy(followedBy = false), after.relationship)
                assertSame(before.feed, after.feed)
                assertEquals(READS_VERIFIED, reads)
                assertEquals(listOf("2", "2"), removals)
                assertTrue(subscriptions.isEmpty() && notes.isEmpty())
            }
        }
    }

    @Test
    fun lostNoteReceiptIsVerifiedWithoutReplayingTheDraft() {
        rows = listOf(other)
        lost = true
        mounted { root ->
            onNodeWithText("Alex").performClick()
            onNodeWithTag("note.row").performScrollTo().performClick()
            val draft = "🌱".repeat(com.sedsoftware.tackle.root.ProfileDetail.LIMIT)
            onNodeWithTag("note.text").performTextReplacement(draft)
            onNodeWithTag("detail.confirm").performScrollTo().performClick()
            onNodeWithTag("note.text").assertDoesNotExist()
            runOnIdle {
                assertEquals(listOf("2" to draft), notes)
                assertEquals(2, reads)
                assertEquals(draft, root.profile().model.value.relationship?.note)
            }
        }
    }

    @Test
    fun followOnlyGuestAndOfflineNeverOfferRemoval() {
        rows = listOf(other)
        server = server.copy(following = true)
        for (mode in listOf("outgoing", "guest", "offline")) {
            offline = mode == "offline"
            guest = mode == "guest"
            mounted(version = 10) { root ->
                onNodeWithText("Alex").performClick()
                if (offline) onNodeWithTag("public.relationship").assertExists()
                runOnIdle { assertTrue(!root.profile().model.value.canRemoveFollower) }
                onNodeWithContentDescription("Profile actions").performClick()
                onNodeWithText("Remove follower").assertDoesNotExist()
                if (mode != "outgoing") onNodeWithText("Private note").assertDoesNotExist()
                assertTrue(removals.isEmpty())
            }
        }
    }

    @Test
    fun restoredCredentialsCannotAcceptLateSuccessOrUnauthorizedReply() {
        rows = listOf(other)
        for (unauthorized in listOf(false, true)) {
            server = server.copy(followedBy = true)
            val pending = CompletableDeferred<Unit>()
            gate = pending
            mounted(version = 10) { root ->
                onNodeWithText("Alex").performClick()
                val before = runOnIdle { root.profile().model.value }
                openRemoval()
                val confirm = onNodeWithTag("detail.confirm")
                val duplicate = confirm.action()
                confirm.performClick()
                confirm.assertIsNotEnabled()
                runOnIdle {
                    duplicate()
                    assertEquals(listOf("2"), removals)
                    account.token = "temporary"
                    account.token = credentials.token
                    if (unauthorized) pending.completeExceptionally(RemoteServerException(null, EXPIRED_SESSION, null))
                    else pending.complete(Unit)
                }
                runOnIdle {
                    assertEquals(before.relationship?.copy(note = ""), root.profile().model.value.relationship)
                    assertEquals(before.account, root.profile().model.value.account)
                    assertEquals(credentials.token, account.token)
                    assertEquals(listOf("2"), removals)
                }
            }
            removals.clear()
        }
    }
}

private const val EXPIRED_SESSION = 401
private const val REJECTED = 422
private const val OVER_LIMIT = 2_001
private const val READS_OFFLINE = 3
private const val READS_VERIFIED = 4
