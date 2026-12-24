package com.sedsoftware.tackle.auth.integration

import assertk.assertThat
import assertk.assertions.contains
import assertk.assertions.isEqualTo
import assertk.assertions.isGreaterThan
import assertk.assertions.isNotEmpty
import assertk.assertions.isNull
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.auth.AuthComponent
import com.sedsoftware.tackle.auth.AuthComponentGateways
import com.sedsoftware.tackle.auth.Constants
import com.sedsoftware.tackle.auth.Responses
import com.sedsoftware.tackle.auth.model.CredentialsState
import com.sedsoftware.tackle.auth.stubs.AuthComponentSettingsStub
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.OAuthRegistration
import com.sedsoftware.tackle.utils.test.ComponentTest
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

class AuthComponentTest : ComponentTest<AuthComponent>() {

    private val openServer = Responses.validInstanceDetails.copy(domain = "mastodon.social", registrationsOpen = true)
    private val invite = "https://mastodon.social/invite/Ab_1-2"

    private val api: AuthComponentGateways.Api = mock {
        everySuspend { getServerInfo(any()) } returns Responses.validInstanceDetails
        everySuspend { createApp(any()) } returns Responses.validApplicationDetails
        everySuspend { startAuthFlow(any(), any(), any(), any(), any()) } returns Responses.TOKEN
        everySuspend { verifyCredentials() } returns Responses.validAccountDetails
    }

    private val database: AuthComponentGateways.Database = mock {
        everySuspend { cacheInstanceInfo(any()) } returns Unit
    }

    private val settings: AuthComponentGateways.Settings = AuthComponentSettingsStub()

    private val tools: AuthComponentGateways.Tools = mock {
        everySuspend { getClientData() } returns Responses.validClientData
        everySuspend { openUrl(any()) } returns Unit
        everySuspend { getTextInputEndDelay() } returns 0L
    }

    private val activeModel: AuthComponent.Model
        get() = component.model.value

    @BeforeTest
    fun beforeTest() {
        setUp()
    }

    @AfterTest
    fun afterTest() {
        tearDown()
    }

    @Test
    fun `component creation should switch state to UNAUTHORIZED if token is not available`() = runTest {
        // given
        asUnauthorized()
        // when
        // then
        assertThat(activeModel.credentialsState).isEqualTo(CredentialsState.UNAUTHORIZED)
    }

    @Test
    fun `onTextInput should call for server info load`() = runTest {
        // given
        val url = "mastodon.social"
        asUnauthorized()
        // when
        component.onTextInput(url)
        // then
        assertThat(activeModel.credentialsState).isEqualTo(CredentialsState.UNAUTHORIZED)
        assertThat(activeModel.textInput).isEqualTo(url)
        assertThat(activeModel.serverName).isNotEmpty()
        assertThat(activeModel.serverDescription).isNotEmpty()
        assertThat(activeModel.isServerInfoLoaded).isEqualTo(true)
        assertThat(activeModel.registrationsOpen).isNull()
    }

    @Test
    fun `editing the server and retrying after a failure should replace the previous registration status`() {
        val closed = Responses.validInstanceDetails.copy(registrationsOpen = false)
        everySuspend { api.getServerInfo(any()) } returns closed
        component.onTextInput("mastodon.social")
        assertThat(activeModel.registrationsOpen).isEqualTo(false)

        component.onTextInput("")
        assertThat(activeModel.registrationsOpen).isNull()
        component.onTextInput("mastodon.social")
        everySuspend { api.getServerInfo(any()) } throws IllegalStateException("Unavailable")
        component.onTextInput("example.org")
        assertThat(activeModel.isServerInfoError).isEqualTo(true)
        assertThat(activeModel.registrationsOpen).isNull()

        everySuspend { api.getServerInfo(any()) } returns closed.copy(domain = "example.org", registrationsOpen = true)
        component.onTextInput("example.org")
        assertThat(activeModel.isServerInfoLoaded).isEqualTo(true)
        assertThat(activeModel.registrationsOpen).isEqualTo(true)
    }

    @Test
    fun `onRetryButtonClick should proceed with retrying`() = runTest {
        asUnauthorized()
        // when
        // then
        assertThat(activeModel.credentialsState).isEqualTo(CredentialsState.UNAUTHORIZED)
        // and when
        asAuthorized()
        component.onRetryButtonClick()
        assertThat(activeModel.credentialsState).isEqualTo(CredentialsState.AUTHORIZED)
    }

