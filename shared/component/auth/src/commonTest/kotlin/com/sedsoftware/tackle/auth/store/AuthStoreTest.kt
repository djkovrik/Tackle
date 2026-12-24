package com.sedsoftware.tackle.auth.store

import assertk.assertThat
import assertk.assertions.contains
import assertk.assertions.isEqualTo
import assertk.assertions.isNotEmpty
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.auth.AuthComponentGateways
import com.sedsoftware.tackle.auth.Constants
import com.sedsoftware.tackle.auth.Responses
import com.sedsoftware.tackle.auth.AuthComponent.BrowserNotice
import com.sedsoftware.tackle.auth.domain.AuthFlowManager
import com.sedsoftware.tackle.auth.model.CredentialsState
import com.sedsoftware.tackle.auth.model.InstanceInfoState
import com.sedsoftware.tackle.auth.stubs.AuthComponentSettingsStub
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.utils.test.StoreTest
import dev.mokkery.answering.calls
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

internal class AuthStoreTest : StoreTest<AuthStore.Intent, AuthStore.State, AuthStore.Label>() {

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


    @BeforeTest
    fun beforeTest() {
        setUp()
    }

    @AfterTest
    fun afterTest() {
        tearDown()
    }

    @Test
    fun `registration should require a loaded server allowing sign-up or an invitation`() = runTest {
        asUnauthorized()
        store.init()
        store.accept(AuthStore.Intent.OnRegisterClicked)
        store.accept(AuthStore.Intent.OnTextInput("mastodon.social"))
        store.accept(AuthStore.Intent.OnRegisterClicked)
        everySuspend { api.getServerInfo(any()) } returns Responses.validInstanceDetails.copy(
            registrationsOpen = false,
            registrationOAuth = true,
        )
        store.accept(AuthStore.Intent.OnTextInput("mastodon.social"))
        store.accept(AuthStore.Intent.OnRegisterClicked)

        verifySuspend(exactly(0)) { tools.openUrl(any()) }
        verifySuspend(exactly(0)) { api.createApp(any()) }
        assertThat(store.state.credentialsState).isEqualTo(CredentialsState.UNAUTHORIZED)
        assertThat(labels.size).isEqualTo(0)
    }

    @Test
    fun `store creation should switch state to AUTHORIZED with navigation call if token is available`() = runTest {
        // given
        asAuthorized()
        // when
        store.init()
        // then
        assertThat(store.state.credentialsState, "Credentials state").isEqualTo(CredentialsState.AUTHORIZED)
        assertThat(labels).contains(AuthStore.Label.NavigateToMainScreen)
    }

    @Test
    fun `OAuth should leave editor limits readable under the web host when account domains differ`() = runTest {
        asUnauthorized()
        val cache = recordInstanceCache()
        everySuspend { api.getServerInfo("https://social.example.org:8443") } returns splitInstance

        store.init()
        store.accept(AuthStore.Intent.OnTextInput("social.example.org:8443"))
        store.accept(AuthStore.Intent.OnAuthenticateButtonClicked)

        assertThat(labels).isEqualTo(listOf(AuthStore.Label.NavigateToMainScreen))
        assertThat(settings.token).isEqualTo(Responses.TOKEN)
        assertThat(settings.domainShort).isEqualTo("social.example.org:8443")
        val cached = cache.getValue(settings.domainShort)
        assertThat(cached.domain).isEqualTo("example.org")
        assertThat(cached.config.statuses.maxCharacters).isEqualTo(1500)
    }

    @Test
    fun `restoring a split domain session should refresh limits under the web host`() = runTest {
        savedSplitSession()
        val cache = recordInstanceCache()
        everySuspend { api.getServerInfo(settings.domainNormalized) } returns splitInstance

        store.init()

        assertThat(labels).isEqualTo(listOf(AuthStore.Label.NavigateToMainScreen))
        assertThat(cache.getValue(settings.domainShort)).isEqualTo(splitInstance)
        verifySuspend(exactly(0)) { api.startAuthFlow(any(), any(), any(), any(), any()) }
    }

    @Test
    fun `refresh should discard split domain limits after a token change`() = runTest {
        savedSplitSession()
        everySuspend { api.getServerInfo(settings.domainNormalized) } calls {
            settings.token = "replacement"
            splitInstance
        }

        store.init()

        verifySuspend(exactly(0)) { database.cacheInstanceInfo(any()) }
        assertThat(settings.token).isEqualTo("replacement")
    }

    @Test
    fun `refresh should discard split domain limits after an origin change`() = runTest {
        savedSplitSession()
        everySuspend { api.getServerInfo(settings.domainNormalized) } calls {
            settings.domainNormalized = "https://other.example.org"
            splitInstance
        }

        store.init()

        verifySuspend(exactly(0)) { database.cacheInstanceInfo(any()) }
    }

    @Test
    fun `failed instance refresh should still navigate for a verified session`() = runTest {
        asAuthorized()
        everySuspend { api.getServerInfo(any()) } throws IllegalStateException("Instance unavailable")

        store.init()

        verifySuspend(exactly(1)) { api.getServerInfo(Constants.DOMAIN) }
        assertThat(store.state.credentialsState).isEqualTo(CredentialsState.AUTHORIZED)
        assertThat(labels).isEqualTo(listOf(AuthStore.Label.NavigateToMainScreen))
    }

