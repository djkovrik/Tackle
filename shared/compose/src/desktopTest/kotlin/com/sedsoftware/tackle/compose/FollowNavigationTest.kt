@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.requestFocus
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.SessionRevisionSource
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.domain.model.FollowOptions
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.Relationship
import com.sedsoftware.tackle.root.RootComponent
import java.util.Locale
import com.sedsoftware.tackle.root.WindowClose
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow

class FollowNavigationTest : PostCommandsFixture() {
    private val initial = FollowOptions(reblogs = false, notify = true, languages = listOf("ru", "zz"))
    private var server = Relationship(other.account.id, following = true, followedBy = true, options = initial)
    private val follows = mutableListOf<Pair<String, FollowOptions?>>()
    private val withdrawals = mutableListOf<String>()
    private var locked = false
    private var acceptImmediately = false
    private var reject = false
    private var loseReceipt = false
    private var reads = 0
    private var delayed: CompletableDeferred<Unit>? = null
    private var confirmed: FollowOptions? = null

    override val editorLocales: List<AppLocale>
        get() = if (Locale.getDefault().language == "ru") {
            listOf(AppLocale("Английский", "en"), AppLocale("Русский", "ru"))
        } else {
            listOf(AppLocale("English", "en"), AppLocale("Russian", "ru"))
        }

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
        override suspend fun getAccount(id: String) = other.account.copy(id = id, locked = locked, showFeatured = false)
        override suspend fun getFamiliarFollowers(id: String) = emptyList<Account>()
        override suspend fun getRelationships(ids: List<String>): List<Relationship> {
            reads++
            check(ids.single() == server.id)
            return listOf(server)
        }

        override suspend fun follow(id: String, options: FollowOptions?): Relationship {
            follows += id to options
            delayed?.await()
            if (reject) throw TackleException.RemoteServerException(null, REFUSED, null)
            server = when {
                options != null -> server.copy(options = confirmed ?: options)
                acceptImmediately -> server.copy(following = true)
                else -> server.copy(requested = true)
            }
            if (loseReceipt) error("Receipt lost")
            return server
        }