    @Test
    fun `onShowLearnMore should show bottom sheet`() {
        // given
        asUnauthorized()
        // when
        component.onShowLearnMore()
        // then
        assertThat(activeModel.isLearnMoreVisible).isEqualTo(true)
    }

    @Test
    fun `onHideLearnMore should hide bottom sheet`() {
        // given
        asUnauthorized()
        // when
        component.onShowLearnMore()
        // then
        assertThat(activeModel.isLearnMoreVisible).isEqualTo(true)
        // and when
        component.onHideLearnMore()
        // then
        assertThat(activeModel.isLearnMoreVisible).isEqualTo(false)
    }

    @Test
    fun `onJoinMastodonClick should hide bottom sheet`() {
        // given
        asUnauthorized()
        // when
        component.onShowLearnMore()
        // then
        assertThat(activeModel.isLearnMoreVisible).isEqualTo(true)
        // and when
        component.onJoinMastodonClick()
        // then
        assertThat(activeModel.isLearnMoreVisible).isEqualTo(false)
    }

    @Test
    fun `onAuthenticateClick should run auth flow even when registrations are closed`() {
        // given
        val url = "mastodon.social"
        everySuspend { api.getServerInfo(any()) } returns Responses.validInstanceDetails.copy(registrationsOpen = false)
        asUnauthorized()
        // when
        component.onTextInput(url)
        assertThat(activeModel.registrationsOpen).isEqualTo(false)
        component.onAuthenticateClick()
        // then
        assertThat(activeModel.credentialsState).isEqualTo(CredentialsState.AUTHORIZED)
        assertThat(settings.token).isNotEmpty()
        assertThat(componentOutput).contains(ComponentOutput.Auth.AuthFlowCompleted)
        verifySuspend(exactly(1)) { api.getServerInfo(any()) }
    }

    @Test
    fun `api exceptions should call related output`() = runTest {
        // given
        val exception = IllegalStateException("Test")
        val url = "mastodon.social"
        everySuspend { api.getServerInfo(any()) } throws exception
        everySuspend { api.createApp(any()) } throws exception
        everySuspend { api.startAuthFlow(any(), any(), any(), any(), any()) } throws exception
        everySuspend { api.verifyCredentials() } throws exception
        asUnauthorized()
        // when
        component.onTextInput(url)
        component.onAuthenticateClick()
        // then
        assertThat(componentOutput).isNotEmpty()
        assertThat(componentOutput.count { it is ComponentOutput.Common.ErrorCaught }).isGreaterThan(0)
    }

    @Test
    fun `external registration should recover from browser failure and allow sign-in after approval`() {
        val failure = IllegalStateException("Browser unavailable")
        everySuspend { api.getServerInfo(any()) } returns openServer.copy(approvalRequired = true)
        everySuspend { tools.openUrl(any()) } throws failure
        component.onTextInput("mastodon.social")
        assertThat(activeModel.approvalRequired).isEqualTo(true)
        component.onRegisterClick()
        assertThat(activeModel.registrationStarted).isEqualTo(false)
        assertThat(componentOutput.size).isEqualTo(0)
        assertThat(activeModel.browserNotice).isEqualTo(AuthComponent.BrowserNotice.REGISTRATION_FAILED)

        everySuspend { tools.openUrl(any()) } returns Unit
        component.onRegisterClick()
        verifySuspend(exactly(2)) { tools.openUrl("https://mastodon.social/auth/sign_up") }
        verifySuspend(exactly(0)) { api.createApp(any()) }
        assertThat(activeModel.registrationStarted).isEqualTo(true)
        assertThat(activeModel.credentialsState).isEqualTo(CredentialsState.UNAUTHORIZED)
        component.onAuthenticateClick()
        verifySuspend(exactly(1)) { api.startAuthFlow(any(), any(), any(), any(), null) }
        assertThat(componentOutput.last()).isEqualTo(ComponentOutput.Auth.AuthFlowCompleted)
    }

    @Test
    fun `external registration should use HTTPS custom URL and fall back for unsafe schemes`() {
        val custom = "https://mastodon.social/join"
        everySuspend { api.getServerInfo(any()) } returns openServer.copy(registrationUrl = custom)
        component.onTextInput("mastodon.social")
        component.onRegisterClick()
        verifySuspend(exactly(1)) { tools.openUrl(custom) }

        everySuspend { api.getServerInfo(any()) } returns openServer.copy(registrationUrl = "javascript:alert(1)")
        component.onTextInput("mastodon.social")
        assertThat(activeModel.registrationStarted).isEqualTo(false)
        component.onRegisterClick()
        verifySuspend(exactly(1)) { tools.openUrl("https://mastodon.social/auth/sign_up") }
        verifySuspend(exactly(0)) { tools.openUrl("javascript:alert(1)") }
    }

