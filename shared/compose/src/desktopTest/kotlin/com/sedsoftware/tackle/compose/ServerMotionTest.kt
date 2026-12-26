@file:Suppress("MagicNumber")
@file:OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)

package com.sedsoftware.tackle.compose

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import com.arkivanov.decompose.extensions.compose.subscribeAsState
import com.arkivanov.decompose.value.MutableValue
import com.sedsoftware.tackle.auth.AuthComponent
import com.sedsoftware.tackle.auth.integration.AuthComponentPreview
import com.sedsoftware.tackle.compose.designsystem.LocalReduceMotion
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.compose.ui.auth.content.ScreenAuthorize
import com.sedsoftware.tackle.compose.ui.instance.InstanceContent
import com.sedsoftware.tackle.domain.model.InstanceDocument
import com.sedsoftware.tackle.instance.InstanceComponent
import com.sedsoftware.tackle.instance.integration.InstanceComponentPreview
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ServerMotionTest {
    private var logins = 0
    private var helpRequests = 0
    private val server = object : AuthComponent by AuthComponentPreview(textInput = "club.example", isLoadingServerInfo = true) {
        override fun onShowLearnMore() { helpRequests++ }
        override fun onAuthenticateClick() {
            logins++
        }
    }
    private val loaded = server.model.value.copy(
        isLoadingServerInfo = false,
        isServerInfoLoaded = true,
        serverName = "Cycling club",
        serverDescription = "Weekend rides",
        registrationsOpen = false,
    )

    @Test
    fun responseMovesLoginButKeepsFieldAndClearsStaleDataImmediately() = form {
        val model = server.model as MutableValue<AuthComponent.Model>
        val address = onNodeWithTag("auth-address").requestFocus()
        val field = address.getUnclippedBoundsInRoot()
        fun loginTop() = onNodeWithTag("auth-login").getUnclippedBoundsInRoot().top
        val start = loginTop()
        mainClock.autoAdvance = false
        model.value = loaded
        mainClock.advanceTimeBy(64)
        val middle = loginTop()
        mainClock.advanceTimeBy(240)
        assertTrue(start < middle && middle < loginTop())
        assertEquals(field, address.assertIsFocused().getUnclippedBoundsInRoot())
        onNodeWithTag("auth-notice").assertExists()
        model.value = loaded.copy(textInput = "new.example", isServerInfoLoaded = false)
        mainClock.advanceTimeByFrame()
        onNodeWithText("Weekend rides", useUnmergedTree = true).assertDoesNotExist()
        mainClock.advanceTimeByFrame()
        onNodeWithTag("auth-login").assertIsNotEnabled()
    }

    @Test
    fun releasingOnMovingHelpDoesNotOpenIt() = form {
        val help = onNodeWithTag("auth-help")
        help.assertExists()
        mainClock.autoAdvance = false
        (server.model as MutableValue<AuthComponent.Model>).value = loaded
        mainClock.advanceTimeBy(64)
        help.performTouchInput { down(center) }
        mainClock.advanceTimeBy(48)
        help.performTouchInput { up() }
        assertEquals(0, helpRequests)
        mainClock.advanceTimeBy(220)
        help.performTouchInput { click() }
        assertEquals(1, helpRequests)
    }

    @Test
    fun releasingOnTheMovingButtonCannotSignInButAFreshTapCan() = form {
        val login = onNodeWithTag("auth-login")
        login.assertIsNotEnabled()
        mainClock.autoAdvance = false
        (server.model as MutableValue<AuthComponent.Model>).value = loaded
        mainClock.advanceTimeBy(96)
        login.performTouchInput { down(center) }
        val down = login.getUnclippedBoundsInRoot().top
        mainClock.advanceTimeBy(48)
        assertTrue(login.getUnclippedBoundsInRoot().top > down)
        login.performTouchInput { up() }
        assertEquals(0, logins)
        mainClock.advanceTimeBy(200)
        login.performTouchInput { click() }
        assertEquals(1, logins)
    }

    @Test
    fun restoredDetailsAreStableAndDescriptionReversesWithoutReadingHiddenText() {
        val description = "Bike route with a steep hill. ".repeat(8)
        (server.model as MutableValue<AuthComponent.Model>).value = loaded.copy(serverDescription = description)
        form {
            fun loginTop() = onNodeWithTag("auth-login").getUnclippedBoundsInRoot().top
            val toggle = onNodeWithTag("auth-description")
            val closed = loginTop()
            mainClock.autoAdvance = false
            mainClock.advanceTimeBy(240)
            assertEquals(closed, loginTop())
            toggle.performClick()
            mainClock.advanceTimeBy(64)
            val opening = loginTop()
            mainClock.advanceTimeBy(240)
            val open = loginTop()
            assertTrue(closed < opening && opening < open)
            toggle.performClick()
            mainClock.advanceTimeBy(64)
            onNodeWithText(description).assertDoesNotExist()
            val closing = loginTop()
            assertTrue(closed < closing && closing < open)
            toggle.performClick()
            mainClock.advanceTimeBy(240)
            assertEquals(open, loginTop())
            onNodeWithText(description).assertExists()
        }
    }

    @Test
    fun reducedMotionShowsExactlyTheShortDescriptionsWithoutDisclosure() = form(reduced = true) {
        mainClock.autoAdvance = false
        val model = server.model as MutableValue<AuthComponent.Model>
        listOf("a".repeat(135), "a\nb\nc").forEach { description ->
            model.value = loaded.copy(serverDescription = description)
            mainClock.advanceTimeByFrame()
            onNodeWithText(description).assertExists()
            onNodeWithTag("auth-description").assertDoesNotExist()
        }
        listOf("a".repeat(136), "a\nb\nc\nd").forEach { description ->
            model.value = loaded.copy(serverDescription = description)
            mainClock.advanceTimeByFrame()
            onNodeWithText(description).assertDoesNotExist()
            onNodeWithTag("auth-description").performClick()
            mainClock.advanceTimeByFrame()
            onNodeWithText(description).assertExists()
            onNodeWithTag("auth-description").performClick()
            mainClock.advanceTimeByFrame()
            onNodeWithText(description, useUnmergedTree = true).assertDoesNotExist()
        }
    }

    @Test
    fun documentRevealsBelowItsHeadingWithoutOpeningOtherSections() = runSkikoComposeUiTest(
        size = Size(440f, 1100f), density = Density(1f),
    ) {
        val component = InstanceComponentPreview(
            InstanceComponent.Model(documents = mapOf(
                InstanceDocument.PRIVACY_POLICY to "Test policy. ".repeat(20),
                InstanceDocument.TERMS_OF_SERVICE to "Another section",
            )),
        )
        setContent {
            CompositionLocalProvider(LocalReduceMotion provides false) {
                TackleTheme(systemIsDark = false) { InstanceContent(component) }
            }
        }
        val policy = onNodeWithTag("instance-document-PRIVACY_POLICY")
        val heading = policy.getUnclippedBoundsInRoot()
        fun next() = onNodeWithTag("instance-document-TERMS_OF_SERVICE").getUnclippedBoundsInRoot().top
        val closed = next()
        mainClock.autoAdvance = false
        policy.performClick()
        mainClock.advanceTimeBy(64)
        val opening = next()
        mainClock.advanceTimeBy(220)
        assertTrue(closed < opening && opening < next())
        assertEquals(heading, policy.getUnclippedBoundsInRoot())
        onNodeWithText("Another section").assertDoesNotExist()
    }

    private fun form(reduced: Boolean = false, block: ComposeUiTest.() -> Unit) =
        runSkikoComposeUiTest(size = Size(440f, 1200f), density = Density(1f)) {
            setContent {
                CompositionLocalProvider(LocalReduceMotion provides reduced) {
                    TackleTheme(systemIsDark = false) { ScreenAuthorize(server, server.model.subscribeAsState().value) }
                }
            }
            block()
        }
}
