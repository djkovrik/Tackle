@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class, com.arkivanov.decompose.ExperimentalDecomposeApi::class)
@file:Suppress("MagicNumber")

package com.sedsoftware.tackle.compose

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.requestFocus
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.PostRequest
import com.sedsoftware.tackle.domain.api.SessionRevisionSource
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.Announcement
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.InstanceDocument
import com.sedsoftware.tackle.domain.model.InstanceDocument.EXTENDED_DESCRIPTION
import com.sedsoftware.tackle.domain.model.InstanceDocument.PRIVACY_POLICY
import com.sedsoftware.tackle.domain.model.InstanceDocument.TERMS_OF_SERVICE
import com.sedsoftware.tackle.domain.model.Rule
import com.sedsoftware.tackle.instance.InstanceComponent
import com.sedsoftware.tackle.root.RootComponent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.Locale
import kotlin.coroutines.coroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ServerOverviewTest : PostCommandsFixture() {
    private val target = "http://Docs.example:8080/Terms%20of%20Use?lang=en&part=1#Top"
    private val reads = mutableListOf<String>()
    private val opened = mutableListOf<String>()
    private val revisions = MutableStateFlow(0L)
    private var rules = 4
    private var policy: CompletableDeferred<String?>? = null
    private var browserFails = false
    private val documents = mutableMapOf(EXTENDED_DESCRIPTION to "<p>Welcome</p>", PRIVACY_POLICY to "Privacy text")
    private val browser = object : UriHandler {
        override fun openUri(uri: String) {
            opened.add(uri)
            check(!browserFails)
        }
    }

    override fun testSettings(instance: Instance, own: Account): TackleSettings {
        val base = super.testSettings(instance, own)
        account = object : TackleSettings by base, SessionRevisionSource {
            override val sessionRevision = revisions
            override var token = base.token
                set(value) {
                    field = value
                    revisions.value++
                }
        }
        return account
    }

    override fun authorizedApi(default: AuthorizedApi): AuthorizedApi = object : AuthorizedApi by super.authorizedApi(default) {
        override suspend fun getServerInfo(): Instance {
            record("info")
            return Instance(
                domain = "example.org",
                title = "Reading room",
                rules = (1..rules).map { Rule("$it", "Rule $it", if (it == 3) "Third hint" else "") },
                config = Instance.Config(
                    aboutUrl = "https://about.example/a",
                    privacyPolicyUrl = "https://trusted.example@evil.example",
                    termsOfServiceUrl = target,
                ),
            )
        }

        override suspend fun getInstanceDocument(document: InstanceDocument): String? {
            record(document.name)
            if (document == PRIVACY_POLICY) policy?.let { return it.await() }
            return documents[document]
        }

        override suspend fun getAnnouncements(): List<Announcement> {
            reads.add("announcements")
            return emptyList()
        }

        private suspend fun record(section: String) {
            val session = requireNotNull(coroutineContext[PostRequest])
            check(session.current() && session.host == "https://example.org" && session.token == credentials.token)
            reads.add(section)
        }
    }

    private fun assertExpired(model: InstanceComponent.Model) {
        // Instance.Config.Statuses uses identity equality. Check the observable contents.
        assertTrue(model.info.title.isEmpty() && model.info.domain.isEmpty())
        assertTrue(model.info.description.isEmpty() && model.info.rules.isEmpty())
        assertTrue(model.documents.isEmpty() && model.announcements.isEmpty())
        assertTrue(model.loading.isEmpty() && model.errors.isEmpty())
        assertEquals(null, model.busyId)
        assertEquals(null, model.failedId)
    }

    private fun visit(
        narrow: Boolean = false,
        russian: Boolean = false,
        dark: Boolean = false,
        block: ComposeUiTest.(InstanceComponent) -> Unit,
    ) = mounted(
        sheet = narrow,
        locale = if (russian) Locale.forLanguageTag("ru") else Locale.ENGLISH,
        dark = dark,
        wrap = { content -> CompositionLocalProvider(LocalUriHandler provides browser, content = content) },
    ) { root ->
        onNodeWithContentDescription(if (russian) "Меню главной ленты" else "Home menu").performClick()
        onNodeWithText(if (russian) "О сервере" else "About this server").performScrollTo().performClick()
        val screen = runOnIdle { assertIs<RootComponent.Child.Instance>(root.childStack.value.active.instance).component }
        onNodeWithTag("instance-about").assertIsSelected()
        block(screen)
    }

    @Test
    fun hiddenRetryExpiresAndRecoveryDoesNotStealFocus() {
        policy = CompletableDeferred<String?>().apply { completeExceptionally(IllegalStateException("offline")) }
        visit {
            val before = reads.toList()
            val retry = onNodeWithTag("instance-retry-PRIVACY_POLICY")
            val stale = retry.action()
            val response = CompletableDeferred<String?>()
            policy = response
            val next = onNodeWithTag("instance-announcements").action()
            runOnIdle {
                next()
                stale()
            }
            onNodeWithTag("instance-announcements").assertIsSelected()
            runOnIdle { stale() }
            onNodeWithTag("instance-about").performClick()
            runOnIdle { stale() }
            assertEquals(before, reads)
            retry.requestFocus().key(Key.Enter)
            val other = onNodeWithTag("instance-document-EXTENDED_DESCRIPTION")
            other.requestFocus().assertIsFocused()
            runOnIdle { response.complete("Recovered") }
            other.assertIsFocused()
            assertEquals(before + PRIVACY_POLICY.name, reads)
        }
    }

    @Test
    fun zeroRulesAndBlankDocumentsHaveNoFalseActions() {
        rules = 0
        documents[PRIVACY_POLICY] = "<p> <br></p>"
        visit {
            onNodeWithText("Server rules").assertDoesNotExist()
            onNodeWithTag("instance-rules-toggle").assertDoesNotExist()
            onNodeWithText("Not published or not supported by this server.").assertIsDisplayed()
            onNodeWithTag("instance-browser-PRIVACY_POLICY").assertDoesNotExist()
            for (section in listOf(PRIVACY_POLICY, TERMS_OF_SERVICE)) {
                assertFalse(onNodeWithTag("instance-document-$section").fetchSemanticsNode().config.contains(SemanticsActions.OnClick))
            }
            onNodeWithTag("instance-browser-TERMS_OF_SERVICE").performClick()
            assertEquals(listOf(target), opened)
        }
    }

    @Test
    fun threeRulesAreCompleteAndEachDocumentHasItsOwnDisclosure() {
        rules = 3
        documents[TERMS_OF_SERVICE] = "Terms text"
        visit {
            onNodeWithText("Third hint").assertIsDisplayed()
            onNodeWithTag("instance-rules-toggle").assertDoesNotExist()
            onNodeWithTag("instance-browser-TERMS_OF_SERVICE").assertDoesNotExist()
            InstanceDocument.entries.forEach { onNodeWithTag("instance-document-$it").performClick() }
            onNodeWithTag("instance-document-PRIVACY_POLICY").performClick()
            onNodeWithText("Privacy text").assertDoesNotExist()
            onNodeWithText("Welcome").assertIsDisplayed()
            onNodeWithText("Terms text").assertIsDisplayed()
            onNodeWithTag("instance-browser-EXTENDED_DESCRIPTION").performClick()
            assertEquals(listOf("https://about.example/a"), opened)
        }
    }

    @Test
    fun keyboardExpansionAndReadRetryPreserveSiblings() {
        policy = CompletableDeferred<String?>().apply { completeExceptionally(IllegalStateException("offline")) }
        visit {
            onNodeWithText("Rule 4").assertDoesNotExist()
            onNodeWithText("Show all 4").requestFocus().key(Key.Enter)
            onNodeWithText("Rule 4").assertIsDisplayed()
            onNodeWithTag("instance-document-EXTENDED_DESCRIPTION").performClick()
            val before = reads.toList()
            val response = CompletableDeferred<String?>()
            policy = response
            onNodeWithTag("instance-retry-PRIVACY_POLICY").requestFocus().key(Key.Enter)
            onNodeWithContentDescription("Refresh").assertIsNotEnabled()
            onNodeWithText("Welcome").assertIsDisplayed()
            runOnIdle { response.complete("Recovered") }
            onNodeWithTag("instance-document-PRIVACY_POLICY").assertIsFocused().key(Key.Enter)
            onNodeWithText("Recovered").assertIsDisplayed()
            onNodeWithText("Welcome").assertIsDisplayed()
            assertEquals(before + PRIVACY_POLICY.name, reads)
            onNodeWithTag("instance-rules-toggle").performClick()
            onNodeWithText("Rule 4").assertDoesNotExist()
        }
    }

    @Test
    fun browserFailureRequiresExplicitRetryAndPreservesExactTarget() = visit {
        browserFails = true
        val link = onNodeWithTag("instance-browser-TERMS_OF_SERVICE")
        link.requestFocus().key(Key.Enter)
        onNodeWithText("Couldn’t open the link.").assertIsDisplayed()
        onNodeWithText("Retry opening Docs.example:8080 in browser").assertIsFocused()
        browserFails = false
        onNodeWithTag("instance-announcements").performClick()
        onNodeWithTag("instance-about").performClick()
        assertEquals(listOf(target), opened)
        link.performClick()
        onNodeWithText("Couldn’t open the link.").assertDoesNotExist()
        assertEquals(listOf(target, target), opened)
    }

    @Test
    fun hostAndOwnerChangesInvalidateCapturedActionsEvenBeforeRevisionDelivery() {
        for (replaceHost in listOf(true, false)) {
            visit { screen ->
                val open = onNodeWithTag("instance-browser-TERMS_OF_SERVICE").action()
                val before = reads.toList()
                runOnIdle {
                    if (replaceHost) account.domainNormalized = "https://other.example" else account.ownId = "another"
                    open()
                    screen.refresh()
                }
                assertExpired(screen.model.value)
                assertEquals(before, reads)
                assertTrue(opened.isEmpty())
            }
        }
    }

    @Test
    fun oldScreenCannotOpenOrRetryAfterAccountRoundTrip() {
        policy = CompletableDeferred()
        visit { screen ->
            val open = onNodeWithTag("instance-browser-TERMS_OF_SERVICE").action()
            val back = onNodeWithContentDescription("Close screen").action()
            val before = reads.toList()
            runOnIdle {
                account.token = "another"
                account.token = credentials.token
                open()
                back()
                screen.refresh()
                policy?.complete("Late content")
            }
            onNodeWithText("Reading room").assertDoesNotExist()
            assertExpired(screen.model.value)
            assertEquals(before, reads)
            assertTrue(opened.isEmpty())
            runOnIdle {
                policy = null
                visitClock.scheduler.advanceUntilIdle()
            }
            openHomeSection("About this server")
            val fresh = reads.toList()
            runOnIdle {
                open()
                back()
                screen.refresh()
            }
            onNodeWithText("Reading room").assertIsDisplayed()
            onNodeWithText("Late content").assertDoesNotExist()
            onNodeWithTag("instance-document-PRIVACY_POLICY").performClick()
            onNodeWithText("Privacy text").assertIsDisplayed()
            assertEquals(fresh, reads)
            assertTrue(opened.isEmpty())
        }
    }

    @Test
    fun wideLayoutCentersTheColumnAndRejectsCallbacksAfterPopping() = mounted(
        width = 1100f,
        wrap = { content -> CompositionLocalProvider(LocalUriHandler provides browser, content = content) },
    ) {
        openHomeSection("About this server")
        val bounds = onNodeWithTag("instance-overview-list").getUnclippedBoundsInRoot()
        assertTrue(bounds.right.value - bounds.left.value <= 600f)
        assertEquals(bounds.left.value, 1100f - bounds.right.value, 1f)
        val open = onNodeWithTag("instance-browser-TERMS_OF_SERVICE").action()
        onNodeWithTag("instance-about").requestFocus().key(Key.Escape)
        onNodeWithContentDescription("Home menu").assertIsFocused()
        runOnIdle { open() }
        assertTrue(opened.isEmpty())
    }

    @Test
    fun narrowLocalizedTabsRestoreTheReadingAnchorAndReturnFocusToHome() {
        for (russian in listOf(false, true)) for (dark in listOf(false, true)) {
            visit(narrow = true, russian = russian, dark = dark) {
                val list = onNodeWithTag("instance-overview-list")
                list.performScrollToNode(hasTestTag("instance-rules-toggle"))
                onNodeWithTag("instance-rules-toggle").performClick()
                list.performScrollToNode(hasTestTag("instance-document-EXTENDED_DESCRIPTION"))
                onNodeWithTag("instance-document-EXTENDED_DESCRIPTION").performClick()
                list.performScrollToNode(hasTestTag("instance-browser-TERMS_OF_SERVICE"))
                val link = onNodeWithTag("instance-browser-TERMS_OF_SERVICE")
                val top = link.assertIsDisplayed().getUnclippedBoundsInRoot().top
                onNodeWithTag("instance-about").requestFocus().key(Key.DirectionRight)
                onNodeWithTag("instance-announcements").assertIsSelected().assertIsFocused().key(Key.DirectionLeft)
                onNodeWithTag("instance-about").assertIsSelected().assertIsFocused()
                assertEquals(top, link.getUnclippedBoundsInRoot().top)
                list.performScrollToNode(hasTestTag("instance-browser-EXTENDED_DESCRIPTION"))
                list.performScrollToNode(hasTestTag("instance-rules-toggle"))
                onNodeWithText(if (russian) "Свернуть" else "Collapse").assertIsDisplayed()
                runOnIdle { assertTrue(systemBack.back()) }
                onNodeWithContentDescription(if (russian) "Меню главной ленты" else "Home menu").assertIsFocused()
            }
        }
    }
}