    @Test
    fun `invalid invitations should not forward the code to another host or start registration`() {
        component.onTextInput("https://mastodon.social@example.org/invite/Ab_1-2")
        assertThat(activeModel.isServerInfoError).isEqualTo(true)
        component.onTextInput("https://mastodon.social/invite/")
        assertThat(activeModel.hasInvitation).isEqualTo(false)
        component.onRegisterClick()
        verifySuspend(exactly(0)) { api.getServerInfo(any()) }
        verifySuspend(exactly(0)) { tools.openUrl(any()) }
        verifySuspend(exactly(0)) { api.createApp(any()) }
    }

    @Test
    fun `closed server invitation should open in browser and be discarded on edit`() {
        everySuspend { api.getServerInfo(any()) } returns openServer.copy(registrationsOpen = false)
        component.onTextInput(invite)
        verifySuspend(exactly(1)) { api.getServerInfo(Constants.DOMAIN) }
        assertThat(activeModel.hasInvitation).isEqualTo(true)
        component.onRegisterClick()
        assertThat(activeModel.registrationStarted).isEqualTo(true)
        component.onTextInput("mastodon.social")
        assertThat(activeModel.hasInvitation).isEqualTo(false)
        assertThat(activeModel.registrationStarted).isEqualTo(false)
        component.onRegisterClick()
        verifySuspend(exactly(1)) { tools.openUrl(invite) }
        verifySuspend(exactly(0)) { tools.openUrl("https://mastodon.social/auth/sign_up") }
    }

    @Test
    fun `OAuth registration should send invitation code for a closed server and navigate after verification`() {
        everySuspend { api.getServerInfo(any()) } returns openServer.copy(registrationsOpen = false, registrationOAuth = true)
        component.onTextInput(invite)
        component.onRegisterClick()
        verifySuspend(exactly(1)) { api.getServerInfo(Constants.DOMAIN) }
        verifySuspend(exactly(1)) { api.startAuthFlow(any(), any(), any(), any(), OAuthRegistration("Ab_1-2")) }
        verifySuspend(exactly(0)) { tools.openUrl(any()) }
        assertThat(componentOutput).isEqualTo(listOf(ComponentOutput.Auth.AuthFlowCompleted))
    }

    @Test
    fun `failed OAuth setup should keep the original form and allow ordinary sign-in`() {
        val failure = IllegalStateException("Cannot create client")
        everySuspend { api.getServerInfo(any()) } returns openServer.copy(registrationOAuth = true)
        everySuspend { api.createApp(any()) } throws failure
        component.onTextInput("mastodon.social")
        component.onRegisterClick()
        assertThat(activeModel.registrationStarted).isEqualTo(false)
        assertThat(activeModel.registrationActive).isEqualTo(false)
        assertThat(componentOutput.size).isEqualTo(0)
        assertThat(activeModel.browserNotice).isEqualTo(AuthComponent.BrowserNotice.REGISTRATION_FAILED)
        verifySuspend(exactly(0)) { api.startAuthFlow(any(), any(), any(), any(), any()) }

        everySuspend { api.createApp(any()) } returns Responses.validApplicationDetails
        component.onAuthenticateClick()
        verifySuspend(exactly(1)) { api.startAuthFlow(any(), any(), any(), any(), null) }
        assertThat(componentOutput.last()).isEqualTo(ComponentOutput.Auth.AuthFlowCompleted)
    }

    @Test
    fun `unconfirmed OAuth registration should clear the token and allow ordinary sign-in later`() {
        everySuspend { api.getServerInfo(any()) } returns openServer.copy(registrationOAuth = true)
        everySuspend { api.verifyCredentials() } throws TackleException.RemoteServerException("Pending", 403, "Pending")
        component.onTextInput("mastodon.social")
        component.onRegisterClick()
        verifySuspend(exactly(1)) { api.startAuthFlow(any(), any(), any(), any(), OAuthRegistration()) }
        assertThat(activeModel.registrationStarted).isEqualTo(true)
        assertThat(activeModel.registrationActive).isEqualTo(false)
        assertThat(activeModel.credentialsState).isEqualTo(CredentialsState.UNAUTHORIZED)
        assertThat(settings.token).isEqualTo("")
        assertThat(componentOutput.contains(ComponentOutput.Auth.AuthFlowCompleted)).isEqualTo(false)

        everySuspend { api.verifyCredentials() } returns Responses.validAccountDetails
        component.onAuthenticateClick()
        verifySuspend(exactly(1)) { api.startAuthFlow(any(), any(), any(), any(), null) }
        assertThat(componentOutput.last()).isEqualTo(ComponentOutput.Auth.AuthFlowCompleted)
    }

