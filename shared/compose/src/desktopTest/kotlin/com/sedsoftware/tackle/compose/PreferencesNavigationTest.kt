@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
@file:Suppress("MagicNumber")

package com.sedsoftware.tackle.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.SessionRevisionSource
import com.sedsoftware.tackle.domain.api.TacklePlatformTools
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.root.RootComponent.Child
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow

class PreferencesNavigationTest : PostCommandsFixture() {
    private val reads = mutableListOf<CompletableDeferred<UserPreferences>>()
    private val clears = mutableListOf<CompletableDeferred<Unit>>()
    private val remote = UserPreferences(language = "de", expandSpoilers = true)

    override fun testSettings(instance: Instance, own: Account): TackleSettings {
        val base = super.testSettings(instance, own)
        account = object : TackleSettings by base, SessionRevisionSource {
            override val sessionRevision = MutableStateFlow(0L)
            override var token = base.token
                set(value) {
                    field = value
                    sessionRevision.value++
                }
            override var preferences = savedPreferences
            override var useServerPreferences = true
        }
        return account
    }

    override fun authorizedApi(default: AuthorizedApi) = object : AuthorizedApi by super.authorizedApi(default) {
        override suspend fun getPreferences() = CompletableDeferred<UserPreferences>().also { reads += it }.await()
    }

    override fun testTools() = object : TacklePlatformTools by super.testTools() {
        override suspend fun clearImageCaches() = CompletableDeferred<Unit>().also { clears += it }.await()
    }

    private fun ComposeUiTest.control(id: String) = onNodeWithTag("preferences.$id")

    private fun ComposeUiTest.open(ru: Boolean = false) {
        onNodeWithContentDescription(if (ru) "Профиль" else "Profile").performClick()
        onNodeWithTag("profile.settings").performScrollTo().performClick()
        control("loading").assertExists()
    }

    private fun ComposeUiTest.privacy() {
        control("privacy").performScrollTo().performClick()
    }

    private fun ComposeUiTest.prompt() {
        privacy()
        control("clear").performScrollTo().performClick()
        control("confirm").assertIsDisplayed()
    }

    @Test
    fun deviceAndAccountPromptsAreDistinctAndDismissible() = mounted { root ->
        open()
        control("clear").assertDoesNotExist()
        privacy()
        onNodeWithTag("privacy.device").performScrollTo().performClick()
        onNodeWithTag("privacy.settings").assertDoesNotExist()
        onNodeWithTag("privacy.cancel").performClick()
        onNodeWithTag("privacy.account").performScrollTo().performClick()
        onNodeWithTag("privacy.settings").assertExists()
        onNodeWithTag("privacy.cancel").performClick()
        onNodeWithTag("privacy.confirm").assertDoesNotExist()
        assertIs<Child.Privacy>(root.childStack.value.active.instance)
        assertEquals(credentials.token, account.token)
        assertTrue(clears.isEmpty())
    }

    @Test
    fun evictionRemainsProtectedAfterLeavingPreferences() = mounted { root ->
        open()
        prompt()
        control("confirm").performClick()
        runOnIdle {
            assertTrue(systemBack.back())
            assertIs<Child.Preferences>(root.childStack.value.active.instance)
            root.onBack()
            assertIs<Child.Main>(root.childStack.value.active.instance)
            root.assertSavingTwice()
            clears.single().completeExceptionally(IllegalStateException("partial"))
        }
        runOnIdle {
            root.assertNoQueuedExit()
            assertEquals(1, clears.size)
        }
    }