    @Test
    fun `retry should refresh the instance after credentials recover`() = runTest {
        asAuthorized()
        everySuspend { api.verifyCredentials() } throws IllegalStateException("Offline")
        val instance = Responses.validInstanceDetails.copy(
            domain = settings.domainShort,
            config = Instance.Config(statuses = Instance.Config.Statuses(maxCharacters = 1500)),
        )
        everySuspend { api.getServerInfo(Constants.DOMAIN) } returns instance
        store.init()
        assertThat(store.state.credentialsState).isEqualTo(CredentialsState.EXISTING_USER_CHECK_FAILED)

        everySuspend { api.verifyCredentials() } returns Responses.validAccountDetails
        store.accept(AuthStore.Intent.OnRetryButtonClicked)

        store.accept(AuthStore.Intent.OnRetryButtonClicked)
        verifySuspend(exactly(2)) { api.verifyCredentials() }
        verifySuspend(exactly(1)) { database.cacheInstanceInfo(instance) }
        assertThat(store.state.credentialsState).isEqualTo(CredentialsState.AUTHORIZED)
        assertThat(labels).isEqualTo(listOf(AuthStore.Label.NavigateToMainScreen))
    }

    @Test
    fun `a verification completed while paused cannot authorize a different session on resume`() {
        asAuthorized()
        store.init()
        settings.token = "another"
        val auth = store as AuthStore
        assertThat(auth.consumeAuthorization()).isEqualTo(false)
        assertThat(auth.state.credentialsState).isEqualTo(CredentialsState.EXISTING_USER_CHECK_FAILED)
        auth.accept(AuthStore.Intent.OnRetryButtonClicked)
        assertThat(auth.consumeAuthorization()).isEqualTo(true)
        assertThat(auth.consumeAuthorization()).isEqualTo(false)
    }

    @Test
    fun `temporary verification failure keeps the verified identity and retries with the saved token`() = runTest {
        asAuthorized()
        settings.ownId = Constants.OWN_USER_ID
        everySuspend { api.verifyCredentials() } throws TackleException.RemoteServerException(null, 503, null)
        store.init()
        assertThat(store.state.credentialsState).isEqualTo(CredentialsState.EXISTING_USER_CHECK_FAILED)
        assertThat(settings.token).isEqualTo(Constants.TOKEN)
        assertThat(settings.ownId).isEqualTo(Constants.OWN_USER_ID)

        everySuspend { api.verifyCredentials() } returns Responses.validAccountDetails
        store.accept(AuthStore.Intent.OnRetryButtonClicked)
        assertThat(labels.last()).isEqualTo(AuthStore.Label.NavigateToMainScreen)
    }

    @Test
    fun `store creation should switch state to UNAUTHORIZED with navigation call if token expired`() = runTest {
        // given
        asAuthorized()
        everySuspend { api.verifyCredentials() } returns Responses.invalidAccountDetails
        // when
        store.init()
        // then
        assertThat(store.state.credentialsState, "Credentials state").isEqualTo(CredentialsState.UNAUTHORIZED)
    }

    @Test
    fun `store creation should switch state to UNAUTHORIZED if token is not available`() = runTest {
        // given
        asUnauthorized()
        // when
        store.init()
        // then
        assertThat(store.state.credentialsState, "Credentials state").isEqualTo(CredentialsState.UNAUTHORIZED)
        assertThat(labels.size).isEqualTo(0)
    }

    @Test
    fun `OnTextInput should update input text`() {
        // given
        val text = "abcde"
        asUnauthorized()
        // when
        store.init()
        store.accept(AuthStore.Intent.OnTextInput(text))
        // then
        assertThat(store.state.userInput).isEqualTo(text)
    }

    @Test
    fun `OnTextInput should load server info`() {
        // given
        val text = "mastodon.social"
        asUnauthorized()
        // when
        store.init()
        store.accept(AuthStore.Intent.OnTextInput(text))
        // then
        assertThat(store.state.instanceInfo.domain).isNotEmpty()
        assertThat(store.state.instanceInfo.title).isNotEmpty()
        assertThat(store.state.instanceInfo.description).isNotEmpty()
        assertThat(store.state.instanceInfo.thumbnailUrl).isNotEmpty()
    }

    @Test
    fun `broken server info from OnTextInput should update instance info state`() {
        // given
        val text = "mastodon.social"
        asUnauthorized()
        everySuspend { api.getServerInfo(any()) } returns Responses.invalidInstanceDetails
        // when
        store.init()
        store.accept(AuthStore.Intent.OnTextInput(text))
        // then
        assertThat(store.state.instanceInfoState).isEqualTo(InstanceInfoState.ERROR)
    }

    @Test
    fun `retry is ignored on the sign in form`() {
        asUnauthorized()
        store.init()
        asAuthorized()
        store.accept(AuthStore.Intent.OnRetryButtonClicked)
        assertThat(store.state.credentialsState).isEqualTo(CredentialsState.UNAUTHORIZED)
        verifySuspend(exactly(0)) { api.verifyCredentials() }
    }

