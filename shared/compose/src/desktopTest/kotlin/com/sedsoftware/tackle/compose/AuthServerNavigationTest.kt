@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.foundation.layout.height
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.backhandler.BackDispatcher
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.resume
import com.arkivanov.essenty.lifecycle.pause
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.compose.ui.RootContent
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.root.RootComponent
import com.sedsoftware.tackle.root.integration.RootComponentDefault
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import java.lang.reflect.Proxy
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AuthServerNavigationTest {
    private lateinit var lifecycle: LifecycleRegistry
    private val back = BackDispatcher()
    private val dispatcher = UnconfinedTestDispatcher()
    private val origins = mutableListOf<String>()
    private val browser = mutableListOf<String>()
    private val authCalls = mutableListOf<String>()
    private val height = mutableStateOf(760.dp)
    private val description = "A longer description of this local community. ".repeat(5)
    private val invite = "https://closed.example:8443/invite/Private_87-x"

    @Test
    fun backPreservesTheInvitationButOnlyTheOriginIsQueriedAndOnlyTheDomainIsShown() = mount {
        address().performTextReplacement("$invite?ref=HiddenSource#tracking")
        checkPrivacy()
        settle()
        address("closed.example:8443")
        checkPrivacy()
        action("help").performClick()
        onNodeWithTag("auth-close-help").assertIsDisplayed().assertIsFocused()
        val join = checkNotNull(action("join").fetchSemanticsNode().config[SemanticsActions.OnClick].action)
        checkPrivacy()
        runOnIdle { assertTrue(back.back()) }
        onNodeWithTag("auth-close-help").assertDoesNotExist()
        onNodeWithTag("auth-help").assertIsFocused()
        runOnIdle { join() }
        address("closed.example:8443")
        assertTrue(browser.isEmpty())
        action("register").performClick()
        settle()
        assertEquals(listOf("https://closed.example:8443"), origins)
        assertEquals(listOf(invite), browser)
        checkPrivacy()
    }

    @Test
    fun staleRegistrationCannotRunDuringPauseOrAfterResume() = mount {
        address().performTextReplacement(invite)
        settle()
        val old = checkNotNull(action("register").fetchSemanticsNode().config[SemanticsActions.OnClick].action)
        runOnIdle {
            lifecycle.pause()
            old()
            lifecycle.resume()
            old()
        }
        settle()
        runOnIdle { old() }
        settle()
        assertTrue(browser.isEmpty())
        assertTrue(authCalls.isEmpty())
        action("register").performClick()
        settle()
        assertEquals(listOf(invite), browser)
    }

    @Test
    fun recommendationReplacesAnInvitationAndDoneDoesNotAuthenticate() = mount {
        address().performTextReplacement(invite)
        settle()
        action("register").assertIsEnabled()
        action("recommend").performClick()
        address("mastodon.social").assertIsFocused()
        onNodeWithTag("auth-recommend").assertDoesNotExist()
        onNodeWithTag("auth-login").assertIsNotEnabled()
        onNodeWithTag("auth-register").assertDoesNotExist()
        address().performImeAction()
        settle()
        action("login").assertIsEnabled()
        assertEquals(listOf("https://closed.example:8443", "https://mastodon.social"), origins)
        assertTrue(browser.isEmpty())
        action("register").performClick()
        settle()
        assertEquals(listOf("https://mastodon.social/auth/sign_up"), browser)
    }

    @Test
    fun clearingInvalidatesPreviousActionsAndClosedDomainAloneDoesNotRestoreAnInvitation() = mount {
        address().performTextReplacement(invite)
        settle()
        val register = checkNotNull(action("register").fetchSemanticsNode().config[SemanticsActions.OnClick].action)
        val login = checkNotNull(action("login").fetchSemanticsNode().config[SemanticsActions.OnClick].action)
        action("clear").performClick()
        address("")
        onNodeWithTag("auth-register").assertDoesNotExist()
        onNodeWithTag("auth-login").assertIsNotEnabled()
        runOnIdle {
            register()
            login()
        }
        address().performTextReplacement("closed.example:8443")
        settle()
        action("login").assertIsEnabled()
        onNodeWithTag("auth-register").assertDoesNotExist()
        assertEquals(List(2) { "https://closed.example:8443" }, origins)
        assertTrue(browser.isEmpty())
        checkPrivacy()
    }

    @Test
    fun recommendationMatchesTheWholeHostAndUnsafePastesNeverStartLookup() = mount {
        for (value in listOf("MASTODON.social", "https://mastodon.social/", "https://mastodon.social/invite/Private_87-x")) {
            address().performTextReplacement(value)
            onNodeWithTag("auth-recommend").assertDoesNotExist()
            checkPrivacy()
        }
        address().performTextReplacement("https://mastodon.social.other.example/")
        action("recommend").assertIsDisplayed()
        settle()
        address("mastodon.social.other.example")
        val invalid = listOf(
            "https://user:FakePassword@closed.example", "https://closed.example/invite/Private_87-x/more",
            "https://http://mastodon.social/", "HTTP://HTTPS://mastodon.social", "https://@mastodon.social",
            "http://http://closed.example", "https://mastodon.social:99999",
        )
        for (unsafe in invalid) {
            address().performTextReplacement(unsafe)
            checkPrivacy()
            settle()
            address("").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Error))
            onNodeWithTag("auth-login").assertIsNotEnabled()
            onNodeWithTag("auth-register").assertDoesNotExist()
            checkPrivacy()
        }
        assertEquals(listOf("https://mastodon.social.other.example"), origins)
        assertTrue(browser.isEmpty())
    }

    @Test
    fun changingTheServerClearsDetailsAndInvalidatesOldActionsAfterAnotherSuccess() = mount {
        address().performTextReplacement("HTTPS://first.example/")
        settle()
        address("first.example")
        onNodeWithText(description).assertDoesNotExist()
        onNodeWithText("Server description").performScrollTo().performClick()
        onNodeWithText(description).performScrollTo().assertIsDisplayed()
        val register = checkNotNull(action("register").fetchSemanticsNode().config[SemanticsActions.OnClick].action)
        val login = checkNotNull(action("login").fetchSemanticsNode().config[SemanticsActions.OnClick].action)
        address().performScrollTo().performTextReplacement("second.example")
        onNodeWithText(description).assertDoesNotExist()
        onNodeWithTag("auth-login").assertIsNotEnabled()
        settle()
        action("login").assertIsEnabled()
        action("register").assertIsEnabled()
        onNodeWithText(description).assertDoesNotExist()
        runOnIdle {
            register()
            login()
        }
        assertTrue(browser.isEmpty())
        assertEquals(listOf("https://first.example", "https://second.example"), origins)
    }

    @Test
    fun resizingForKeyboardKeepsFocusAndDraftWhileHeaderShrinksAndExpands() = mount {
        spark(96)
        address().requestFocus().performTextReplacement("new.example")
        runOnIdle { height.value = 416.dp }
        spark(48)
        address("new.example").assertIsFocused().assertIsDisplayed()
        settle()
        action("login").assertIsEnabled()
        runOnIdle { height.value = 760.dp }
        spark(96)
        address("new.example")
        assertEquals(listOf("https://new.example"), origins)
        assertTrue(browser.isEmpty())
    }

    @Test
    fun narrowLargeTextKeepsFormAndHelpReachableInEachLanguageAndTheme() {
        for ((ru, dark) in listOf(false to false, false to true, true to false, true to true)) {
            mount(ru, dark, narrow = true) {
                spark(48)
                address().performScrollTo().performTextReplacement(invite)
                settle()
                action("clear")
                action("recommend")
                action("login").assertIsEnabled()
                action("register").assertIsEnabled()
                val label = if (ru) "Что такое сервер?" else "What is a server?"
                action("help").assert(hasText(label)).performClick()
                action("join")
                onNodeWithTag("auth-close-help").performScrollTo().assertIsDisplayed().performClick()
                onNodeWithTag("auth-help").assertIsFocused()
                action("help").performClick()
                action("join").performClick()
                settle()
                onNodeWithTag("auth-close-help").assertDoesNotExist()
                address("closed.example:8443")
                checkPrivacy()
                assertEquals(listOf("https://joinmastodon.org/"), browser)
            }
        }
    }

    private fun ComposeUiTest.spark(side: Int) {
        val bounds = onNodeWithTag("auth-spark").getUnclippedBoundsInRoot()
        assertEquals(side.dp, bounds.right - bounds.left)
        assertEquals(side.dp, bounds.bottom - bounds.top)
    }

    private fun ComposeUiTest.address() = onNodeWithTag("auth-address")

    private fun ComposeUiTest.address(expected: String) =
        address().assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString(expected)))

    private fun ComposeUiTest.action(name: String) = onNodeWithTag("auth-$name").performScrollTo().assertIsDisplayed()
        .assert(hasClickAction()).assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
        .also {
            val bounds = it.getUnclippedBoundsInRoot()
            assertTrue(bounds.left >= 0.dp && bounds.right <= 320.dp, name)
        }

    private fun ComposeUiTest.checkPrivacy() {
        val secrets = listOf("Private_87-x", "HiddenSource", "FakePassword", "FakeClientSecret", "FakeAccessToken")
        val leak = SemanticsMatcher("protected text in server form or help") { node ->
            node.config.any { entry -> secrets.any { it in entry.value.toString() } }
        }
        for (unmerged in listOf(false, true)) {
            assertTrue(onAllNodes(leak, useUnmergedTree = unmerged).fetchSemanticsNodes().isEmpty())
        }
    }

    private fun ComposeUiTest.settle() {
        // Drive the real AuthStore debounce on the UI thread, independently of Compose animations.
        runOnIdle { dispatcher.scheduler.advanceUntilIdle() }
        waitForIdle()
    }

    private fun mount(
        ru: Boolean = false,
        dark: Boolean = false,
        narrow: Boolean = false,
        block: ComposeUiTest.() -> Unit,
    ) {
        val previous = Locale.getDefault()
        browser.clear()
        origins.clear()
        try {
            Locale.setDefault(if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH)
            runSkikoComposeUiTest(size = Size(320f, if (narrow) 416f else 760f), density = Density(1f, if (narrow) 1.6f else 1f)) {
                lifecycle = LifecycleRegistry()
                val root = runOnUiThread { root(lifecycle).also { lifecycle.resume() } }
                try {
                    setContent { TackleTheme(systemIsDark = dark) { RootContent(root, Modifier.height(height.value)) } }
                    block()
                    settle()
                    assertTrue(authCalls.isEmpty())
                    assertTrue(root.childStack.value.active.instance is RootComponent.Child.Auth)
                } finally {
                    runOnUiThread { lifecycle.destroy() }
                }
            }
        } finally {
            Locale.setDefault(previous)
        }
    }

    private fun root(lifecycle: LifecycleRegistry) = RootComponentDefault(
        componentContext = DefaultComponentContext(lifecycle, backHandler = back),
        storeFactory = DefaultStoreFactory(),
        unauthorizedApi = fake { name, url ->
            if (name != "getServerInfo") unexpectedAuth(name)
            origins += url
            val domain = url.removePrefix("https://")
            Instance(
                domain, title = "Test community", registrationsOpen = domain != "closed.example:8443",
                description = if (domain == "first.example" || domain == "second.example") description else "",
            )
        },
        authorizedApi = fake { name, _ -> unexpectedAuth(name) },
        discoveryApi = fake(),
        collectionsApi = fake(),
        oauthApi = fake { name, _ -> unexpectedAuth(name) },
        database = fake(),
        settings = fake { name, _ ->
            when (name) {
                "getDeletionStep" -> 0
                "getDomainNormalized", "getDomainShort", "getOwnId" -> ""
                "getToken" -> "FakeAccessToken"
                "getClientSecret" -> "FakeClientSecret"
                else -> unexpectedAuth(name)
            }
        },
        platformTools = fake { name, url ->
            when (name) {
                "getSupportsFirebaseDeletion" -> false
                "imageCacheBytes" -> 0L
                "openUrlAndAwaitResult" -> Unit.also { browser.add(url) }
                "getAvailableLocales" -> emptyList<String>()
                else -> unexpectedAuth(name)
            }
        },
        dispatchers = object : TackleDispatchers {
            override val main = dispatcher
            override val io = dispatcher
            override val unconfined = dispatcher
        },
    )

    private fun unexpectedAuth(name: String): Nothing {
        authCalls += name
        error("Unexpected authentication call $name")
    }

    // The signed-in NavigationTestSession fixes the public API response and cannot observe lookup origins.
    private inline fun <reified T> fake(noinline reply: (String, String) -> Any = { name, _ -> error(name) }): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args ->
            reply(method.name, (args?.firstOrNull() as? String).orEmpty())
        } as T
}