    @Test
    fun `pending registration should ignore duplicate actions and allow cancellation then retry or login`() {
        everySuspend { api.getServerInfo(any()) } returns openServer.copy(registrationOAuth = true)
        val attempts = mutableListOf<OAuthRegistration?>()
        val pendingApi = object : AuthComponentGateways.Api by api {
            override suspend fun startAuthFlow(
                id: String,
                secret: String,
                uri: String,
                scopes: String,
                registration: OAuthRegistration?,
            ): String {
                attempts.add(registration)
                if (registration != null) awaitCancellation()
                return Responses.TOKEN
            }
        }
        val auth = createComponent(pendingApi)
        auth.onTextInput("mastodon.social")
        repeat(2) {
            auth.onRegisterClick()
            auth.onRegisterClick()
            auth.onAuthenticateClick()
            assertThat(auth.model.value.registrationActive).isEqualTo(true)
            auth.onCancelAuthClick()
            assertThat(auth.model.value.registrationActive).isEqualTo(false)
            assertThat(auth.model.value.registrationStarted).isEqualTo(true)
            assertThat(settings.clientSecret).isEqualTo("")
        }
        auth.onAuthenticateClick()
        assertThat(attempts).isEqualTo(listOf(OAuthRegistration(), OAuthRegistration(), null))
        assertThat(componentOutput).isEqualTo(listOf(ComponentOutput.Auth.AuthFlowCompleted))
    }

    @Test
    fun `cancel should stop a pending login and permit a fresh attempt`() {
        var attempts = 0
        var cancelled = false
        val pendingApi = object : AuthComponentGateways.Api by api {
            override suspend fun startAuthFlow(
                id: String,
                secret: String,
                uri: String,
                scopes: String,
                registration: OAuthRegistration?,
            ): String {
                if (++attempts == 1) {
                    try {
                        awaitCancellation()
                    } finally {
                        cancelled = true
                    }
                }
                return Responses.TOKEN
            }
        }
        val auth = createComponent(pendingApi)
        componentOutput.clear()
        auth.onTextInput("mastodon.social")
        auth.onAuthenticateClick()
        auth.onAuthenticateClick()
        assertThat(auth.model.value.isOauthFlowActive).isEqualTo(true)
        assertThat(attempts).isEqualTo(1)
        auth.onCancelAuthClick()
        assertThat(cancelled).isEqualTo(true)
        assertThat(auth.model.value.isOauthFlowActive).isEqualTo(false)
        assertThat(settings.clientSecret).isEqualTo("")
        assertThat(componentOutput.size).isEqualTo(0)
        auth.onAuthenticateClick()
        assertThat(componentOutput).isEqualTo(listOf(ComponentOutput.Auth.AuthFlowCompleted))
    }

    @Test
    fun `denial should leave the selected instance ready for retry`() {
        everySuspend { api.startAuthFlow(any(), any(), any(), any(), any()) } returns ""
        componentOutput.clear()
        component.onTextInput("mastodon.social")
        component.onAuthenticateClick()
        assertThat(activeModel.isOauthFlowActive).isEqualTo(false)
        assertThat(activeModel.isServerInfoLoaded).isEqualTo(true)
        assertThat(settings.token).isEqualTo("")
        assertThat(componentOutput.size).isEqualTo(0)
        everySuspend { api.startAuthFlow(any(), any(), any(), any(), any()) } returns Responses.TOKEN
        component.onAuthenticateClick()
        assertThat(componentOutput).isEqualTo(listOf(ComponentOutput.Auth.AuthFlowCompleted))
    }

