package com.sedsoftware.tackle.auth.domain

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNotEmpty
import assertk.assertions.isSameInstanceAs
import com.sedsoftware.tackle.auth.AuthComponentGateways
import com.sedsoftware.tackle.auth.Constants
import com.sedsoftware.tackle.auth.Responses
import com.sedsoftware.tackle.auth.model.ObtainedCredentials
import com.sedsoftware.tackle.auth.stubs.AuthComponentSettingsStub
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.CredentialAccountSource
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.domain.model.type.CredentialPrivacy
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertFailsWith

class AuthFlowManagerTest {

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

    private val manager: AuthFlowManager = AuthFlowManager(api, database, settings, tools)

    @Test
    fun legacyLoginRetainsAppKeyUntilSessionEnds() = runTest {
        val app = Responses.validApplicationDetails.copy(vapidPublicKey = "legacy")
        everySuspend { api.createApp(any()) } returns app
        val instance = Instance(domain = "mastodon.social", version = "4.2.0")
        manager.authenticate(instance.domain, instance = instance).getOrThrow()
        assertThat(settings.vapidPublicKey).isEqualTo("legacy")
        assertThat(settings.standardPush).isEqualTo(false)

        manager.clearCredentials()
        assertThat(settings.vapidPublicKey).isEqualTo("")
    }

    @Test
    fun verifiedExistingLoginRefreshesKeyAndChecksStandardSeparately() = runTest {
        savedSession()
        val versions = mapOf("4.3.9" to false, "4.4.0" to true, "4.10.2+custom" to true, "5.0.0" to true, "unknown" to false)
        versions.forEach { (version, standard) ->
            val config = Instance.Config(vapidPublicKey = version)
            val info = Instance(domain = settings.domainShort, version = version, config = config)
            everySuspend { api.getServerInfo(any()) } returns info
            assertThat(manager.verifySession(refreshInstance = true).result.getOrThrow()).isEqualTo(true)
            assertThat(settings.vapidPublicKey).isEqualTo(version)
            assertThat(settings.standardPush).isEqualTo(standard)
            assertThat(settings.token).isEqualTo(Constants.TOKEN)
        }
        verifySuspend(exactly(0)) { api.createApp(any()) }
    }

    @Test
    fun onlyAccountVerificationUnauthorizedInvalidatesCredentials() = runTest {
        savedSession()
        settings.vapidPublicKey = "saved"
        settings.standardPush = true
        val unauthorized = TackleException.RemoteServerException(null, 401, null)
        everySuspend { api.getServerInfo(any()) } throws unauthorized
        assertThat(manager.verifySession(refreshInstance = true).result.getOrThrow()).isEqualTo(true)
        assertThat(settings.token).isEqualTo(Constants.TOKEN)
        assertThat(settings.vapidPublicKey).isEqualTo("saved")
        assertThat(settings.standardPush).isEqualTo(true)

        everySuspend { api.verifyCredentials() } throws unauthorized
        assertThat(manager.verifySession(refreshInstance = true).result.exceptionOrNull()).isSameInstanceAs(unauthorized)
        assertThat(settings.token).isEqualTo("")
        assertThat(settings.vapidPublicKey).isEqualTo("")
        assertThat(settings.standardPush).isEqualTo(false)
    }

    @Test
    fun splitWebAndAccountDomainsUseTheVerifiedOrigin() = runTest {
        savedSession()
        settings.domainShort = "social.example.org"
        settings.domainNormalized = "https://social.example.org"
        val config = Instance.Config(vapidPublicKey = "split")
        everySuspend { api.getServerInfo("https://social.example.org") } returns
            Instance(domain = "example.org", version = "4.4.0", config = config)
        manager.verifySession(refreshInstance = true).result.getOrThrow()
        assertThat(settings.vapidPublicKey).isEqualTo("split")
        assertThat(settings.standardPush).isEqualTo(true)
    }

    @Test
    fun changedSessionCannotReceiveAnOldPublicKey() = runTest {
        savedSession()
        settings.vapidPublicKey = "original"
        val config = Instance.Config(vapidPublicKey = "foreign")
        val switched = object : AuthComponentGateways.Api by api {
            override suspend fun getServerInfo(url: String): Instance {
                settings.domainNormalized = "https://other.example"
                return Instance(domain = "mastodon.social", version = "4.5.0", config = config)
            }
        }
        val verification = AuthFlowManager(switched, database, settings, tools).verifySession(refreshInstance = true)
        assertThat(verification.result.getOrThrow()).isEqualTo(true)
        assertThat(verification.current()).isEqualTo(false)
        assertThat(settings.vapidPublicKey).isEqualTo("original")
        assertThat(settings.standardPush).isEqualTo(false)
    }