    @Test
    fun firstClearAndRetryEachRequireFreshConsentWhileAccountReadIsPending() = mounted {
        open()
        prompt()
        val obsolete = control("confirm").action()
        control("cancel").performClick()
        control("clear").assertIsFocused().key(Key.Enter)
        val first = control("confirm").action()
        runOnIdle {
            obsolete()
            assertTrue(clears.isEmpty())
            first()
            first()
            assertEquals(1, clears.size)
        }
        control("clearing").assertIsNotEnabled()
        assertTrue(reads.single().isActive)
        runOnIdle { clears.single().completeExceptionally(IllegalStateException("partial eviction")) }
        control("failed").assertExists()
        control("clear").assertIsFocused().performClick()
        val cancelledRetry = control("confirm").action()
        assertEquals(1, clears.size)
        control("cancel").performClick()
        control("failed").assertExists()
        assertEquals(1, clears.size)
        control("clear").assertIsFocused().key(Key.Enter)
        runOnIdle {
            cancelledRetry()
            first()
            assertEquals(1, clears.size)
        }
        control("confirm").requestFocus().key(Key.Enter)
        control("clearing").assertIsNotEnabled()
        control("failed").assertDoesNotExist()
        runOnIdle {
            assertEquals(2, clears.size)
            clears.last().complete(Unit)
        }
        control("cleared").assertExists()
        control("clear").assertIsFocused()
        assertTrue(reads.single().isActive)
        runOnIdle {
            assertEquals(savedPreferences, account.preferences)
            assertEquals(credentials.token, account.token)
            assertEquals(credentials.id, account.ownId)
            reads.single().complete(remote)
        }
        control("cleared").assertExists()
        control("back").performClick()
        control("ready").assertExists()
        assertEquals(remote, account.preferences)
        assertEquals(2, clears.size)
    }

    @Test
    fun accountRetryExecutesImmediatelyAndCompletesBeforePendingEviction() = mounted(dark = true) {
        open()
        control("toggle").assertIsOn().performClick().assertIsOff()
        assertTrue(clears.isEmpty())
        prompt()
        control("confirm").performClick()
        runOnIdle { reads.single().completeExceptionally(IllegalStateException("offline")) }
        control("clearing").assertIsNotEnabled()
        control("back").performClick()
        control("error").assertExists()
        val retry = control("loadRetry").performScrollTo().action()
        runOnIdle {
            retry()
            retry()
            assertEquals(2, reads.size)
            assertEquals(1, clears.size)
        }
        control("confirm").assertDoesNotExist()
        control("loading").assertExists()
        control("error").assertDoesNotExist()
        runOnIdle { reads.last().complete(remote) }
        control("ready").assertExists()
        privacy()
        control("clearing").assertIsNotEnabled()
        runOnIdle { clears.single().completeExceptionally(IllegalStateException("incomplete")) }
        control("failed").assertExists()
        control("back").performClick()
        control("ready").assertExists()
        control("toggle").assertIsOff()
        assertEquals(remote, account.preferences)
        assertEquals(false, account.useServerPreferences)
        assertEquals(credentials.token, account.token)
        assertEquals(credentials.id, account.ownId)
        assertEquals(1, clears.size)
    }

    @Test
    fun accountCompletionKeepsConsentAndLocalFailureCannotSignOut() = mounted { root ->
        open()
        prompt()
        runOnIdle { reads.single().complete(remote) }
        control("cancel").assertIsFocused()
        assertTrue(clears.isEmpty())
        control("confirm").performClick()
        runOnIdle { clears.single().completeExceptionally(TackleException.RemoteServerException(null, 401, null)) }
        control("failed").assertExists()
        control("back").performClick()
        control("ready").assertExists()
        assertIs<Child.Preferences>(root.childStack.value.active.instance)
        assertEquals(credentials.token, account.token)
        assertEquals(remote, account.preferences)
        assertTrue(account.useServerPreferences)
    }

    @Test
    fun delayedClearDoesNotTakeFocusBackFromTheAccountSwitch() = mounted {
        open()
        for (success in listOf(false, true)) {
            prompt()
            control("confirm").performClick()
            control("back").performClick()
            control("toggle").requestFocus().assertIsFocused()
            runOnIdle {
                if (success) clears.last().complete(Unit)
                else clears.last().completeExceptionally(IllegalStateException("partial"))
            }
            control("toggle").assertIsFocused()
            privacy()
            control(if (success) "cleared" else "failed").assertExists()
            control("back").performClick()
        }
    }