        override suspend fun unfollow(id: String): Relationship {
            withdrawals += id
            if (reject) throw TackleException.RemoteServerException(null, REFUSED, null)
            server = server.copy(following = false, requested = false)
            return server
        }
    }

    private fun ComposeUiTest.enterSettings(ru: Boolean = false) {
        onNodeWithTag("follow.status").performScrollTo().requestFocus().key(Key.Enter)
        onNodeWithText(if (ru) "Настройки подписки" else "Follow settings").performScrollTo().performClick()
        onNodeWithTag("follow.save").assertIsNotEnabled()
    }

    @Test
    fun closeProtectsNestedLanguagesAndNeverQueuesExitDuringSave() {
        rows = listOf(other)
        val gate = CompletableDeferred<Unit>()
        delayed = gate
        mounted { root ->
            onNodeWithText("Alex").performClick()
            enterSettings()
            onNodeWithTag("follow.languages").performScrollTo().performClick()
            onNodeWithTag("follow.language.zz").performScrollTo().performClick()
            val close = root.windowClose
            runOnIdle { close.request { error("lost language") } }
            onNodeWithText("Stay").assertIsFocused().performClick()
            onNodeWithTag("follow.language.zz").assertIsOff()
            onNodeWithTag("follow.done").performClick()
            runOnIdle {
                close.request { error("lost follow settings") }
                val decision = close.prompt.value as WindowClose.Prompt.Confirm
                assertEquals(setOf(WindowClose.Form.Follow), decision.forms)
                decision.stay()
                assertTrue(follows.isEmpty())
            }
            onNodeWithTag("follow.save").performClick()
            runOnIdle {
                close.request { error("pending save") }
                assertEquals(WindowClose.Prompt.Saving, close.prompt.value)
                gate.complete(Unit)
            }
            runOnIdle {
                assertEquals(WindowClose.Prompt.Idle, close.prompt.value)
                assertEquals(listOf("ru"), follows.single().second?.languages)
            }
        }
    }

    @Test
    fun closeReplacesLocalDiscardAndEscapeKeepsChanges() {
        rows = listOf(other)
        mounted { root ->
            onNodeWithText("Alex").performClick()
            enterSettings()
            val languages = onNodeWithTag("follow.languages")
            languages.performClick()
            onNodeWithTag("follow.language.zz").performClick()
            onNodeWithTag("follow.done").performClick()
            languages.assertIsFocused().key(Key.Escape)
            onNodeWithTag("follow.continue").assertIsFocused()
            runOnIdle { root.windowClose.request { error("discarded") } }
            onNodeWithTag("follow.discard").assertDoesNotExist()
            onNodeWithText("Stay").assertIsFocused().key(Key.Escape)
            languages.performClick()
            onNodeWithTag("follow.language.zz").assertIsOff()
            assertTrue(follows.isEmpty())
        }
    }

    @Test
    fun plainFollowProtectsWindowDuringWrite() {
        rows = listOf(other)
        server = server.copy(following = false)
        val gate = CompletableDeferred<Unit>()
        delayed = gate
        mounted { root ->
            onNodeWithText("Alex").performClick()
            onNodeWithTag("follow.status").performClick()
            runOnIdle {
                root.assertSavingTwice()
                gate.complete(Unit)
            }
            runOnIdle {
                root.assertNoQueuedExit()
                assertEquals(1, follows.size)
            }
        }
    }

    @Test
    fun lateDismissCannotCloseReopenedMenu() {
        val menu = com.sedsoftware.tackle.compose.ui.reactions.FollowMenu()
        val first = menu.open()
        val dismiss = { menu.dismiss(first) }
        assertTrue(dismiss())
        val second = menu.open()
        assertTrue(!dismiss())
        assertTrue(menu.current === second && menu.dismiss(second))
    }

    @Test
    fun englishDialogCommitsOnlyOnOuterSave() = resetLanguages(false)

    @Test
    fun narrowRussianDarkSheetCommitsOnlyOnOuterSave() = resetLanguages(true)

    private fun resetLanguages(ru: Boolean) {
        rows = listOf(other)
        mounted(sheet = ru, locale = if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH, dark = ru) {
            onNodeWithText("Alex").performClick()
            enterSettings(ru)
            val languages = onNodeWithTag("follow.languages")
            val notify = onNodeWithTag("follow.notify")
            val boosts = onNodeWithTag("follow.reblogs")
            boosts.assertIsOff()
            notify.assertIsOn().performScrollTo().performClick()
            languages.assertTextContains("ZZ", substring = true).performScrollTo().performClick()
            val search = onNodeWithTag("follow.search")
            search.assertIsFocused().performTextInput(" ZZ ")
            onNodeWithTag("follow.language.zz").assertIsOn()
            onNodeWithTag("follow.language.ru").assertDoesNotExist()
            search.performTextReplacement(if (ru) "рУс" else "rUs")
            onNodeWithTag("follow.language.ru").assertIsOn()
            onNodeWithTag("follow.language.zz").assertDoesNotExist()
            val all = onNodeWithTag("follow.all")
            all.performScrollTo().performClick()
            val abandoned = onNodeWithTag("follow.done").action()
            search.requestFocus().key(Key.Escape)
            languages.assertIsFocused().assertTextContains("ZZ", substring = true)
            boosts.assertIsOff()
            notify.assertIsOff()
            runOnIdle { assertTrue(follows.isEmpty()) }
            languages.performScrollTo().performClick()
            runOnIdle { abandoned() }
            onNodeWithTag("follow.language.ru").assertIsOn()
            onNodeWithTag("follow.language.zz").assertIsOn()
            all.performScrollTo().performClick()
            onNodeWithTag("follow.done").performClick()
            val summary = if (ru) "Все языки" else "All languages"
            languages.assertTextContains(summary)
            val gate = CompletableDeferred<Unit>()
            runOnIdle {
                assertTrue(follows.isEmpty())
                delayed = gate
            }
            val save = onNodeWithTag("follow.save")
            val duplicate = save.action()
            save.performClick()
            save.assertIsNotEnabled()
            val expected = listOf("2" to FollowOptions(reblogs = false, notify = false, languages = emptyList()))
            runOnIdle {
                duplicate()
                assertEquals<List<Pair<String, FollowOptions?>>>(expected, follows)
                gate.complete(Unit)
            }
            save.assertDoesNotExist()
            enterSettings(ru)
            boosts.assertIsOff()
            notify.assertIsOff()
            languages.assertTextContains(summary)
            runOnIdle {
                assertEquals<List<Pair<String, FollowOptions?>>>(expected, follows)
                assertTrue(withdrawals.isEmpty())
            }
        }
    }

    @Test
    fun editInvalidatesCapturedRetryAndReopenUsesServerOptions() {
        rows = listOf(other)
        reject = true
        mounted(sheet = true) {
            onNodeWithText("Alex").performClick()
            enterSettings()
            onNodeWithTag("follow.reblogs").performScrollTo().performClick()
            val save = onNodeWithTag("follow.save")
            save.performClick()
            val retry = onNodeWithTag("follow.retry")
            val stale = retry.performScrollTo().action()
            onNodeWithTag("follow.reblogs").assertIsOn()
            onNodeWithTag("follow.notify").assertIsOn().performScrollTo().performClick()
            retry.assertDoesNotExist()
            val first = "2" to initial.copy(reblogs = true)
            runOnIdle {
                reject = false
                confirmed = initial.copy(languages = listOf("en"))
                stale()
                assertEquals<List<Pair<String, FollowOptions?>>>(listOf(first), follows)
            }
            save.performClick()
            save.assertDoesNotExist()
            enterSettings()
            onNodeWithTag("follow.reblogs").assertIsOff()
            onNodeWithTag("follow.notify").assertIsOn()
            onNodeWithTag("follow.languages").assertTextContains("English")
            runOnIdle {
                assertEquals<List<Pair<String, FollowOptions?>>>(listOf(first, "2" to initial.copy(reblogs = true, notify = false)), follows)
                assertTrue(withdrawals.isEmpty())
            }
        }
    }

    @Test
    fun escapePromptsBeforeDiscardAndKeepsPickerChangesLocal() {
        rows = listOf(other)
        mounted {
            onNodeWithText("Alex").performClick()
            enterSettings()
            val languages = onNodeWithTag("follow.languages")
            languages.performClick()
            onNodeWithTag("follow.language.zz").assertIsOn().performClick()
            onNodeWithTag("follow.done").performClick()
            languages.assertIsFocused().key(Key.Escape)
            onNodeWithTag("follow.continue").assertIsFocused().key(Key.Enter)
            languages.performClick()
            onNodeWithTag("follow.language.zz").assertIsOff()
            onNodeWithTag("follow.back").performClick()
            onNodeWithTag("follow.close").performClick()
            onNodeWithTag("follow.discard").performClick()
            enterSettings()
            languages.assertTextContains("ZZ", substring = true)
            runOnIdle { assertTrue(follows.isEmpty() && withdrawals.isEmpty()) }
        }
    }

    @Test
    fun lostReceiptRequiresOneReadAndNoSecondPost() {
        rows = listOf(other)
        loseReceipt = true
        mounted {
            onNodeWithText("Alex").performClick()
            enterSettings()
            onNodeWithTag("follow.notify").performClick()
            val save = onNodeWithTag("follow.save")
            val stale = save.action()
            save.performClick()
            save.assertDoesNotExist()
            enterSettings()
            onNodeWithTag("follow.notify").assertIsOff()
            runOnIdle {
                stale()
                assertEquals(2, reads)
                assertEquals<List<Pair<String, FollowOptions?>>>(listOf("2" to initial.copy(notify = false)), follows)
                assertTrue(withdrawals.isEmpty())
            }
        }
    }

    @Test
    fun confirmedOpenFollowImmediatelyEnablesSettings() {
        rows = listOf(other)
        server = server.copy(following = false)
        acceptImmediately = true
        mounted { root ->
            onNodeWithText("Alex").performClick()
            val profile = runOnIdle { (root.childStack.value.active.instance as RootComponent.Child.AccountProfile).component }
            val before = runOnIdle { requireNotNull(profile.model.value.account).followersCount }
            onNodeWithText("Follows you").assertExists()
            onNodeWithTag("follow.status").assertTextContains("Follow").performClick()
            onNodeWithTag("follow.status").assertTextContains("Following")
            enterSettings()
            runOnIdle {
                assertEquals<List<Pair<String, FollowOptions?>>>(listOf("2" to null), follows)
                assertEquals(before + 1, profile.model.value.account?.followersCount)
            }
        }
    }

    @Test
    fun restoredCredentialsCannotReviveSettingsCallbackOrLateUnauthorizedResponse() {
        rows = listOf(other)
        val gate = CompletableDeferred<Unit>()
        delayed = gate
        mounted { root ->
            onNodeWithText("Alex").performClick()
            enterSettings()
            onNodeWithTag("follow.notify").performClick()
            val save = onNodeWithTag("follow.save")
            val stale = save.action()
            save.performClick()
            save.assertIsNotEnabled()
            runOnIdle {
                account.token = "temporary"
                account.token = credentials.token
                gate.completeExceptionally(TackleException.RemoteServerException(null, EXPIRED, null))
                stale()
            }
            runOnIdle {
                val profile = (root.childStack.value.active.instance as RootComponent.Child.AccountProfile).component
                assertEquals(initial, profile.model.value.relationship?.options)
                assertEquals(credentials.token, account.token)
                assertEquals<List<Pair<String, FollowOptions?>>>(listOf("2" to initial.copy(notify = false)), follows)
                assertEquals(1, reads)
            }
        }
    }

    @Test
    fun privateRequestCancellationAndConfirmedWithdrawal() = pendingRequest(true)

    @Test
    fun remoteOpenRequestCancellationAndConfirmedWithdrawal() = pendingRequest(false)

    private fun pendingRequest(privateAccount: Boolean) {
        rows = listOf(other)
        locked = privateAccount
        server = server.copy(following = false)
        mounted { root ->
            onNodeWithText("Alex").performClick()
            val profile = runOnIdle { (root.childStack.value.active.instance as RootComponent.Child.AccountProfile).component }
            val before = runOnIdle { profile.model.value.account?.followersCount }
            val status = onNodeWithTag("follow.status")
            val label = if (locked) "Request to follow" else "Follow"
            status.assertTextContains(label).performClick()
            status.assertTextContains("Request sent").performClick()
            onNodeWithText("Follow settings").assertDoesNotExist()
            onNodeWithText("Withdraw request").performClick()
            onNodeWithTag("follow.address").assertTextContains("@alex@example.org").assertIsDisplayed()
            val confirm = onNodeWithTag("follow.confirm")
            val cancelled = confirm.action()
            onNodeWithTag("follow.cancel").assertIsFocused().key(Key.Enter)
            status.assertIsFocused().performClick()
            onNodeWithText("Withdraw request").performClick()
            runOnIdle {
                cancelled()
                assertTrue(withdrawals.isEmpty())
                assertEquals(before, profile.model.value.account?.followersCount)
            }
            val duplicate = confirm.action()
            confirm.performClick()
            status.assertTextContains(label)
            onNodeWithText("Follows you").assertExists()
            runOnIdle {
                duplicate()
                assertEquals<List<Pair<String, FollowOptions?>>>(listOf("2" to null), follows)
                assertEquals(listOf("2"), withdrawals)
                assertEquals(before, profile.model.value.account?.followersCount)
            }
        }
    }

    @Test
    fun rejectedUnfollowKeepsStatusUntilOneExplicitRetry() {
        rows = listOf(other)
        reject = true
        mounted {
            onNodeWithText("Alex").performClick()
            val status = onNodeWithTag("follow.status")
            status.performClick()
            onNodeWithText("Unfollow").performClick()
            onNodeWithTag("follow.confirm").performClick()
            status.assertTextContains("Following")
            val retry = onNodeWithTag("follow.retry").performScrollTo()
            val stale = retry.action()
            runOnIdle {
                assertEquals(listOf("2"), withdrawals)
                reject = false
            }
            retry.performClick()
            status.assertTextContains("Follow")
            runOnIdle {
                stale()
                assertEquals(listOf("2", "2"), withdrawals)
                assertTrue(follows.isEmpty())
            }
        }
    }
}

private const val REFUSED = 422
private const val EXPIRED = 401
