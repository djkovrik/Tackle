package com.sedsoftware.tackle.root.integration

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.OAuthApi
import com.sedsoftware.tackle.domain.api.TackleDatabase
import com.sedsoftware.tackle.domain.api.TacklePlatformTools
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.root.PrivacyComponent.Action
import com.sedsoftware.tackle.root.PrivacyComponent.Stage
import dev.mokkery.answering.calls
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.every
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertFailsWith

class PrivacyManagerTest {
    private val events = mutableListOf<String>()
    private val settings = object : TackleSettings by SessionSettings() {
        override var deletionStep = 0
        override fun eraseSettings() {
            events += "settings"
            token = ""
            clientSecret = ""
            ownId = ""
            domainNormalized = ""
        }
    }
    private val tools = mock<TacklePlatformTools>()
    private val oauth = mock<OAuthApi>()
    private val database = mock<TackleDatabase>()
    private val manager = reopen()
    private val local = listOf("images", "files", "database", "settings")

    private fun reopen() = PrivacyManager(settings, oauth, database, tools)

    init {
        every { tools.supportsFirebaseDeletion } returns true
        everySuspend { tools.stopPushForDeletion() } calls { events += "stop" }
        everySuspend { tools.deleteWebPush() } calls { events += "web" }
        everySuspend { tools.deleteRelay() } calls { events += "relay" }
        everySuspend { tools.deleteMessagingToken() } calls { events += "messaging" }
        everySuspend { tools.deleteInstallation() } calls { events += "installation" }
        everySuspend { tools.discardReports() } calls { events += "reports" }
        everySuspend { oauth.revokeToken("https://example.org", "id", "secret", "first") } calls { events += "revoke" }
        everySuspend { tools.clearImageCaches() } calls { events += "images" }
        everySuspend { tools.erasePrivateFiles() } calls { events += "files" }
        everySuspend { database.eraseDatabase() } calls { events += "database" }
    }

    @Test
    fun failedCommitMustBeReconfirmedEvenIfReadersAlreadySeeIt() = runTest {
        var writes = 0
        val unreliable = object : TackleSettings by settings {
            override var deletionStep = 0
                set(value) {
                    field = value
                    if (++writes <= 2) error("Disk full")
                }
        }
        val cleanup = PrivacyManager(unreliable, oauth, database, tools)
        repeat(2) {
            assertFailsWith<IllegalStateException> { cleanup.start() }
            assertThat(cleanup.pending).isEqualTo(true)
            assertThat(events.isEmpty()).isEqualTo(true)
        }
        cleanup.start()
        assertThat(writes).isEqualTo(3)
        assertThat(cleanup.erase(false)).isNull()
    }

    @Test
    fun confirmationIsRequiredAndCredentialsSurviveUntilTheirLastUse() = runTest {
        assertFailsWith<IllegalStateException> { manager.erase(false) }
        assertThat(events.isEmpty()).isEqualTo(true)
        manager.start()
        assertThat(manager.erase(false)).isNull()
        val remote = listOf("stop", "web", "relay", "messaging", "installation", "reports", "revoke")
        assertThat(events.toList()).isEqualTo(remote + local)
        assertThat(reopen().pending).isEqualTo(false)
        assertThat(settings.token).isEqualTo("")
        assertThat(settings.clientSecret).isEqualTo("")
        assertThat(settings.ownId).isEqualTo("")
    }

    @Test
    fun retryAfterRelayTimeoutReusesAcknowledgementsAndOriginalCredentials() = runTest {
        everySuspend { tools.deleteRelay() } calls { awaitCancellation() }
        manager.start()
        assertThat(manager.erase(false)).isEqualTo(Stage.PARTIAL)
        assertThat(events.toList()).isEqualTo(listOf("stop", "web", "messaging", "installation", "reports", "revoke"))
        assertThat(settings.token).isEqualTo("first")
        assertThat(settings.clientSecret).isEqualTo("secret")
        events.clear()
        everySuspend { tools.deleteRelay() } calls { events += "retry" }
        val restarted = reopen()
        restarted.start()
        assertThat(restarted.initial().stage).isEqualTo(Stage.DELETING)
        assertThat(restarted.initial().server).isEqualTo("")
        assertThat(restarted.erase(false)).isNull()
        assertThat(events.toList()).isEqualTo(listOf("stop", "retry") + local)
    }