    @Test
    fun discardedVisitCannotChangeTheRetainedAccountOrOpenASecondPrompt() = mounted { root ->
        open()
        val toggle = control("toggle").action()
        privacy()
        val clear = control("clear").action()
        control("clear").performScrollTo().performClick()
        val confirm = control("confirm").action()
        fun stale() {
            toggle()
            clear()
            confirm()
            assertTrue(account.useServerPreferences)
            assertTrue(clears.isEmpty())
        }
        runOnIdle {
            root.onBack()
            root.onBack()
            root.onBack()
            stale()
        }
        onNodeWithTag("profile.settings").performScrollTo().performClick()
        control("confirm").assertDoesNotExist()
        runOnIdle { stale() }
        control("confirm").assertDoesNotExist()
        control("toggle").assertIsOn()
    }

    @Test
    fun restoredTokenCannotReviveOldConfirmationSwitchOrRead() = mounted { root ->
        onNodeWithContentDescription("Profile").performClick()
        val settings = onNodeWithTag("profile.settings").performScrollTo()
        val reopen = settings.action()
        settings.performClick()
        val toggle = control("toggle").action()
        prompt()
        val confirm = control("confirm").action()
        runOnIdle {
            account.token = "another-session"
            account.token = credentials.token
            confirm()
            toggle()
            reads.single().complete(remote)
        }
        repeat(2) {
            control("expired").assertExists()
            control("back").performClick()
        }
        // The old Profile tab itself expires, so even a retained Settings action cannot reopen it.
        onNodeWithTag("profile.settings").assertDoesNotExist()
        runOnIdle {
            reopen()
            assertTrue(assertIs<Child.Main>(root.childStack.value.active.instance).preferences.model.value.expiredSession)
            assertEquals(1, reads.size)
        }
        control("expired").assertDoesNotExist()
        control("toggle").assertDoesNotExist()
        control("confirm").assertDoesNotExist()
        assertTrue(clears.isEmpty())
        assertTrue(account.useServerPreferences)
        assertEquals(savedPreferences, account.preferences)
        assertEquals(credentials.token, account.token)
    }

    @Test
    fun replacedAccountCannotReceivePendingCacheResultOrServerDefaults() = mounted { root ->
        val preferences = assertIs<Child.Main>(root.childStack.value.active.instance).preferences
        open()
        prompt()
        control("confirm").performClick()
        control("clearing").assertExists()
        runOnIdle {
            account.ownId = "other"
            clears.single().complete(Unit)
            reads.single().complete(remote)
        }
        waitForIdle()
        assertEquals(false, preferences.model.value.cleared)
        assertEquals(savedPreferences, account.preferences)
        assertEquals("other", account.ownId)
        assertEquals(credentials.token, account.token)
    }

    @Test
    fun narrowKeyboardAndSystemBackRestoreExactActionAcrossResize() {
        for (ru in listOf(false, true)) for (dark in listOf(false, true)) {
            val width = mutableStateOf(320.dp)
            mounted(
                sheet = true, dark = dark, locale = if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH,
                wrap = { content -> Box(Modifier.width(width.value)) { content() } },
            ) { root ->
                open(ru)
                for (id in listOf("toggle", "clear")) {
                    if (id == "clear") privacy()
                    val node = control(id).performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp)
                    val bounds = node.getUnclippedBoundsInRoot()
                    assertTrue(bounds.left >= 0.dp && bounds.right <= 320.dp)
                }
                control("clear").requestFocus().key(Key.Enter)
                control("cancel").assertIsFocused().assertHeightIsAtLeast(48.dp)
                runOnIdle { width.value = 280.dp }
                control("confirm").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
                runOnIdle { width.value = 320.dp }
                control("cancel").assertIsDisplayed()
                runOnIdle { assertTrue(systemBack.back()) }
                control("confirm").assertDoesNotExist()
                control("clear").assertIsFocused()
                assertTrue(clears.isEmpty())
                runOnIdle {
                    assertIs<Child.Privacy>(root.childStack.value.active.instance)
                    root.onBack()
                    assertIs<Child.Preferences>(root.childStack.value.active.instance)
                    root.onBack()
                }
                onNodeWithTag("profile.settings").assertIsFocused()
            }
        }
    }
}