    private fun savedSession() {
        settings.domainNormalized = Constants.DOMAIN
        settings.domainShort = "mastodon.social"
        settings.token = Constants.TOKEN
    }

    @Test
    fun verifiedPostingDefaultsKeepReadingPreferencesForTheSameAccount() = runTest {
        savedSession()
        val cached = UserPreferences(expandMedia = "hide_all")
        settings.preferences = cached
        val source = CredentialAccountSource("", emptyList(), CredentialPrivacy.PRIVATE, true, "ru", 0)
        everySuspend { api.verifyCredentials() } returns Responses.validAccountDetails.copy(source = source)
        manager.verifySession(refreshInstance = true).result.getOrThrow()
        assertThat(settings.preferences).isEqualTo(
            cached.copy(visibility = StatusVisibility.PRIVATE, language = "ru", sensitive = true)
        )
    }

    private fun serverInfo(limit: Int): Instance = Responses.validInstanceDetails.copy(
        domain = settings.domainShort,
        config = Instance.Config(statuses = Instance.Config.Statuses(maxCharacters = limit), mastodonApiVersion = 7),
    )

    @Test
    fun `each verified session should cache the latest limits and API level`() = runTest {
        savedSession()
        listOf(500, 1500).forEach { limit ->
            val info = serverInfo(limit)
            everySuspend { api.getServerInfo(Constants.DOMAIN) } returns info

            assertThat(manager.verifySession(refreshInstance = true).result.getOrThrow()).isEqualTo(true)

            verifySuspend(exactly(1)) { database.cacheInstanceInfo(info) }
        }
        verifySuspend(exactly(2)) { api.getServerInfo(Constants.DOMAIN) }
    }

    @Test
    fun `failed account verification should not request or cache instance details`() = runTest {
        savedSession()
        val failure = IllegalStateException("Verification failed")
        everySuspend { api.verifyCredentials() } throws failure

        assertThat(manager.verifySession(refreshInstance = true).result.exceptionOrNull()).isSameInstanceAs(failure)

        verifySuspend(exactly(0)) { api.getServerInfo(any()) }
        verifySuspend(exactly(0)) { database.cacheInstanceInfo(any()) }
    }

    @Test
    fun `foreign or incomplete instance details should leave the cache untouched`() = runTest {
        savedSession()
        listOf(serverInfo(500).copy(domain = "other.example"), serverInfo(0)).forEach { info ->
            everySuspend { api.getServerInfo(any()) } returns info
            assertThat(manager.verifySession(refreshInstance = true).result.getOrThrow()).isEqualTo(true)
        }
        verifySuspend(exactly(0)) { database.cacheInstanceInfo(any()) }
    }

    @Test
    fun `failed refresh should preserve the verified account and cached instance`() = runTest {
        savedSession()
        everySuspend { api.getServerInfo(any()) } throws IllegalStateException("Offline")

        assertThat(manager.verifySession(refreshInstance = true).result.getOrThrow()).isEqualTo(true)

        assertThat(settings.token).isEqualTo(Constants.TOKEN)
        assertThat(settings.ownId).isEqualTo(Constants.OWN_USER_ID)
        verifySuspend(exactly(1)) { api.getServerInfo(Constants.DOMAIN) }
        verifySuspend(exactly(0)) { database.cacheInstanceInfo(any()) }
    }

