package com.sedsoftware.tackle.root.integration

import assertk.assertThat
import assertk.assertions.hasClass
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.decompose.router.stack.active
import com.arkivanov.essenty.lifecycle.destroy
import com.sedsoftware.tackle.auth.AuthComponent
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.OAuthApi
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.editor.EditorComponent
import com.sedsoftware.tackle.main.MainComponent
import com.sedsoftware.tackle.root.RootComponent
import com.sedsoftware.tackle.utils.test.ComponentTest
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

class RootSessionTest : ComponentTest<RootComponent>() {
    private val settings = SessionSettings()
    private val oauth = mock<OAuthApi>()
    private lateinit var authOutput: (ComponentOutput) -> Unit
    private lateinit var mainOutput: (ComponentOutput) -> Unit
    private lateinit var editorOutput: (ComponentOutput) -> Unit

    @BeforeTest
    fun signIn() {
        setUp()
        authOutput(ComponentOutput.Auth.AuthFlowCompleted)
    }

    @AfterTest
    fun close() {
        lifecycle.destroy()
        tearDown()
    }

    @Test
    fun logoutClearsSessionAndIgnoresStaleOutputsAfterNewLogin() = runTest {
        everySuspend { oauth.revokeToken(any(), any(), any(), any()) } returns Unit
        val oldMain = mainOutput
        oldMain(ComponentOutput.ProfileTab.LogoutRequested)
        assertSignedOut()
        settings.token = "second"
        authOutput(ComponentOutput.Auth.AuthFlowCompleted)
        oldMain(ComponentOutput.ProfileTab.LogoutRequested)
        oldMain(unauthorized())
        assertThat(settings.token).isEqualTo("second")
        assertThat(component.childStack.active.instance).hasClass(RootComponent.Child.Main::class)
        verifySuspend(exactly(1)) { oauth.revokeToken("https://example.org", "id", "secret", "first") }
    }

    @Test
    fun revokeFailureIsReportedAfterLocalLogout() = runTest {
        everySuspend { oauth.revokeToken(any(), any(), any(), any()) } throws IllegalStateException()
        val message = async(start = CoroutineStart.UNDISPATCHED) { component.errorMessages.first() }
        mainOutput(ComponentOutput.ProfileTab.LogoutRequested)
        assertSignedOut()
        assertThat(message.await()).isEqualTo(TackleException.TokenRevocationFailed)
    }

    @Test
    fun unauthorizedFromEditorRemovesBackStackAndSheetWithoutRevocation() = runTest {
        mainOutput(ComponentOutput.HomeTab.EditorRequested)
        editorOutput(ComponentOutput.SingleStatus.AlternateTextClicked("description"))
        editorOutput(unauthorized())
        assertSignedOut()
        verifySuspend(exactly(0)) { oauth.revokeToken(any(), any(), any(), any()) }
    }

    private fun unauthorized() = ComponentOutput.Common.ErrorCaught(
        TackleException.RemoteServerException(null, 401, null)
    )

    private fun assertSignedOut() {
        assertThat(component.childStack.value.items.single().instance).hasClass(RootComponent.Child.Auth::class)
        assertThat(component.alternateTextDialog.value.child).isNull()
        with(settings) {
            assertThat(listOf(token, clientId, clientSecret, ownId, ownUsername, ownAvatar, domainShort, domainNormalized,
                emojiLastCachedTimestamp).all { it.isEmpty() }).isEqualTo(true)
            assertThat(lastSelectedLanguageCode).isEqualTo("en")
        }
    }

    override fun createComponent(): RootComponent = RootComponentDefault(
        componentContext = DefaultComponentContext(lifecycle),
        dispatchers = testDispatchers,
        session = SessionManager(settings, oauth),
        authComponent = { _, output -> authOutput = output; mock<AuthComponent>() },
        mainComponent = { _, output -> mainOutput = output; mock<MainComponent>() },
        editorComponent = { _, output -> editorOutput = output; mock<EditorComponent>() },
        mediaComponent = { _, _, _, _, _ -> error("Unexpected media") },
        timelineComponent = { _, _, _, _ -> error("Unexpected timeline") },
    )

    private class SessionSettings : TackleSettings {
        override var domainNormalized = "https://example.org"
        override var domainShort = "example.org"
        override var clientId = "id"
        override var clientSecret = "secret"
        override var token = "first"
        override var ownAvatar = "avatar"
        override var ownUsername = "alex"
        override var ownId = "account"
        override var emojiLastCachedTimestamp = "yesterday"
        override var lastSelectedLanguageName = "English"
        override var lastSelectedLanguageCode = "en"
    }
}
