package com.sedsoftware.tackle.root.integration

import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.domain.model.QuoteTarget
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
import com.sedsoftware.tackle.domain.model.AccountPage
import com.sedsoftware.tackle.domain.model.ReplyTarget
import com.sedsoftware.tackle.domain.model.ScheduledStatus
import com.sedsoftware.tackle.domain.model.ScheduledStatusPage
import com.sedsoftware.tackle.domain.model.ScheduledStatusParams
import com.sedsoftware.tackle.domain.model.StatusContext
import com.sedsoftware.tackle.domain.model.StatusEdit
import com.sedsoftware.tackle.domain.model.StatusSource
import com.sedsoftware.tackle.domain.model.StatusUpdate
import com.sedsoftware.tackle.editor.integration.EditComponentDefault
import com.sedsoftware.tackle.root.gateway.EditComponentApi
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.editor.EditorComponent
import com.sedsoftware.tackle.main.MainComponent
import com.sedsoftware.tackle.root.HistoryComponent
import com.sedsoftware.tackle.root.ReactionsComponent
import com.sedsoftware.tackle.root.RootComponent
import com.sedsoftware.tackle.root.gateway.ScheduledComponentApi
import com.sedsoftware.tackle.root.gateway.ThreadComponentApi
import com.sedsoftware.tackle.scheduled.integration.ScheduledComponentDefault
import com.sedsoftware.tackle.thread.integration.ThreadComponentDefault
import com.sedsoftware.tackle.utils.test.ComponentTest
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.every
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verify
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
    private lateinit var threadOutput: (ComponentOutput) -> Unit
    private var editorQuote: QuoteTarget? = null
    private var editorReply: ReplyTarget? = null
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

    @OptIn(com.arkivanov.decompose.ExperimentalDecomposeApi::class)
    @Test
    fun publicationReturnsToLoadedThreadWithNewReply() {
        val parent = ReplyFixtures.status.copy(id = "42")
        val answer = parent.copy(id = "43", inReplyToId = parent.id)
        everySuspend { authorized.getStatus(parent.id) } returns parent
        everySuspend { authorized.getStatusContext(parent.id) } returns StatusContext(emptyList(), emptyList())
        mainOutput(ComponentOutput.SingleStatus.ThreadRequested(parent.id))
        val thread = component.childStack.active.instance as RootComponent.Child.Thread
        val target = ReplyTarget(parent.id, parent.account.acct, listOf(parent.account.acct), parent.visibility)
        threadOutput(ComponentOutput.SingleStatus.ReplyCalled(target))
        editorOutput(ComponentOutput.StatusEditor.StatusPublished(answer))
        assertThat(component.childStack.active.instance).isEqualTo(thread)
        assertThat(thread.component.items.value.items).isEqualTo(listOf(parent, answer))
    }

    @OptIn(com.arkivanov.decompose.ExperimentalDecomposeApi::class)
    @Test
    fun replyInNestedThreadAlsoUpdatesOuterDiscussion() {
        val outer = ReplyFixtures.status.copy(id = "41")
        val parent = outer.copy(id = "42", inReplyToId = outer.id)
        val answer = outer.copy(id = "43", inReplyToId = parent.id)
        everySuspend { authorized.getStatus(outer.id) } returns outer
        everySuspend { authorized.getStatusContext(outer.id) } returns StatusContext(emptyList(), listOf(parent))
        everySuspend { authorized.getStatus(parent.id) } returns parent
        everySuspend { authorized.getStatusContext(parent.id) } returns StatusContext(listOf(outer), emptyList())
        mainOutput(ComponentOutput.SingleStatus.ThreadRequested(outer.id))
        threadOutput(ComponentOutput.SingleStatus.ThreadRequested(parent.id))
        val target = ReplyTarget(parent.id, parent.account.acct, listOf(parent.account.acct), parent.visibility)
        threadOutput(ComponentOutput.SingleStatus.ReplyCalled(target))
        editorOutput(ComponentOutput.StatusEditor.StatusPublished(answer))
        val nested = (component.childStack.active.instance as RootComponent.Child.Thread).component
        assertThat(nested.items.value.items).isEqualTo(listOf(outer, parent, answer))
        nested.onBack()
        val original = (component.childStack.active.instance as RootComponent.Child.Thread).component
        assertThat(original.model.value.statusId).isEqualTo(outer.id)
        assertThat(original.items.value.items).isEqualTo(listOf(outer, parent, answer))
    }

    @Test
    fun quoteEditorAndListReturnToOrigin() {
        val main = component.childStack.active.instance
        val post = ReplyFixtures.status.copy(id = "42")
        val target = QuoteTarget(post.id, post.account.acct, StatusVisibility.PUBLIC, false)
        mainOutput(ComponentOutput.SingleStatus.QuoteCalled(target))
        assertThat(editorQuote).isEqualTo(target)
        editorOutput(ComponentOutput.StatusEditor.BackButtonClicked)
        assertThat(component.childStack.active.instance).isEqualTo(main)
        val quoting = post.copy(id = "43")
        everySuspend { authorized.getStatus(post.id) } returns post
        everySuspend { authorized.getQuotes(post.id, null) } returns StatusPage(listOf(quoting), null)
        mainOutput(ComponentOutput.SingleStatus.QuotesRequested(post.id))
        val list = (component.childStack.active.instance as RootComponent.Child.Quotes).component
        assertThat(list.model.value.statuses).isEqualTo(listOf(quoting))
        list.onBack()
        assertThat(component.childStack.active.instance).isEqualTo(main)
    }

    @Test
    fun replyFromTimelineOpensPublishedBranchAndBackReturnsToMain() {
        val main = component.childStack.active.instance
        val parent = ReplyFixtures.status.copy(id = "42")
        val answer = parent.copy(id = "43", inReplyToId = parent.id)
        everySuspend { authorized.getStatus(answer.id) } returns answer
        everySuspend { authorized.getStatusContext(answer.id) } returns StatusContext(listOf(parent), emptyList())
        val target = ReplyTarget(parent.id, parent.account.acct, listOf(parent.account.acct), parent.visibility)
        mainOutput(ComponentOutput.SingleStatus.ReplyCalled(target))
        editorOutput(ComponentOutput.StatusEditor.StatusPublished(answer))
        val thread = (component.childStack.active.instance as RootComponent.Child.Thread).component
        assertThat(thread.model.value.statusId).isEqualTo(answer.id)
        assertThat(thread.model.value.focusIndex).isEqualTo(1)
        thread.onBack()
        assertThat(component.childStack.active.instance).isEqualTo(main)
    }

    @Test
    fun replyFromThreadPreservesTargetAndBackClearsItForANewPost() {
        everySuspend { authorized.getStatus("42") } throws TackleException.RemoteServerException(null, 404, null)
        mainOutput(ComponentOutput.SingleStatus.ThreadRequested("42"))
        val thread = component.childStack.active.instance as RootComponent.Child.Thread
        val target = ReplyTarget("42", "jo", listOf("jo", "alex@remote.org"), StatusVisibility.DIRECT)
        repeat(2) { threadOutput(ComponentOutput.SingleStatus.ReplyCalled(target)) }
        assertThat(component.childStack.active.instance).hasClass(RootComponent.Child.Editor::class)
        assertThat(editorReply).isEqualTo(target)
        editorOutput(ComponentOutput.StatusEditor.BackButtonClicked)
        assertThat(component.childStack.active.instance).isEqualTo(thread)
        thread.component.onBack()
        mainOutput(ComponentOutput.HomeTab.EditorRequested)
        assertThat(editorReply).isNull()
    }

    @Test
    fun deletingReplyFromThreadRemovesItFromRetainedMain() {
        val main = (component.childStack.active.instance as RootComponent.Child.Main).component
        every { main.removeStatus("43") } returns Unit
        everySuspend { authorized.getStatus("42") } throws TackleException.RemoteServerException(null, 404, null)
        mainOutput(ComponentOutput.SingleStatus.ThreadRequested("42"))
        threadOutput(ComponentOutput.SingleStatus.Deleted("43"))
        verify(exactly(1)) { main.removeStatus("43") }
    }

    @Test
    fun missingPostOpensOneThreadAndBackRestoresTheSameMain() = runTest {
        everySuspend { authorized.getStatus("42") } throws TackleException.RemoteServerException(null, 404, null)
        val main = component.childStack.active.instance
        repeat(2) { mainOutput(ComponentOutput.SingleStatus.ThreadRequested("42")) }
        val thread = (component.childStack.active.instance as RootComponent.Child.Thread).component
        assertThat(thread.model.value.statusId).isEqualTo("42")
        assertThat(thread.model.value.unavailable).isEqualTo(true)
        verifySuspend(exactly(1)) { authorized.getStatus("42") }
        thread.onBack()
        assertThat(component.childStack.active.instance).isEqualTo(main)
    }

    @OptIn(com.arkivanov.decompose.ExperimentalDecomposeApi::class)
    @Test
    fun editingFromThreadKeepsRejectedDraftAndAppliesSuccessfulResponseToBothParents() = runTest {
        val main = (component.childStack.active.instance as RootComponent.Child.Main).component
        val post = ReplyFixtures.status
        settings.ownId = post.account.id
        everySuspend { authorized.getStatus(post.id) } returns post
        everySuspend { authorized.getStatusContext(post.id) } returns StatusContext(emptyList(), emptyList())
        everySuspend { authorized.getStatusSource(post.id) } throws TackleException.RemoteServerException(null, 503, null)
        mainOutput(ComponentOutput.SingleStatus.ThreadRequested(post.id))
        val thread = component.childStack.active.instance as RootComponent.Child.Thread
        repeat(2) { threadOutput(ComponentOutput.SingleStatus.EditRequested(post)) }
        val edit = (component.childStack.active.instance as RootComponent.Child.Edit).component
        assertThat(edit.model.value.loadFailed).isEqualTo(true)
        everySuspend { authorized.getStatusSource(post.id) } returns StatusSource(post.id, "@jo original", "Warning")
        edit.onRetry()
        assertThat(edit.model.value.text).isEqualTo("@jo original")
        assertThat(edit.model.value.spoilerText).isEqualTo("Warning")
        assertThat(edit.model.value.canSave).isEqualTo(false)
        edit.onTextChanged("New text")
        edit.onSpoilerChanged("")
        edit.onSensitiveChanged(true)
        val update = StatusUpdate("New text", "", true, emptyList(), language = post.language)
        everySuspend { authorized.updateStatus(post.id, update) } throws TackleException.RemoteServerException(null, 422, null)
        edit.onSave()
        assertThat(edit.model.value.saveFailed).isEqualTo(true)
        assertThat(edit.model.value.text).isEqualTo("New text")
        assertThat(edit.model.value.canSave).isEqualTo(true)
        val saved = post.copy(content = "<p>New text</p>", contentAsPlainText = "New text", sensitive = true)
        every { main.updateStatus(saved) } returns Unit
        everySuspend { authorized.updateStatus(post.id, update) } returns saved
        edit.onSave()
        assertThat(component.childStack.active.instance).isEqualTo(thread)
        assertThat(thread.component.items.value.items).isEqualTo(listOf(saved))
        verify(exactly(1)) { main.updateStatus(saved) }
        verifySuspend(exactly(2)) { authorized.updateStatus(post.id, update) }
    }

    @Test
    fun favouritesKeepRowsOnAppendFailureAndStopAtRepeatedCursor() = runTest {
        val main = component.childStack.active.instance
        val first = ReplyFixtures.status.account
        val second = first.copy(id = "009", acct = "second")
        everySuspend { authorized.getFavouritedBy("42", null) } returns AccountPage(listOf(first), "007")
        everySuspend { authorized.getFavouritedBy("42", "007") } throws TackleException.RemoteServerException(null, 503, null)
        mainOutput(ComponentOutput.SingleStatus.ReactionsRequested("42", reblogs = false))
        val list = (component.childStack.active.instance as RootComponent.Child.Reactions).component
        val initial = ReactionsComponent.Model(accounts = listOf(first), loading = false, hasMore = true)
        assertThat(list.model.value).isEqualTo(initial)
        list.onLoadMore()
        assertThat(list.model.value).isEqualTo(initial.copy(failed = true))
        list.onLoadMore()
        everySuspend { authorized.getFavouritedBy("42", "007") } returns AccountPage(listOf(first, second), "007")
        list.onRetry()
        list.onLoadMore()
        assertThat(list.model.value).isEqualTo(initial.copy(accounts = listOf(first, second), hasMore = false))
        verifySuspend(exactly(2)) { authorized.getFavouritedBy("42", "007") }
        list.onBack()
        assertThat(component.childStack.active.instance).isEqualTo(main)
    }

    @Test
    fun boostsRetryOpensOnlyListedProfileAndBackKeepsAccounts() = runTest {
        val account = ReplyFixtures.status.account.copy(note = "<p>Books &amp; music</p>")
        everySuspend { authorized.getRebloggedBy("42", null) } throws TackleException.RemoteServerException(null, 503, null)
        mainOutput(ComponentOutput.SingleStatus.ReactionsRequested("42", reblogs = true))
        val list = component.childStack.active.instance as RootComponent.Child.Reactions
        assertThat(list.component.model.value).isEqualTo(ReactionsComponent.Model(reblogs = true, loading = false, failed = true))
        everySuspend { authorized.getRebloggedBy("42", null) } returns AccountPage(listOf(account), null)
        list.component.onRetry()
        list.component.onAccountClick("unknown")
        assertThat(component.childStack.active.instance).isEqualTo(list)
        everySuspend { authorized.getAccount(account.id) } throws TackleException.RemoteServerException(null, 503, null)
        repeat(2) { list.component.onAccountClick(account.id) }
        val profile = (component.childStack.active.instance as RootComponent.Child.AccountProfile).component
        assertThat(profile.model.value.failed).isEqualTo(true)
        everySuspend { authorized.getAccount(account.id) } returns account
        profile.onRetry()
        assertThat(profile.model.value.account).isEqualTo(account)
        assertThat(profile.model.value.bio).isEqualTo("Books & music")
        profile.onBack()
        assertThat(component.childStack.active.instance).isEqualTo(list)
        assertThat(list.component.model.value.accounts).isEqualTo(listOf(account))
        verifySuspend(exactly(2)) { authorized.getRebloggedBy("42", null) }
        verifySuspend(exactly(2)) { authorized.getAccount(account.id) }
    }

    @Test
    fun unauthorizedReactionRequestClearsSession() = runTest {
        everySuspend { authorized.getFavouritedBy("42", null) } throws TackleException.RemoteServerException(null, 401, null)
        mainOutput(ComponentOutput.SingleStatus.ReactionsRequested("42", reblogs = false))
        assertSignedOut()
        verifySuspend(exactly(1)) { authorized.getFavouritedBy("42", null) }
    }

    @Test
    fun historyRetriesSamePostAndDismissesWithoutLosingThread() = runTest {
        val post = ReplyFixtures.status.copy(id = "42")
        everySuspend { authorized.getStatus(post.id) } returns post
        everySuspend { authorized.getStatusContext(post.id) } returns StatusContext(emptyList(), emptyList())
        everySuspend { authorized.getStatusHistory(post.id) } throws TackleException.RemoteServerException(null, 503, null)
        mainOutput(ComponentOutput.SingleStatus.ThreadRequested(post.id))
        val thread = component.childStack.active.instance
        threadOutput(ComponentOutput.SingleStatus.HistoryRequested(post.id))
        val history = requireNotNull(component.historyDialog.value.child).instance
        assertThat(history.model.value).isEqualTo(HistoryComponent.Model(loading = false, failed = true))

        // Server chronology survives the local clock moving back at the end of daylight saving time.
        val original = StatusEdit(LocalDateTime(2026, 10, 25, 2, 55), "02:55", "<p>First</p>", "First")
        val latest = StatusEdit(LocalDateTime(2026, 10, 25, 2, 5), "02:05", "<p>Last</p>", "Last")
        everySuspend { authorized.getStatusHistory(post.id) } returns listOf(original, latest)
        history.onRetry()
        assertThat(history.model.value).isEqualTo(HistoryComponent.Model(edits = listOf(latest, original), loading = false))
        verifySuspend(exactly(2)) { authorized.getStatusHistory(post.id) }
        history.onDismiss()
        assertThat(component.historyDialog.value.child).isNull()
        assertThat(component.childStack.active.instance).isEqualTo(thread)
    }

    @Test
    fun emptyHistoryIsDistinctFromFailure() = runTest {
        everySuspend { authorized.getStatusHistory("42") } returns emptyList()
        mainOutput(ComponentOutput.SingleStatus.HistoryRequested("42"))
        val history = requireNotNull(component.historyDialog.value.child).instance
        assertThat(history.model.value).isEqualTo(HistoryComponent.Model(loading = false))
        history.onRetry()
        verifySuspend(exactly(1)) { authorized.getStatusHistory("42") }
    }

    @Test
    fun unauthorizedHistoryRequestClearsSessionAndClosesHistory() = runTest {
        everySuspend { authorized.getStatusHistory("42") } throws TackleException.RemoteServerException(null, 401, null)
        mainOutput(ComponentOutput.SingleStatus.HistoryRequested("42"))
        assertSignedOut()
        verifySuspend(exactly(1)) { authorized.getStatusHistory("42") }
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
        assertThat(component.historyDialog.value.child).isNull()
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
        actions = StatusDependencies(authorized, { settings.ownId }) { context, id, output ->
            val api = EditComponentApi(authorized, settings, mock())
            EditComponentDefault(context, DefaultStoreFactory(), api, id, testDispatchers, output)
        },
        authComponent = { _, output -> authOutput = output; mock<AuthComponent>() },
        mainComponent = { _, output -> mainOutput = output; mock<MainComponent>() },
        editorComponent = { _, reply, quote, output ->
            editorQuote = quote
            editorReply = reply
            editorOutput = output
            mock<EditorComponent>()
        },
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
        threadComponent = { context, id, back, output ->
            threadOutput = output
            ThreadComponentDefault(
                componentContext = context,
                storeFactory = DefaultStoreFactory(),
                api = mock(),
                settings = mock(),
                tools = mock(),
                dispatchers = testDispatchers,
                output = output,
                onBackClicked = back,
                statusId = id,
                gateway = ThreadComponentApi(authorized),
            )
        },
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
