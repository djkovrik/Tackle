@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.pause
import com.arkivanov.essenty.lifecycle.resume
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.compose.ui.RootContent
import com.sedsoftware.tackle.domain.api.OAuthApi
import com.sedsoftware.tackle.domain.api.TacklePlatformTools
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.api.UnauthorizedApi
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.AppClientData
import com.sedsoftware.tackle.domain.model.Application
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.OAuthRegistration
import com.sedsoftware.tackle.root.RootComponent.Child
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import java.util.Locale
import com.arkivanov.essenty.instancekeeper.InstanceKeeperDispatcher
import com.arkivanov.essenty.statekeeper.StateKeeperDispatcher
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.network.NetworkModule
import com.sedsoftware.tackle.network.NetworkModuleDependencies
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger
import org.publicvalue.multiplatform.oidc.OpenIdConnectClient
import org.publicvalue.multiplatform.oidc.appsupport.CodeAuthFlowFactory
import org.publicvalue.multiplatform.oidc.flows.AuthCodeResponse
import org.publicvalue.multiplatform.oidc.flows.AuthCodeResult
import org.publicvalue.multiplatform.oidc.flows.CodeAuthFlow
import org.publicvalue.multiplatform.oidc.types.AuthCodeRequest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BrowserAuthNavigationTest : NavigationTestSession() {
    override val mainDispatcher = UnconfinedTestDispatcher()
    private val client = AppClientData("Tackle", "tackle://sedsoftware.com", "read write push", "https://example.org/")
    private val origin = "https://example.org"
    private val invitation = "$origin/invite/Private_87-x"
    private val signup = OAuthRegistration("Private_87-x")
    private val attempts = mutableListOf<OAuthRegistration?>()
    private val callbacks = mutableListOf<CompletableDeferred<String>>()
    private val pages = mutableListOf<String>()
    private lateinit var settings: TackleSettings
    private lateinit var lifecycle: LifecycleRegistry
    private var web = false
    private var fail = false
    private var transitions = 0
    private var gateway: OAuthApi? = null
    private val checkStarted = CompletableDeferred<Unit>()
    private val release = CompletableDeferred<Unit>()
    private var checks = 0

    @Test
    fun invalidOneShotResultAfterRecreationRequiresFreshUserAction() = runSkikoComposeUiTest {
        val retained = InstanceKeeperDispatcher()
        retainedRoot = retained
        val saved = StateKeeperDispatcher()
        val old = LifecycleRegistry()
        val next = LifecycleRegistry()
        try {
            val first = runOnUiThread { createHomeRoot(old, saved).also { old.resume() } }
            val original = (first.childStack.value.active.instance as Child.Auth).component
            val second = runOnUiThread {
                original.onTextInput(origin)
                mainDispatcher.scheduler.advanceUntilIdle()
                original.onAuthenticateClick()
                val copy = StateKeeperDispatcher(saved.save())
                old.destroy()
                createHomeRoot(next, copy).also { next.resume() }
            }
            val current = (second.childStack.value.active.instance as Child.Auth).component
            runOnUiThread {
                callbacks.single().completeExceptionally(IllegalStateException("Invalid browser response"))
                mainDispatcher.scheduler.advanceUntilIdle()
                original.onAuthenticateClick()
                original.onCancelAuthClick()
            }
            assertFalse(current.model.value.isOauthFlowActive)
            assertEquals(1, attempts.size)
            assertEquals("", settings.token)
            runOnUiThread {
                current.onAuthenticateClick()
                current.onCancelAuthClick()
                mainDispatcher.scheduler.advanceUntilIdle()
                callbacks.last().complete("cancelled")
                current.onAuthenticateClick()
                callbacks.last().complete("fresh")
                mainDispatcher.scheduler.runCurrent()
            }
            assertEquals(3, attempts.size)
            assertEquals("fresh", settings.token)
            assertTrue(second.childStack.value.active.instance is Child.Main)
        } finally {
            runOnUiThread {
                next.destroy()
                retained.destroy()
            }
        }
    }

    @Test
    fun verifiedBetweenOwnersRestoresExactlyOneMainWithOneExchange() = runSkikoComposeUiTest {
        val retained = InstanceKeeperDispatcher()
        retainedRoot = retained
        val saved = StateKeeperDispatcher()
        val old = LifecycleRegistry()
        val next = LifecycleRegistry()
        val browser = LocalBrowser()
        gateway = NetworkModule(browser).oauth
        try {
            val first = runOnUiThread { createHomeRoot(old, saved).also { old.resume() } }
            val auth = (first.childStack.value.active.instance as Child.Auth).component
            runOnUiThread {
                auth.onTextInput(origin)
                mainDispatcher.scheduler.advanceUntilIdle()
                auth.onAuthenticateClick()
            }
            waitUntil(timeoutMillis = 10000) { browser.callback.isCompleted }
            val answer = browser.callback.getCompleted()
            runOnUiThread {
                answer()
                answer()
            }
            waitUntil(timeoutMillis = 10000) { checkStarted.isCompleted }
            val state = runOnUiThread {
                val copy = StateKeeperDispatcher(saved.save())
                old.destroy()
                release.complete(Unit)
                mainDispatcher.scheduler.runCurrent()
                copy
            }
            val second = runOnUiThread {
                createHomeRoot(next, state).also { root ->
                    root.childStack.subscribe { if (it.active.instance is Child.Main) transitions++ }
                    next.resume()
                    answer()
                    next.pause()
                    next.resume()
                    mainDispatcher.scheduler.runCurrent()
                }
            }
            assertTrue(second.childStack.value.active.instance is Child.Main)
            assertEquals(1, transitions)
            assertEquals(1, checks)
            assertEquals(1, browser.opens.get())
            assertEquals(1, browser.tokens.get())
        } finally {
            runOnUiThread {
                next.destroy()
                retained.destroy()
            }
            browser.server.stop(0)
        }
    }

    override fun authorizedApi(default: AuthorizedApi): AuthorizedApi = object : AuthorizedApi by default {
        override suspend fun verifyCredentials(): Account {
            if (gateway != null) {
                checks++
                checkStarted.complete(Unit)
                release.await()
            }
            return default.verifyCredentials()
        }
    }

    private class LocalBrowser : NetworkModuleDependencies, CodeAuthFlowFactory {
        val opens = AtomicInteger()
        val tokens = AtomicInteger()
        val callback = CompletableDeferred<() -> Unit>()
        val server: HttpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        override val authFlowFactory get() = this
        override val domainProvider = { "http://127.0.0.1:${server.address.port}" }
        override val tokenProvider = { "" }

        init {
            server.createContext("/") { http ->
                val json = if (http.requestURI.path == "/oauth/token") {
                    tokens.incrementAndGet()
                    val form = http.requestBody.bufferedReader().readText()
                    check("client_secret=FakeClientSecret" in form && "code=verified" in form)
                    """{"access_token":"token","token_type":"Bearer"}"""
                } else "{}"
                val data = json.encodeToByteArray()
                http.responseHeaders.set("Content-Type", "application/json")
                http.sendResponseHeaders(200, data.size.toLong())
                http.responseBody.use { it.write(data) }
            }
            server.start()
        }

        override fun createAuthFlow(client: OpenIdConnectClient): CodeAuthFlow = object : CodeAuthFlow(client) {
            override suspend fun getAuthorizationCode(request: AuthCodeRequest): AuthCodeResponse {
                opens.incrementAndGet()
                check("FakeClientSecret" !in request.url.toString())
                val result = CompletableDeferred<AuthCodeResponse>()
                callback.complete { result.complete(Result.success(AuthCodeResult("verified", request.state))) }
                return result.await()
            }
        }
    }

    @Test
    fun cancelledRegistrationCannotCompleteTheNextLoginAndOnlyOneVerifiedMainOpens() = mount {
        action("register").performClick()
        waiting(register = true)
        val stale = checkNotNull(action("cancel").fetchSemanticsNode().config[SemanticsActions.OnClick].action)
        runOnIdle {
            lifecycle.pause()
            stale()
            lifecycle.resume()
            stale()
        }
        waiting(register = true)
        assertEquals(listOf<OAuthRegistration?>(signup), attempts)
        runOnIdle { assertTrue(systemBack.back()) }
        settle()
        onNodeWithTag("auth-notice").performScrollTo().assertIsDisplayed()
        assertEquals("", settings.clientSecret)
        assertEquals("", settings.token)
        action("login").performClick()
        runOnIdle {
            stale()
            callbacks.first().complete("obsolete")
            lifecycle.pause()
            lifecycle.resume()
        }
        waiting(register = false)
        assertEquals(listOf(signup, null), attempts)
        assertEquals("", settings.token)
        assertEquals(0, transitions)
        runOnIdle {
            assertTrue(callbacks.last().complete("FakeAccessToken"))
            assertFalse(callbacks.last().complete("duplicate"))
        }
        settle()
        assertEquals("FakeAccessToken", settings.token)
        assertEquals("1", settings.ownId)
        assertEquals(1, transitions)
    }

    @Test
    fun deniedInvitationCanBeRetriedOnlyByAnExplicitRegistrationAction() = mount {
        action("register").performClick()
        waiting(register = true)
        runOnIdle { callbacks.single().complete("") }
        onNodeWithTag("auth-notice").performScrollTo().assertIsDisplayed()
        runOnIdle {
            lifecycle.pause()
            lifecycle.resume()
        }
        assertEquals(1, attempts.size)
        assertEquals(0, transitions)
        assertEquals("", settings.token)
        action("register").performClick()
        waiting(register = true)
        assertEquals(listOf<OAuthRegistration?>(signup, signup), attempts)
        runOnIdle { callbacks.last().complete("FakeAccessToken") }
        settle()
        assertEquals(1, transitions)
        assertEquals("FakeAccessToken", settings.token)
    }

    @Test
    fun failureAndDenialWaitForExplicitFreshLogin() = mount {
        fail = true
        action("login").performClick()
        onNodeWithTag("auth-browser-status").performScrollTo().assertTextEquals("Could not sign in. Try again.")
        privacy()
        fail = false
        action("login").performClick()
        waiting(register = false)
        runOnIdle { callbacks.single().complete("") }
        onNodeWithTag("auth-waiting").assertDoesNotExist()
        onNodeWithTag("auth-browser-status").assertDoesNotExist()
        assertEquals("", settings.token)
        assertEquals(2, attempts.size)
        action("login").performClick()
        waiting(register = false)
        assertEquals(3, attempts.size)
        action("cancel").performClick()
        assertEquals(0, transitions)
    }

    @Test
    fun browserOnlyRetryKeepsInvitationAndNeverStartsOAuth() = mount(browserOnly = true) {
        fail = true
        action("register").performClick()
        onNodeWithTag("auth-browser-status").performScrollTo().assertIsDisplayed()
        privacy()
        fail = false
        action("register").performClick()
        onNodeWithTag("auth-notice").performScrollTo().assertIsDisplayed()
        action("register").performClick()
        onNodeWithTag("auth-browser-status").performScrollTo().assertTextEquals("Registration reopened in the browser.")
        onNodeWithTag("auth-waiting").assertDoesNotExist()
        assertEquals(List(3) { invitation }, pages)
        assertTrue(attempts.isEmpty())
        privacy()
    }

    @Test
    fun bothModesKeepKeyboardAndReturnReachableAtLargeScale() {
        for (ru in listOf(false, true)) for (dark in listOf(false, true)) {
            mount(ru, dark) {
                action("login").performClick()
                waiting(register = false, ru = ru)
                onNodeWithTag("auth-waiting").performKeyInput { pressKey(Key.Tab) }
                action("cancel").assertIsFocused().performKeyInput { pressKey(Key.Enter) }
                onNodeWithTag("auth-title").assertIsFocused()
                action("register").performClick()
                waiting(register = true, ru = ru)
                onNodeWithTag("auth-waiting").performKeyInput { pressKey(Key.Escape) }
                onNodeWithTag("auth-title").assertIsFocused()
                onNodeWithTag("auth-notice").performScrollTo().assertIsDisplayed()
                assertEquals(listOf(null, signup), attempts)
                privacy()
            }
        }
    }

    private fun ComposeUiTest.waiting(register: Boolean, ru: Boolean = false) {
        val title = when {
            register && ru -> "Завершите регистрацию в браузере"
            register -> "Finish creating your account in your browser"
            ru -> "Завершите вход в браузере"
            else -> "Complete sign-in in your browser"
        }
        onNodeWithTag("auth-address").assertDoesNotExist()
        onNodeWithTag("auth-waiting").assertTextEquals(title).assertIsFocused()
        onNodeWithTag("auth-domain").assertTextEquals("example.org")
        val bounds = action("cancel").assertHeightIsAtLeast(48.dp).getUnclippedBoundsInRoot()
        assertTrue(bounds.left >= 0.dp && bounds.right <= 320.dp)
        privacy()
    }

    private fun ComposeUiTest.privacy() {
        val privateText = listOf("Private_87-x", "HiddenSource", "FakeClientSecret", "FakeAccessToken", "/invite/", "?ref=")
        val leak = SemanticsMatcher("private browser data") { node ->
            node.config.any { entry -> privateText.any { it in entry.value.toString() } }
        }
        for (unmerged in listOf(true, false)) {
            assertTrue(onAllNodes(leak, useUnmergedTree = unmerged).fetchSemanticsNodes().isEmpty())
        }
    }

    private fun ComposeUiTest.action(name: String) = onNodeWithTag("auth-$name").performScrollTo().assertIsDisplayed()

    private fun ComposeUiTest.enterInvitation() {
        action("address").performTextReplacement("$invitation?ref=HiddenSource")
        settle()
    }

    private fun ComposeUiTest.settle() {
        runOnIdle {
            if (transitions == 0) mainDispatcher.scheduler.advanceUntilIdle() else mainDispatcher.scheduler.runCurrent()
        }
        waitForIdle()
    }

    private fun mount(
        ru: Boolean = false,
        dark: Boolean = false,
        browserOnly: Boolean = false,
        block: ComposeUiTest.() -> Unit,
    ) {
        web = browserOnly
        attempts.clear()
        callbacks.clear()
        val locale = Locale.getDefault()
        try {
            Locale.setDefault(if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH)
            runSkikoComposeUiTest(size = Size(320f, 416f), density = Density(1f, 1.6f)) {
                lifecycle = LifecycleRegistry()
                val root = runOnUiThread { createHomeRoot(lifecycle).also { lifecycle.resume() } }
                val observer = runOnUiThread {
                    root.childStack.subscribe { if (it.active.instance is Child.Main) transitions++ }
                }
                try {
                    setContent {
                        CompositionLocalProvider(LocalInspectionMode provides true) {
                            TackleTheme(systemIsDark = dark) { RootContent(root) }
                        }
                    }
                    enterInvitation()
                    block()
                    settle()
                    assertTrue(root.childStack.value.backStack.isEmpty())
                    assertEquals(transitions == 1, root.childStack.value.active.instance is Child.Main)
                } finally {
                    runOnUiThread {
                        observer.cancel()
                        lifecycle.destroy()
                    }
                }
            }
        } finally {
            Locale.setDefault(locale)
        }
    }

    override fun testSettings(instance: Instance, own: Account): TackleSettings {
        if (retainedRoot != null && ::settings.isInitialized) return settings
        val defaults = super.testSettings(instance, own)
        settings = object : TackleSettings by defaults {
            override var domainNormalized = ""
            override var domainShort = ""
            override var clientId = ""
            override var clientSecret = ""
            override var vapidPublicKey = ""
            override var standardPush = false
            override var token = ""
            override var ownId = ""
            override var ownUsername = ""
            override var ownAvatar = ""
        }
        return settings
    }

    override fun unauthorizedApi(default: UnauthorizedApi): UnauthorizedApi = object : UnauthorizedApi by default {
        override suspend fun getServerInfo(url: String): Instance {
            assertEquals(origin, url)
            return default.getServerInfo(url).copy(title = "Local", registrationsOpen = false, registrationOAuth = !web)
        }

        override suspend fun createApp(client: String, uri: String, scopes: String, website: String): Application {
            assertEquals(this@BrowserAuthNavigationTest.client, AppClientData(client, uri, scopes, website))
            return Application(client, website, "FakeId", "FakeClientSecret")
        }
    }

    override fun testTools(): TacklePlatformTools {
        val defaults = super.testTools()
        return object : TacklePlatformTools by defaults {
            override fun getClientData() = client
            override suspend fun openUrlAndAwaitResult(url: String) {
                pages += url
                if (fail) error("$url?ref=HiddenSource")
            }
        }
    }

    override fun oauth(api: OAuthApi): OAuthApi = gateway ?: object : OAuthApi by api {
        override suspend fun startAuthFlow(
            id: String, secret: String, uri: String, scopes: String, registration: OAuthRegistration?,
        ): String {
            assertEquals(origin, settings.domainNormalized)
            assertEquals("example.org", settings.domainShort)
            assertEquals(listOf("FakeId", "FakeClientSecret", client.uri, client.scopes), listOf(id, secret, uri, scopes))
            attempts += registration
            if (fail) error("$invitation?ref=HiddenSource&secret=$secret")
            return CompletableDeferred<String>().also { callbacks += it }.await()
        }
    }
}