    @Test
    fun interruptedRequestResumesAtFirstUnconfirmedOperation() = runTest {
        everySuspend { tools.deleteMessagingToken() } calls { awaitCancellation() }
        manager.start()
        val work = launch(start = CoroutineStart.UNDISPATCHED) { manager.erase(false) }
        work.cancelAndJoin()
        assertThat(events.toList()).isEqualTo(listOf("stop", "web", "relay"))
        assertThat(settings.token).isEqualTo("first")
        events.clear()
        everySuspend { tools.deleteMessagingToken() } calls { events += "retry" }
        assertThat(reopen().erase(false)).isNull()
        assertThat(events.toList()).isEqualTo(listOf("stop", "retry", "installation", "reports", "revoke") + local)
    }

    @Test
    fun invalidTokenAndOfflineProvidersDoNotPreventExplicitLocalErasure() = runTest {
        everySuspend { tools.deleteWebPush() } throws TackleException.RemoteServerException(null, 401, null)
        everySuspend { tools.deleteRelay() } throws IllegalStateException()
        everySuspend { tools.deleteMessagingToken() } throws IllegalStateException()
        everySuspend { oauth.revokeToken(any(), any(), any(), any()) } throws TackleException.TokenRevocationFailed
        manager.start()
        assertThat(manager.erase(false)).isEqualTo(Stage.PARTIAL)
        assertThat(events.toList()).isEqualTo(listOf("stop", "reports"))
        assertThat(settings.token).isEqualTo("first")
        assertThat(manager.erase(true)).isNull()
        assertThat(events.toList()).isEqualTo(listOf("stop", "reports", "stop") + local)
        assertThat(settings.token).isEqualTo("")
    }

    @Test
    fun retryInstallationWithoutRepeatingMessagingOrRevocation() = runTest {
        everySuspend { tools.deleteInstallation() } throws IllegalStateException()
        manager.start()
        assertThat(manager.erase(false)).isEqualTo(Stage.PARTIAL)
        assertThat(events.toList()).isEqualTo(listOf("stop", "web", "relay", "messaging", "reports", "revoke"))
        events.clear()
        everySuspend { tools.deleteInstallation() } calls { events += "installation" }
        assertThat(reopen().erase(false)).isNull()
        assertThat(events.toList()).isEqualTo(listOf("stop", "installation") + local)
    }

    @Test
    fun unavailableReportQueueCannotTrapLocalCleanupAfterWarning() = runTest {
        everySuspend { tools.discardReports() } throws IllegalStateException()
        manager.start()
        assertThat(manager.erase(false)).isEqualTo(Stage.PARTIAL)
        assertThat(manager.erase(true)).isNull()
        assertThat(settings.token).isEqualTo("")
        assertThat(reopen().pending).isEqualTo(false)
    }

    @Test
    fun webPushFailureKeepsOAuthUsableForRetry() = runTest {
        everySuspend { tools.deleteWebPush() } throws IllegalStateException()
        manager.start()
        assertThat(manager.erase(false)).isEqualTo(Stage.PARTIAL)
        assertThat(events.toList()).isEqualTo(listOf("stop", "relay", "messaging", "installation", "reports"))
        events.clear()
        everySuspend { tools.deleteWebPush() } calls { events += "web" }
        assertThat(manager.erase(false)).isNull()
        assertThat(events.toList()).isEqualTo(listOf("stop", "web", "revoke") + local)
    }