    @Test
    fun `restart after interrupted registration returns to sign-in on forbidden verification`() {
        everySuspend { api.getServerInfo(any()) } returns openServer.copy(registrationOAuth = true)
        everySuspend { api.verifyCredentials() } throws IllegalStateException("Offline")
        component.onTextInput("mastodon.social")
        component.onRegisterClick()
        assertThat(activeModel.credentialsState).isEqualTo(CredentialsState.EXISTING_USER_CHECK_FAILED)
        assertThat(settings.token).isEqualTo(Responses.TOKEN)

        everySuspend { api.verifyCredentials() } throws TackleException.RemoteServerException("Pending", 403, "Pending")
        val restored = createComponent()
        assertThat(restored.model.value.credentialsState).isEqualTo(CredentialsState.UNAUTHORIZED)
        assertThat(settings.token).isEqualTo("")
        assertThat(settings.clientId).isEqualTo("")

        everySuspend { api.verifyCredentials() } returns Responses.validAccountDetails
        restored.onTextInput("mastodon.social")
        restored.onAuthenticateClick()
        assertThat(componentOutput.last()).isEqualTo(ComponentOutput.Auth.AuthFlowCompleted)
    }

    @Test
    fun `forbidden verification of a previously verified account preserves the session for retry`() {
        asAuthorized()
        settings.ownId = Constants.OWN_USER_ID
        everySuspend { api.verifyCredentials() } throws TackleException.RemoteServerException(null, 403, null)
        val restored = createComponent()
        assertThat(restored.model.value.credentialsState).isEqualTo(CredentialsState.EXISTING_USER_CHECK_FAILED)
        assertThat(settings.token).isEqualTo(Constants.TOKEN)
        assertThat(settings.ownId).isEqualTo(Constants.OWN_USER_ID)

        everySuspend { api.verifyCredentials() } returns Responses.validAccountDetails
        restored.onRetryButtonClick()
        assertThat(componentOutput.last()).isEqualTo(ComponentOutput.Auth.AuthFlowCompleted)
        verifySuspend(exactly(0)) { api.startAuthFlow(any(), any(), any(), any(), any()) }
    }

    @Test
    fun `restart with a valid token should deliver navigation even for immediate verification`() {
        asAuthorized()
        componentOutput.clear()
        val restored = createComponent()
        assertThat(restored.model.value.credentialsState).isEqualTo(CredentialsState.AUTHORIZED)
        assertThat(componentOutput).isEqualTo(listOf(ComponentOutput.Auth.AuthFlowCompleted))
        verifySuspend(exactly(0)) { api.createApp(any()) }
    }

    @Test
    fun `rejected session should clear identity and allow another account on the same server`() {
        asAuthorized()
        settings.ownId = "old"
        settings.ownAvatar = "old avatar"
        settings.ownUsername = "old name"
        val failure = TackleException.RemoteServerException("Expired", 401, "Expired")
        everySuspend { api.verifyCredentials() } throws failure
        componentOutput.clear()
        val restored = createComponent()
        assertThat(restored.model.value.credentialsState).isEqualTo(CredentialsState.UNAUTHORIZED)
        assertThat(componentOutput).isEqualTo(listOf(ComponentOutput.Common.ErrorCaught(failure)))
        assertThat(settings.token).isEqualTo("")
        assertThat(settings.ownId).isEqualTo("")
        assertThat(settings.ownAvatar).isEqualTo("")
        assertThat(settings.ownUsername).isEqualTo("")
        everySuspend { api.verifyCredentials() } returns Responses.validAccountDetails
        restored.onTextInput("mastodon.social")
        restored.onAuthenticateClick()
        assertThat(settings.ownId).isEqualTo(Constants.OWN_USER_ID)
        assertThat(settings.ownUsername).isEqualTo(Constants.OWN_USERNAME)
        assertThat(settings.ownAvatar).isEqualTo(Constants.OWN_AVATAR)
        assertThat(componentOutput.last()).isEqualTo(ComponentOutput.Auth.AuthFlowCompleted)
    }

    override fun createComponent(): AuthComponent = createComponent(api)

    private fun createComponent(api: AuthComponentGateways.Api): AuthComponent =
        AuthComponentDefault(
            componentContext = DefaultComponentContext(lifecycle),
            storeFactory = DefaultStoreFactory(),
            api = api,
            database = database,
            settings = settings,
            tools = tools,
            dispatchers = testDispatchers,
            authOutput = { componentOutput.add(it) }
        )

    private fun asAuthorized() {
        settings.domainNormalized = Constants.DOMAIN
        settings.token = Constants.TOKEN
    }

    private fun asUnauthorized() {
        settings.domainNormalized = Constants.DOMAIN
        settings.token = ""
    }
}
