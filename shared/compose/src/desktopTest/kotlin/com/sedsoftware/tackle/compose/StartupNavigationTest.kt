@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.arkivanov.essenty.instancekeeper.InstanceKeeperDispatcher
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.pause
import com.arkivanov.essenty.lifecycle.resume
import com.arkivanov.essenty.statekeeper.StateKeeperDispatcher
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalImagePainter
import com.sedsoftware.tackle.compose.ui.RootContent
import com.sedsoftware.tackle.compose.ui.status.StatusPreviewStubs
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.OAuthApi
import com.sedsoftware.tackle.domain.api.SessionRevisionSource
import com.sedsoftware.tackle.domain.api.TacklePlatformTools
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.api.UnauthorizedApi
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.AppClientData
import com.sedsoftware.tackle.domain.model.Application
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.Marker
import com.sedsoftware.tackle.domain.model.MarkerTimeline
import com.sedsoftware.tackle.domain.model.OAuthRegistration
import com.sedsoftware.tackle.domain.model.StatusEdit
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.main.MainComponent
import com.sedsoftware.tackle.root.RootComponent
import com.sedsoftware.tackle.root.RootComponent.Child
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class StartupNavigationTest : NavigationTestSession() {
    override val mainDispatcher = UnconfinedTestDispatcher()
    private val checks = mutableListOf<CompletableDeferred<Unit>>()
    private val history = CompletableDeferred<List<StatusEdit>>()
    private var historyReads = 0
    private val revoke = CompletableDeferred<Unit>()
    private val revocations = mutableListOf<List<String>>()
    private var cancelBrowser = false
    private var failImmediately = false
    private var logins = 0
    private var transitions = 0
    private var immediate = false
    private lateinit var lifecycle: LifecycleRegistry
    private lateinit var settings: TackleSettings
    private val mountedRoot = mutableStateOf<RootComponent?>(null)
    private val root get() = checkNotNull(mountedRoot.value)
    private val active get() = root.childStack.value.active.instance

    @Test
    fun fastVerificationOpensHomeWithoutWaitingForATimer() = mount(fast = true) {
        assertIs<Child.Main>(active)
        onNodeWithTag("auth-splash").assertDoesNotExist()
        onNodeWithTag("auth-address").assertDoesNotExist()
        runOnIdle {
            lifecycle.pause()
            lifecycle.resume()
            assertEquals(1, checks.size)
            assertEquals(1, transitions)
            assertTrue(root.childStack.value.backStack.isEmpty())
        }
    }

    @Test
    fun keyboardRetryStaysBlockedUntilTheReplyAndRegainsFocusAfterFailure() {
        for (ru in listOf(false, true)) for (dark in listOf(false, true)) {
            mount(ru = ru, dark = dark, compact = true) {
                onNodeWithTag("auth-spark").getUnclippedBoundsInRoot().let { assertEquals(48.dp, it.right - it.left) }
                onNodeWithTag("auth-splash").assertTextEquals(if (ru) "Проверяем аккаунт…" else "Checking account…")
                onNodeWithTag("auth-retry").assertDoesNotExist()
                val auth = assertIs<Child.Auth>(active).component
                runOnIdle {
                    auth.onRetryButtonClick()
                    checks.single().completeExceptionally(offline())
                }
                val error = if (ru) "Не удалось подключиться" else "Could not connect"
                onNodeWithTag("auth-connection-error").assertTextEquals(error)
                val button = onNodeWithTag("auth-retry").performScrollTo().assertIsFocused().assertHeightIsAtLeast(48.dp)
                val bounds = button.getUnclippedBoundsInRoot()
                assertTrue(bounds.left >= 0.dp && bounds.right <= 320.dp)
                val click = checkNotNull(button.fetchSemanticsNode().config[SemanticsActions.OnClick].action)
                button.assertTextEquals(if (ru) "Повторить" else "Retry").performKeyInput { pressKey(Key.Enter) }
                button.assertIsNotEnabled().assertTextEquals(if (ru) "Проверяем…" else "Checking…")
                runOnIdle {
                    click()
                    auth.onRetryButtonClick()
                    lifecycle.pause()
                    lifecycle.resume()
                    assertEquals(2, checks.size)
                    assertEquals(credentials.token, settings.token)
                    assertEquals(0, transitions)
                    assertSame(auth, assertIs<Child.Auth>(active).component)
                }
                onNodeWithTag("auth-address").assertDoesNotExist()
                runOnIdle { checks.last().completeExceptionally(offline()) }
                runOnIdle {
                    click()
                    assertEquals(2, checks.size)
                }
                button.assertIsFocused().performKeyInput { pressKey(Key.Enter) }
                runOnIdle {
                    assertEquals(3, checks.size)
                    checks.last().complete(Unit)
                }
                waitForIdle()
                assertIs<Child.Main>(active)
                assertEquals(1, transitions)
            }
        }
    }

    @Test
    fun retainedRetrySurvivesOwnerReplacementAndExpiredCredentialsOpenOnlySignIn() = mount {
        onNodeWithTag("auth-spark").getUnclippedBoundsInRoot().let { assertEquals(96.dp, it.right - it.left) }
        val previous = assertIs<Child.Auth>(active).component
        runOnIdle { checks.single().completeExceptionally(offline()) }
        runOnIdle {
            lifecycle.pause()
            previous.onRetryButtonClick()
            lifecycle.resume()
            assertEquals(1, checks.size)
        }
        onNodeWithTag("auth-retry").performClick()
        runOnIdle { recreate() }
        onNodeWithTag("auth-retry").assertIsNotEnabled()
        runOnIdle {
            assertEquals(2, checks.size)
            checks.last().completeExceptionally(expired())
        }
        onNodeWithTag("auth-address").performScrollTo().assertIsDisplayed()
        onNodeWithTag("auth-title").assertIsFocused()
        runOnIdle {
            previous.onRetryButtonClick()
            assertEquals(2, checks.size)
            assertEquals("", settings.token)
            assertTrue(revocations.isEmpty())
            assertEquals(0, transitions)
            assertIs<Child.Auth>(active)
            assertTrue(root.childStack.value.backStack.isEmpty())
        }
    }

    @Test
    fun expiredStartupResponseCannotClearNewGenerationWithIdenticalCredentials() = mount {
        runOnIdle {
            replaceAndReturn()
            checks.single().completeExceptionally(expired())
        }
        onNodeWithTag("auth-address").assertDoesNotExist()
        onNodeWithTag("auth-retry").assertIsFocused()
        assertEquals(credentials.token, settings.token)
        assertEquals(credentials.id, settings.ownId)
        assertTrue(revocations.isEmpty())
        assertEquals(0, transitions)
        onNodeWithTag("auth-retry").performClick()
        runOnIdle {
            assertEquals(2, checks.size)
            checks.last().complete(Unit)
        }
        runOnIdle {
            assertIs<Child.Main>(active)
            assertEquals(1, transitions)
        }
    }

    @Test
    fun currentUnauthorizedHistoryClosesTheSheetAndPermanentlyRemovesMainWithoutRevocation() = mount(fast = true) {
        openHistory()
        runOnIdle { history.completeExceptionally(expired()) }
        onNodeWithTag("HistoryClose").assertDoesNotExist()
        signedOut()
        runOnIdle { recreate() }
        signedOut()
        assertTrue(revocations.isEmpty())
        assertEquals(1, checks.size)
        assertEquals(1, transitions)
    }

    @Test
    fun delayedUnauthorizedHistoryCannotSignOutTheSameCredentialsInAnotherGeneration() = mount(fast = true) {
        val main = assertIs<Child.Main>(active)
        openHistory()
        runOnIdle {
            replaceAndReturn()
            history.completeExceptionally(expired())
        }
        runOnIdle {
            assertSame(main, active)
            assertNull(root.historyDialog.value.child)
            assertEquals(credentials.token, settings.token)
            assertTrue(revocations.isEmpty())
            assertEquals(1, transitions)
        }
    }

    @Test
    fun profileRevokeFailureKeepsLocalLogoutAndOneFreshLoginReturnsToHome() = mount(fast = true) {
        val previous = assertIs<Child.Main>(active)
        onNodeWithContentDescription("Profile").performClick()
        onNodeWithTag("profile.logout").performScrollTo().performClick()
        val confirm = onNodeWithTag("profile.confirm").performScrollTo()
        val stale = checkNotNull(confirm.fetchSemanticsNode().config[SemanticsActions.OnClick].action)
        confirm.performClick()
        signedOut()
        assertEquals(listOf(listOf("https://example.org", "old-id", "old-secret", credentials.token)), revocations)
        runOnIdle { recreate() }
        signedOut()
        runOnIdle { revoke.completeExceptionally(offline()) }
        onNodeWithText("Logged out here. Revocation unconfirmed. Check authorized apps on your server.").assertIsDisplayed()
        runOnIdle {
            lifecycle.pause()
            lifecycle.resume()
            stale()
            mainDispatcher.scheduler.advanceUntilIdle()
            assertEquals(1, revocations.size)
            assertEquals(0, logins)
        }
        signedOut()
        onNodeWithTag("auth-address").performScrollTo().performTextReplacement("example.org")
        runOnIdle { mainDispatcher.scheduler.advanceUntilIdle() }
        onNodeWithTag("auth-login").performScrollTo().performClick()
        runOnIdle {
            lifecycle.pause()
            lifecycle.resume()
            stale()
            mainDispatcher.scheduler.runCurrent()
        }
        onNodeWithTag("profile.confirm").assertDoesNotExist()
        val current = assertIs<Child.Main>(active)
        assertNotSame(previous.component, current.component)
        assertIs<MainComponent.Child.HomeTab>(current.component.childStack.value.active.instance)
        assertTrue(root.childStack.value.backStack.isEmpty())
        assertEquals("fresh-token", settings.token)
        assertEquals(2, transitions)
        assertEquals(1, logins)
        assertEquals(2, checks.size)
        assertEquals(1, revocations.size)
    }

    @Test
    fun freshUnauthorizedAfterRotationEndsOnlyTheReplacement() = mount(fast = true) {
        val previous = active
        openHistory()
        runOnIdle {
            replaceAndReturn()
            history.completeExceptionally(expired())
            mainDispatcher.scheduler.advanceUntilIdle()
        }
        assertNotSame(previous, assertIs<Child.Main>(active))
        assertEquals(credentials.token, settings.token)
        assertEquals(2, checks.size)
        onNodeWithText("Edits").performClick()
        signedOut()
        assertEquals(2, historyReads)
        assertTrue(revocations.isEmpty())
    }

    @Test
    fun replacementCanLogOutAndCancelledBrowserDoesNotHideRevokeFailure() = mount(fast = true) {
        val first = active
        runOnIdle {
            replaceAndReturn()
            mainDispatcher.scheduler.advanceUntilIdle()
        }
        assertNotSame(first, assertIs<Child.Main>(active))
        logoutAndLogin(cancel = true)
        assertIs<Child.Auth>(active)
        assertEquals("", settings.token)
        runOnIdle { revoke.completeExceptionally(offline()) }
        onNodeWithText("Logged out here. Revocation unconfirmed. Check authorized apps on your server.").assertIsDisplayed()
        assertEquals(1, revocations.size)
    }

    @Test
    fun newLoginInvalidatesPendingRevokeWarning() = mount(fast = true) {
        logoutAndLogin(cancel = false)
        assertIs<Child.Main>(active)
        runOnIdle { revoke.completeExceptionally(offline()) }
        onNodeWithText("Logged out here. Revocation unconfirmed. Check authorized apps on your server.").assertDoesNotExist()
        assertEquals("fresh-token", settings.token)
        assertEquals(1, revocations.size)
    }

    private fun ComposeUiTest.logoutAndLogin(cancel: Boolean) {
        onNodeWithContentDescription("Profile").performClick()
        onNodeWithTag("profile.logout").performScrollTo().performClick()
        onNodeWithTag("profile.confirm").performScrollTo().performClick()
        signedOut()
        cancelBrowser = cancel
        onNodeWithTag("auth-address").performScrollTo().performTextReplacement("example.org")
        runOnIdle { mainDispatcher.scheduler.advanceTimeBy(2_001) }
        onNodeWithTag("auth-login").performScrollTo().performClick()
        runOnIdle { assertEquals(1, logins) }
    }

    @Test
    fun immediateRejectedRetryFocusesSignIn() = mount {
        runOnIdle {
            checks.single().completeExceptionally(offline())
            failImmediately = true
        }
        onNodeWithTag("auth-retry").performClick()
        onNodeWithTag("auth-title").assertIsFocused()
        assertEquals(2, checks.size)
    }

    @Test
    fun retryRejectedBetweenOwnersFocusesSignIn() = mount {
        runOnIdle { checks.single().completeExceptionally(offline()) }
        onNodeWithTag("auth-retry").performClick()
        runOnIdle {
            state = StateKeeperDispatcher(state.save())
            lifecycle.destroy()
            checks.last().completeExceptionally(expired())
            attach()
        }
        onNodeWithTag("auth-title").assertIsFocused()
        assertEquals(2, checks.size)
    }

    private fun replaceAndReturn() {
        settings.token = "other-local-session"
        settings.ownId = "2"
        settings.ownId = credentials.id
        settings.token = credentials.token
    }

    private fun ComposeUiTest.openHistory() {
        onNodeWithText("Edits").performClick()
        onNodeWithTag("HistoryClose").assertIsDisplayed()
        runOnIdle {
            assertTrue(root.historyDialog.value.child != null)
            assertEquals(1, historyReads)
        }
    }

    private fun ComposeUiTest.signedOut() {
        onNodeWithTag("auth-address").performScrollTo().assertIsDisplayed()
        runOnIdle {
            assertFalse(systemBack.back())
            root.onBack()
            assertIs<Child.Auth>(active)
            assertTrue(root.childStack.value.backStack.isEmpty())
            assertNull(root.historyDialog.value.child)
            assertNull(root.alternateTextDialog.value.child)
            with(settings) {
                val fields = listOf(token, ownId, ownUsername, ownAvatar, clientId, clientSecret, domainNormalized, domainShort)
                assertTrue(fields.all { it.isEmpty() })
                assertFalse(standardPush)
                assertEquals("", vapidPublicKey)
            }
        }
    }

    private var state = StateKeeperDispatcher()

    private fun recreate() {
        state = StateKeeperDispatcher(state.save())
        lifecycle.destroy()
        attach()
    }

    private fun attach() {
        lifecycle = LifecycleRegistry()
        mountedRoot.value = createHomeRoot(lifecycle, state, version = 7).also { next ->
            next.childStack.subscribe { if (it.active.instance is Child.Main) transitions++ }
            lifecycle.resume()
        }
    }

    private fun mount(
        ru: Boolean = false,
        dark: Boolean = false,
        compact: Boolean = false,
        fast: Boolean = false,
        block: ComposeUiTest.() -> Unit,
    ) {
        checks.clear()
        transitions = 0
        immediate = fast
        state = StateKeeperDispatcher()
        val locale = Locale.getDefault()
        try {
            Locale.setDefault(if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH)
            val size = if (compact) Size(320f, 416f) else Size(480f, 900f)
            runSkikoComposeUiTest(size = size, density = Density(1f, if (compact) 1.6f else 1f)) {
                retainedRoot = InstanceKeeperDispatcher()
                runOnUiThread { attach() }
                try {
                    setContent {
                        CompositionLocalProvider(
                            LocalInspectionMode provides true,
                            LocalImagePainter provides { ColorPainter(Color.White) },
                        ) {
                            key(root) { TackleTheme(systemIsDark = dark) { RootContent(root) } }
                        }
                    }
                    block()
                } finally {
                    runOnUiThread {
                        lifecycle.destroy()
                        retainedRoot?.destroy()
                    }
                }
            }
        } finally {
            mountedRoot.value = null
            Locale.setDefault(locale)
        }
    }

    override fun testSettings(instance: Instance, own: Account): TackleSettings {
        if (mountedRoot.value != null) return settings
        val base = super.testSettings(instance, own)
        settings = object : TackleSettings by base, SessionRevisionSource {
            override val sessionRevision = MutableStateFlow(0L)
            override var domainShort = instance.domain
            override var domainNormalized = "https://example.org"
            override var clientId = "old-id"
            override var clientSecret = "old-secret"
            override var vapidPublicKey = "old-key"
            override var standardPush = true
            override var ownAvatar = ""
            override var ownUsername = own.acct
            override var ownId = own.id
                set(value) {
                    if (field != value) {
                        field = value
                        sessionRevision.value++
                    }
                }
            override var token = credentials.token
                set(value) {
                    if (field != value) {
                        field = value
                        sessionRevision.value++
                    }
                }
        }
        return settings
    }

    override fun authorizedApi(default: AuthorizedApi) = object : AuthorizedApi by default {
        override suspend fun verifyCredentials(): Account {
            val check = CompletableDeferred<Unit>()
            checks += check
            if (failImmediately) check.completeExceptionally(expired())
            if (immediate) check.complete(Unit)
            check.await()
            return default.verifyCredentials()
        }

        override suspend fun getMarker(timeline: MarkerTimeline): Marker? = null
        override suspend fun saveMarker(timeline: MarkerTimeline, lastReadId: String) = Marker(lastReadId, 1)
        override suspend fun getHomeTimeline(maxId: String?, sinceId: String?, minId: String?, limit: Int?) =
            StatusPage(listOf(StatusPreviewStubs.status.copy(id = "42")), null)

        override suspend fun getStatusHistory(id: String): List<StatusEdit> {
            historyReads++
            return history.await()
        }
    }

    override fun testTools() = object : TacklePlatformTools by super.testTools() {
        override fun getClientData() = AppClientData("Tackle", "tackle://sedsoftware.com", "read write push", "https://example.org/")
    }

    override fun unauthorizedApi(default: UnauthorizedApi) = object : UnauthorizedApi by default {
        override suspend fun getServerInfo(url: String): Instance {
            assertEquals("https://example.org", url)
            return default.getServerInfo(url).copy(title = "Local test server")
        }

        override suspend fun createApp(client: String, uri: String, scopes: String, website: String) =
            Application(client, website, "fresh-id", "fresh-secret")
    }

    override fun oauth(api: OAuthApi) = object : OAuthApi by api {
        override suspend fun revokeToken(domain: String, id: String, secret: String, token: String) {
            revocations += listOf(domain, id, secret, token)
            assertEquals("", settings.token)
            assertEquals("", settings.clientSecret)
            revoke.await()
        }

        override suspend fun startAuthFlow(
            id: String, secret: String, uri: String, scopes: String, registration: OAuthRegistration?,
        ): String {
            assertEquals("fresh-id", id)
            assertEquals("fresh-secret", secret)
            logins++
            return if (cancelBrowser) "" else "fresh-token"
        }
    }

    private fun offline() = TackleException.RemoteServerException(null, 503, null)
    private fun expired() = TackleException.RemoteServerException(null, 401, null)
}