    @Test
    fun localFailureAfterRevocationRestartsWithoutAnyRemoteCalls() = runTest {
        everySuspend { database.eraseDatabase() } throws IllegalStateException()
        manager.start()
        assertThat(manager.erase(false)).isEqualTo(Stage.LOCAL_FAILED)
        assertThat(settings.token).isEqualTo("")
        assertThat(reopen().pending).isEqualTo(true)
        events.clear()
        everySuspend { database.eraseDatabase() } calls { events += "database" }
        assertThat(reopen().erase(false)).isNull()
        assertThat(events.toList()).isEqualTo(listOf("stop") + local)
    }

    @Test
    fun noSubscriptionOrTokenNeedsNoRemoteCredentials() = runTest {
        settings.token = ""
        every { tools.supportsFirebaseDeletion } returns false
        everySuspend { tools.deleteWebPush() } returns Unit
        everySuspend { tools.deleteRelay() } returns Unit
        everySuspend { tools.deleteMessagingToken() } returns Unit
        everySuspend { tools.deleteInstallation() } returns Unit
        everySuspend { tools.discardReports() } returns Unit
        assertThat(manager.initial().android).isEqualTo(false)
        manager.start()
        assertThat(manager.erase(false)).isNull()
        assertThat(events.toList()).isEqualTo(listOf("stop") + local)
    }

    @Test
    fun opensOnlyCurrentServerAndExplicitPublicDestinations() = runTest {
        settings.domainNormalized = "https://social.example:8443/"
        everySuspend { tools.openUrlAndAwaitResult(any()) } calls { (url: String) -> events += url }
        assertThat(manager.initial().server).isEqualTo("social.example:8443")
        val links = mapOf(
            Action.CONFIRM to "https://social.example:8443/settings/delete",
            Action.ACCOUNT_SETTINGS to "https://social.example:8443/auth/edit",
            Action.POLICY to "https://sedsoftware.com/docs/tackle-policy.html",
            Action.DELETION to "https://sedsoftware.com/docs/account-deletion.html",
            Action.CHILD_SAFETY to "https://sedsoftware.com/docs/child-safety-standards.html",
            Action.CONTACT to "mailto:info@sedsoftware.com",
            Action.REPORT to "mailto:info@sedsoftware.com?subject=Tackle%20child%20safety%20concern",
        )
        links.keys.forEach { assertThat(manager.open(it)).isEqualTo(Stage.IDLE) }
        assertThat(events.toList()).isEqualTo(links.values.toList())
        assertThat(settings.token).isEqualTo("first")
    }

    @Test
    fun unsafeOriginsNeverReachTheBrowser() = runTest {
        everySuspend { tools.openUrlAndAwaitResult(any()) } calls { (url: String) -> events += url }
        val rejected = listOf(
            "", "http://host", "https://user:pass@host", "https://host/path", "https://host?token=secret",
            "https://host#fragment", "https://host:0", "https://host:65536", "https://host%2Fevil", "https://host\\evil",
        )
        rejected.forEach {
            settings.domainNormalized = it
            assertThat(manager.initial().server).isEqualTo("")
            assertThat(manager.open(Action.CONFIRM)).isEqualTo(Stage.LINK_FAILED)
            assertThat(manager.open(Action.ACCOUNT_SETTINGS)).isEqualTo(Stage.LINK_FAILED)
        }
        assertThat(events.isEmpty()).isEqualTo(true)
    }

    @Test
    fun unavailableApplicationsOfferTheCorrectFallback() = runTest {
        everySuspend { tools.openUrlAndAwaitResult(any()) } throws IllegalStateException()
        assertThat(manager.open(Action.REPORT)).isEqualTo(Stage.MAIL_FAILED)
        assertThat(manager.open(Action.CONTACT)).isEqualTo(Stage.MAIL_FAILED)
        assertThat(manager.open(Action.POLICY)).isEqualTo(Stage.LINK_FAILED)
        assertThat(manager.open(Action.CONFIRM)).isEqualTo(Stage.LINK_FAILED)
    }
}