    @Test
    fun `OnAuthenticateButtonClicked should run auth flow`() {
        // given
        asUnauthorized()
        everySuspend { api.getServerInfo(any()) } returns Responses.validInstanceDetails.copy(
            domain = "mastodon.social",
            version = "4.4.0",
            config = Instance.Config(vapidPublicKey = "modern"),
        )
        everySuspend { api.createApp(any()) } returns Responses.validApplicationDetails.copy(vapidPublicKey = "legacy")
        // when
        store.init()
        // then
        assertThat(store.state.credentialsState, "Credentials state").isEqualTo(CredentialsState.UNAUTHORIZED)
        // and when
        store.accept(AuthStore.Intent.OnTextInput("mastodon.social"))
        store.accept(AuthStore.Intent.OnAuthenticateButtonClicked)
        // then
        assertThat(store.state.credentialsState, "Credentials state").isEqualTo(CredentialsState.AUTHORIZED)
        assertThat(settings.vapidPublicKey).isEqualTo("modern")
        assertThat(settings.standardPush).isEqualTo(true)
        assertThat(labels).contains(AuthStore.Label.NavigateToMainScreen)
    }

    @Test
    fun `OnAuthenticateButtonClicked should show an error if api throws an exception`() {
        // given
        asUnauthorized()
        everySuspend { api.startAuthFlow(any(), any(), any(), any(), any()) } throws IllegalStateException("Test")
        // when
        store.init()
        // then
        assertThat(store.state.credentialsState, "Credentials state").isEqualTo(CredentialsState.UNAUTHORIZED)
        // and when
        store.accept(AuthStore.Intent.OnTextInput("mastodon.social"))
        store.accept(AuthStore.Intent.OnAuthenticateButtonClicked)
        // then
        assertThat(store.state.oauthFlowActive, "Credentials state").isEqualTo(false)
        assertThat(labels.size).isEqualTo(0)
        assertThat(store.state.browserNotice).isEqualTo(BrowserNotice.LOGIN_FAILED)
        assertThat(settings.clientSecret).isEqualTo("")
    }

    @Test
    fun `verification failure should stop progress and retry the new token without a second login`() {
        everySuspend { api.verifyCredentials() } throws IllegalStateException("Offline")
        store.init()
        store.accept(AuthStore.Intent.OnTextInput("mastodon.social"))
        store.accept(AuthStore.Intent.OnAuthenticateButtonClicked)
        assertThat(store.state.oauthFlowActive).isEqualTo(false)
        assertThat(store.state.credentialsState).isEqualTo(CredentialsState.EXISTING_USER_CHECK_FAILED)
        assertThat(settings.token).isEqualTo(Responses.TOKEN)

        everySuspend { api.verifyCredentials() } returns Responses.validAccountDetails
        store.accept(AuthStore.Intent.OnRetryButtonClicked)
        verifySuspend(exactly(1)) { api.startAuthFlow(any(), any(), any(), any(), any()) }
        assertThat(labels.last()).isEqualTo(AuthStore.Label.NavigateToMainScreen)
    }

    @Test
    fun `ShowLearnMore should update bottom sheet visibility`() {
        // given
        asUnauthorized()
        // when
        store.init()
        store.accept(AuthStore.Intent.ShowLearnMore(true))
        // then
        assertThat(store.state.learnMoreVisible).isEqualTo(true)
        // and when
        store.accept(AuthStore.Intent.ShowLearnMore(false))
        // then
        assertThat(store.state.learnMoreVisible).isEqualTo(false)
    }

    override fun createStore(): AuthStore {
        return AuthStoreProvider(
            storeFactory = DefaultStoreFactory(),
            manager = AuthFlowManager(
                api = api,
                database = database,
                settings = settings,
                tools = tools,
            ),
            mainContext = Dispatchers.Unconfined,
            ioContext = Dispatchers.Unconfined,
        ).create(autoInit = false)
    }

    private val splitInstance = Responses.validInstanceDetails.copy(
        apiOrigin = "https://social.example.org:8443",
        domain = "example.org",
        config = Instance.Config(statuses = Instance.Config.Statuses(maxCharacters = 1500)),
    )

    private fun savedSplitSession() {
        settings.domainNormalized = "https://social.example.org:8443"
        settings.domainShort = "social.example.org:8443"
        settings.token = Constants.TOKEN
    }

    private fun recordInstanceCache(): Map<String, Instance> {
        val cache = mutableMapOf<String, Instance>()
        everySuspend { database.cacheInstanceInfo(any()) } calls { (info: Instance) ->
            cache[info.cacheDomain] = info
        }
        return cache
    }

    private fun asAuthorized() {
        settings.domainNormalized = Constants.DOMAIN
        settings.domainShort = "mastodon.social"
        settings.token = Constants.TOKEN
    }

    private fun asUnauthorized() {
        settings.domainNormalized = Constants.DOMAIN
        settings.token = ""
    }
}