    @Test
    fun `cache failure should not invalidate the verified session`() = runTest {
        savedSession()
        everySuspend { api.getServerInfo(any()) } returns serverInfo(500)
        everySuspend { database.cacheInstanceInfo(any()) } throws IllegalStateException("Disk full")

        assertThat(manager.verifySession(refreshInstance = true).result.getOrThrow()).isEqualTo(true)

        verifySuspend(exactly(1)) { database.cacheInstanceInfo(any()) }
        assertThat(settings.token).isEqualTo(Constants.TOKEN)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun `slow refresh should stop after two seconds and leave cache untouched`() = runTest {
        savedSession()
        val slowApi = object : AuthComponentGateways.Api by api {
            override suspend fun getServerInfo(url: String): Instance {
                delay(10_000L)
                return serverInfo(500)
            }
        }
        val slowManager = AuthFlowManager(slowApi, database, settings, tools)

        assertThat(slowManager.verifySession(refreshInstance = true).result.getOrThrow()).isEqualTo(true)

        assertThat(testScheduler.currentTime).isEqualTo(2_000L)
        verifySuspend(exactly(0)) { database.cacheInstanceInfo(any()) }
    }

    @Test
    fun `cancellation of refresh should propagate`() = runTest {
        savedSession()
        everySuspend { api.getServerInfo(any()) } throws CancellationException("Cancelled")

        assertFailsWith<CancellationException> { manager.verifySession(refreshInstance = true).result }
        verifySuspend(exactly(0)) { database.cacheInstanceInfo(any()) }
    }

    @Test
    fun `getInstanceInfo should load instance info`() = runTest {
        // given
        val domain = Constants.DOMAIN
        // when
        val result = manager.getInstanceInfo(domain)
        // then
        assertThat(result.isSuccess, "Instance info")
    }

    @Test
    fun `verifyCredentials should return true for valid settings`() = runTest {
        // given
        settings.domainNormalized = Constants.DOMAIN
        settings.token = Constants.TOKEN
        // when
        val result = manager.verifySession(refreshInstance = true).result
        // then
        assertThat(result.isSuccess, "Successful request")
        assertThat(result.getOrThrow()).isEqualTo(true)
    }

    @Test
    fun `verifyCredentials should throw an exception if domain is invalid`() = runTest {
        // given
        settings.domainNormalized = ""
        settings.token = Constants.TOKEN
        // when
        val result = manager.verifySession(refreshInstance = true).result
        // then
        assertThat(result.exceptionOrNull()).isSameInstanceAs(TackleException.MissedRegistrationData)
    }

    @Test
    fun `verifyCredentials should throw an exception if token is empty`() = runTest {
        // given
        settings.domainNormalized = Constants.DOMAIN
        settings.token = ""
        // when
        val result = manager.verifySession(refreshInstance = true).result
        // then
        assertThat(result.exceptionOrNull()).isSameInstanceAs(TackleException.MissedRegistrationData)
    }

    @Test
    fun `verifyCredentials should store current user info`() = runTest {
        // given
        settings.domainNormalized = Constants.DOMAIN
        settings.token = Constants.TOKEN
        // when
        manager.verifySession(refreshInstance = true).result.getOrThrow()
        // then
        assertThat(settings.ownAvatar).isEqualTo(Constants.OWN_AVATAR)
        assertThat(settings.ownUsername).isEqualTo(Constants.OWN_USERNAME)
        assertThat(settings.ownId).isEqualTo(Constants.OWN_USER_ID)
    }

    @Test
    fun `createApp should update id and secret settings on success`() = runTest {
        // given
        settings.domainNormalized = ""
        settings.clientId = ""
        settings.clientSecret = ""
        everySuspend { api.createApp(any()) } returns Responses.validApplicationDetails
        // when
        val result = manager.createApp(Constants.DOMAIN)
        // then
        assertThat(result.isSuccess, "Successful credentials request")
        assertThat(settings.domainNormalized, "domain").isEqualTo(Constants.DOMAIN)
        assertThat(settings.clientId, "client_id").isNotEmpty()
        assertThat(settings.clientSecret, "client_secret").isNotEmpty()
    }

    @Test
    fun `cancelling login should propagate and discard temporary credentials`() = runTest {
        everySuspend { api.startAuthFlow(any(), any(), any(), any(), any()) } throws CancellationException("Stopped")
        assertFailsWith<CancellationException> { manager.authenticate("mastodon.social") }
        assertThat(settings.clientSecret).isEqualTo("")
        assertThat(settings.token).isEqualTo("")
    }

    @Test
    fun `startAuthFlow should return true on valid response`() = runTest {
        // given
        val credentials = ObtainedCredentials(
            clientId = Constants.CLIENT_ID,
            clientSecret = Constants.CLIENT_SECRET,
        )
        // when
        val result = manager.startAuthFlow(credentials)
        // then
        assertThat(result.isSuccess, "Successful request")
        assertThat(result.getOrThrow()).isEqualTo(true)
    }

    @Test
    fun `startAuthFlow should return false on invalid response`() = runTest {
        // given
        val credentials = ObtainedCredentials(
            clientId = Constants.CLIENT_ID,
            clientSecret = Constants.CLIENT_SECRET,
        )
        everySuspend { api.startAuthFlow(any(), any(), any(), any(), any()) } returns ""
        // when
        val result = manager.startAuthFlow(credentials)
        // then
        assertThat(result.isSuccess, "Successful request")
        assertThat(result.getOrThrow()).isEqualTo(false)
    }

    @Test
    fun `startAuthFlow should update token setting on valid response`() = runTest {
        // given
        val credentials = ObtainedCredentials(
            clientId = Constants.CLIENT_ID,
            clientSecret = Constants.CLIENT_SECRET,
        )
        // when
        manager.startAuthFlow(credentials)
        // then
        assertThat(settings.token).isNotEmpty()
    }

    @Test
    fun `getTextInputEndDelay should return zero for tests`() {
        assertThat(manager.getTextInputEndDelay()).isEqualTo(0L)
    }
}
