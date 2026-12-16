package com.sedsoftware.tackle.root.integration

import assertk.assertThat
import assertk.assertions.hasClass
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.decompose.router.stack.active
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.auth.AuthComponent
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.OAuthApi
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.model.ScheduledStatus
import com.sedsoftware.tackle.domain.model.ScheduledStatusPage
import com.sedsoftware.tackle.domain.model.ScheduledStatusParams
import com.sedsoftware.tackle.editor.EditorComponent
import com.sedsoftware.tackle.main.MainComponent
import com.sedsoftware.tackle.root.RootComponent
import com.sedsoftware.tackle.root.gateway.ScheduledComponentApi
import com.sedsoftware.tackle.scheduled.integration.ScheduledComponentDefault
import com.sedsoftware.tackle.utils.test.ComponentTest
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

class RootSessionTest : ComponentTest<RootComponent>() {
    private val settings = SessionSettings()
    private val authorized = mock<AuthorizedApi>()
    private val oauth = mock<OAuthApi>()
    private lateinit var authOutput: (ComponentOutput) -> Unit
    private lateinit var mainOutput: (ComponentOutput) -> Unit
    private lateinit var editorOutput: (ComponentOutput) -> Unit

    @BeforeTest
    fun signIn() {
        everySuspend { authorized.getScheduledStatuses(null) } returns ScheduledStatusPage(emptyList(), null)
        setUp()
        authOutput(ComponentOutput.Auth.AuthFlowCompleted)
    }

    @AfterTest
    fun close() {
        lifecycle.destroy()
        tearDown()
    }

    @Test
    fun homeOpensOneQueueAndBackReturnsToMain() {
        val main = component.childStack.active.instance
        repeat(2) { mainOutput(ComponentOutput.HomeTab.ScheduledStatusesRequested) }
        val queue = component.childStack.active.instance as RootComponent.Child.Scheduled
        assertThat(queue.component.model.value.items).isEqualTo(emptyList())
        queue.component.onBack()
        assertThat(component.childStack.active.instance).isEqualTo(main)
    }

    @Test
    fun schedulingReplacesEditorWithQueueEvenBeforeServerListsThePost() {
        val status = ScheduledStatus("42", LocalDateTime(2027, 1, 2, 12, 0), ScheduledStatusParams("Hello"))
        mainOutput(ComponentOutput.HomeTab.EditorRequested)
        editorOutput(ComponentOutput.StatusEditor.ScheduledStatusPublished(status))
        val queue = component.childStack.active.instance as RootComponent.Child.Scheduled
        assertThat(queue.component.model.value.items).isEqualTo(listOf(status))
        queue.component.onBack()
        assertThat(component.childStack.active.instance).hasClass(RootComponent.Child.Main::class)
        mainOutput(ComponentOutput.HomeTab.ScheduledStatusesRequested)
        val reopened = component.childStack.active.instance as RootComponent.Child.Scheduled
        assertThat(reopened.component.model.value.items).isEqualTo(emptyList())
    }

    @Test
    fun cancelFromDetailsReloadsTheQueueWithoutLeavingHomeStack() = runTest {
        val status = ScheduledStatus("42", LocalDateTime(2027, 1, 2, 12, 0), ScheduledStatusParams("Hello"))
        everySuspend { authorized.getScheduledStatuses(null) } returns ScheduledStatusPage(listOf(status), null)
        everySuspend { authorized.getScheduledStatus("42") } returns status
        everySuspend { authorized.deleteScheduledStatus("42") } returns Unit
        mainOutput(ComponentOutput.HomeTab.ScheduledStatusesRequested)
        val queue = (component.childStack.active.instance as RootComponent.Child.Scheduled).component
        queue.onOpen("42")
        val details = requireNotNull(queue.details.value.child).instance
        assertThat(details.model.value.status).isEqualTo(status)
        everySuspend { authorized.getScheduledStatuses(null) } returns ScheduledStatusPage(emptyList(), null)
        details.onDelete()
        assertThat(queue.details.value.child).isNull()
        assertThat(queue.model.value.items).isEqualTo(emptyList())
        verifySuspend(exactly(1)) { authorized.deleteScheduledStatus("42") }
        queue.onBack()
        assertThat(component.childStack.active.instance).hasClass(RootComponent.Child.Main::class)
    }

    @Test
    fun rescheduleSendsUtcAndShowsFreshServerQueue() = runTest {
        val original = ScheduledStatus("42", LocalDateTime(2090, 1, 1, 12, 0), ScheduledStatusParams("Hello"))
        val changed = original.copy(scheduledAt = LocalDateTime(2090, 1, 2, 14, 30))
        val utc = changed.scheduledAt.toInstant(TimeZone.currentSystemDefault()).toString()
        everySuspend { authorized.getScheduledStatuses(null) } returns ScheduledStatusPage(listOf(original), null)
        everySuspend { authorized.getScheduledStatus("42") } returns original
        everySuspend { authorized.updateScheduledStatus("42", utc) } returns changed
        mainOutput(ComponentOutput.HomeTab.ScheduledStatusesRequested)
        val queue = (component.childStack.active.instance as RootComponent.Child.Scheduled).component
        queue.onOpen("42")
        val fresh = listOf(changed, original.copy(id = "43"))
        everySuspend { authorized.getScheduledStatuses(null) } returns ScheduledStatusPage(fresh, null)
        val details = requireNotNull(queue.details.value.child).instance
        details.onReschedule(Instant.parse("2090-01-02T00:00:00Z").toEpochMilliseconds(), 14, 30)
        assertThat(queue.details.value.child).isNull()
        assertThat(queue.model.value.items).isEqualTo(fresh)
        verifySuspend(exactly(1)) { authorized.updateScheduledStatus("42", utc) }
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
        scheduledComponent = { context, initial, back, output ->
            ScheduledComponentDefault(
                componentContext = context,
                storeFactory = DefaultStoreFactory(),
                api = ScheduledComponentApi(authorized),
                onBack = back,
                output = output,
                dispatchers = testDispatchers,
                initialStatus = initial,
            )
        },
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
