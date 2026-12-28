package com.sedsoftware.tackle.root.integration

import com.arkivanov.decompose.router.items.setActiveItems
import com.arkivanov.decompose.router.items.Items
import com.sedsoftware.tackle.editor.integration.EditorComponentPreview
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.essenty.statekeeper.StateKeeperDispatcher
import com.sedsoftware.tackle.domain.model.QuoteApproval
import com.sedsoftware.tackle.domain.model.AlternateText
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.main.integration.StatusComponentDefault
import com.sedsoftware.tackle.domain.model.AccountReport
import com.sedsoftware.tackle.domain.model.Announcement
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.FeaturedTag
import com.sedsoftware.tackle.domain.model.Filter
import com.sedsoftware.tackle.domain.model.SafetyRelationship
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.profile.safety.FiltersComponent
import com.sedsoftware.tackle.profile.safety.ModerationComponent
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.domain.model.QuoteTarget
import assertk.assertThat
import assertk.assertions.hasClass
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.backhandler.BackDispatcher
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import kotlinx.coroutines.CompletableDeferred
import com.arkivanov.decompose.childContext
import com.arkivanov.decompose.router.stack.active
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.pause
import com.arkivanov.essenty.lifecycle.resume
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.auth.AuthComponent
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.OAuthApi
import com.sedsoftware.tackle.domain.api.SessionRevisionSource
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.api.TacklePlatformTools
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.profile.preferences.integration.PreferencesComponentDefault
import com.sedsoftware.tackle.root.gateway.PreferencesAdapter
import com.sedsoftware.tackle.domain.model.AccountPage
import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.domain.model.Relationship
import com.sedsoftware.tackle.domain.model.ReplyTarget
import com.sedsoftware.tackle.domain.model.ScheduledStatus
import com.sedsoftware.tackle.domain.model.ScheduledStatusPage
import com.sedsoftware.tackle.domain.model.ScheduledStatusParams
import com.sedsoftware.tackle.domain.model.Search
import com.sedsoftware.tackle.domain.model.SearchRequestBundle
import com.sedsoftware.tackle.domain.api.PostRequest
import com.sedsoftware.tackle.domain.api.TackleDatabase
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.StatusContext
import com.sedsoftware.tackle.domain.model.StatusEdit
import com.sedsoftware.tackle.domain.model.StatusSource
import com.sedsoftware.tackle.domain.model.StatusUpdate
import com.sedsoftware.tackle.editor.integration.EditComponentDefault
import com.sedsoftware.tackle.root.gateway.EditComponentApi
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.domain.model.type.ProfileSection
import com.sedsoftware.tackle.domain.model.type.Timeline
import com.sedsoftware.tackle.editor.EditComponent
import com.sedsoftware.tackle.editor.EditorComponent
import com.sedsoftware.tackle.main.MainComponent
import com.sedsoftware.tackle.main.integration.MainComponentPreview
import com.sedsoftware.tackle.profile.ProfileEditorComponent
import com.sedsoftware.tackle.profile.integration.ProfileTabComponentPreview
import com.sedsoftware.tackle.root.WindowClose
import com.sedsoftware.tackle.main.model.StatusContextAction
import com.sedsoftware.tackle.main.StatusComponentGateways
import com.sedsoftware.tackle.main.gateway.StatusComponentApi
import com.sedsoftware.tackle.root.HistoryComponent
import com.sedsoftware.tackle.root.ReactionsComponent
import com.sedsoftware.tackle.root.RootComponent
import com.sedsoftware.tackle.root.gateway.ScheduledComponentApi
import com.sedsoftware.tackle.root.gateway.editor.EditorTabComponentSettings
import com.sedsoftware.tackle.root.gateway.ThreadComponentApi
import com.sedsoftware.tackle.scheduled.ScheduledDetailsComponent.Panel
import com.sedsoftware.tackle.scheduled.integration.ScheduledComponentDefault
import com.sedsoftware.tackle.statuslist.integration.StatusListComponentDefault
import com.sedsoftware.tackle.thread.integration.ThreadComponentDefault
import com.sedsoftware.tackle.utils.test.ComponentTest
import dev.mokkery.answering.calls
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

class AccountPollsTest {
    @Test
    fun pollsAreSharedOnlyWithinOneAuthenticatedSession() {
        val settings = SessionSettings()
        val sessions = AccountPosts(settings)
        val first = sessions()
        assertThat(sessions() === first).isEqualTo(true)
        settings.ownId = "another"
        val second = sessions()
        settings.token = "another-session"
        val third = sessions()
        settings.domainNormalized = "https://other.example"
        val fourth = sessions()
        val endSession = sessions.onLogout { assertThat(it === settings).isEqualTo(true) }
        endSession(settings)
        val replacement = sessions()
        assertThat(setOf(first, second, third, fourth, replacement).size).isEqualTo(5)
        assertThat(fourth.isCurrent()).isEqualTo(false)
        assertThat(replacement.isCurrent()).isEqualTo(true)
    }
}

internal abstract class RootSessionFixture : ComponentTest<RootComponent>() {
    protected val settings = SessionSettings()
    protected val revision = MutableStateFlow(0L)
    private val identity = object : TackleSettings by settings, SessionRevisionSource {
        override val sessionRevision = revision
    }
    protected var host = lifecycle
    protected var systemBack = BackDispatcher()
    protected var stateKeeper = StateKeeperDispatcher()

    protected val sessions = mutableListOf<String>()
    protected val confirmedPosts = mutableListOf<RootComponent.Child>()
    protected val authorized = mock<AuthorizedApi>()
    protected val oauth = mock<OAuthApi>()
    protected val tools = mock<TacklePlatformTools>()
    protected val cleanupDatabase = mock<TackleDatabase>()
    protected val rootDispatchers = testDispatchers.withPausedSessionClock()
    protected lateinit var authOutput: (ComponentOutput) -> Unit
    protected lateinit var mainOutput: (ComponentOutput) -> Unit
    protected lateinit var threadOutput: (ComponentOutput) -> Unit
    protected var editorQuote: QuoteTarget? = null
    protected var editorReply: ReplyTarget? = null
    protected lateinit var editorOutput: (ComponentOutput) -> Unit

    @BeforeTest
    fun signIn() {
        stubSession(authorized)
        setUp()
        authOutput(ComponentOutput.Auth.AuthFlowCompleted)
    }

    @AfterTest
    fun close() {
        host.destroy()
        tearDown()
    }

    override fun createComponent(): RootComponent = RootComponentDefault(
        componentContext = DefaultComponentContext(host, backHandler = systemBack, stateKeeper = stateKeeper),
        dispatchers = rootDispatchers,
        privacy = PrivacyManager(identity, oauth, cleanupDatabase, tools),
        session = testSession(identity, oauth, sessions),
        onPostConfirmed = { confirmedPosts.add(component.childStack.active.instance) },
        actions = StatusDependencies(DefaultStoreFactory(), authorized, { settings.ownId }, mock(), mock()) { context, id, output ->
            val limits = Instance.Config.Statuses(maxCharacters = 64)
            val instance = Instance(domain = settings.domainShort, config = Instance.Config(statuses = limits))
            val database = mock<TackleDatabase> {
                everySuspend { getCachedInstanceInfo() } returns flowOf(instance)
            }
            val api = EditComponentApi(authorized, settings, database)
            EditComponentDefault(context, DefaultStoreFactory(), api, id, testDispatchers, output)
        },
        authComponent = { _, output -> authOutput = output; mock<AuthComponent>() },
        mainComponent = { context, output ->
            mainOutput = output
            testMain(context, settings, authorized, tools, testDispatchers, output)
        },
        editorComponent = { _, reply, quote, _, output ->
            editorQuote = quote
            editorReply = reply
            editorOutput = output
            mock<EditorComponent> { every { onBackButtonClick() } calls { output(ComponentOutput.StatusEditor.BackButtonClicked) } }
        },
        mediaComponent = { _, _, _, _, _ -> error("Unexpected media") },
        scheduledComponent = { context, initial, back, output ->
            ScheduledComponentDefault(
                context, DefaultStoreFactory(), ScheduledComponentApi(authorized, EditorTabComponentSettings(settings)),
                back, output, testDispatchers, initial,
            )
        },
        timelineComponent = { context, timeline, back, output ->
            testTimeline(context, authorized, settings, testDispatchers, timeline, back, output)
        },
        threadComponent = { context, id, back, output ->
            threadOutput = output
            ThreadComponentDefault(
                componentContext = context,
                storeFactory = DefaultStoreFactory(),
                api = mock(),
                settings = mock<StatusComponentGateways.Settings> { every { ownUserId } returns settings.ownId },
                tools = mock<StatusComponentGateways.Tools> { every { getCurrentLocale() } returns AppLocale("English", "en") },
                dispatchers = testDispatchers,
                output = output,
                onBackClicked = back,
                statusId = id,
                gateway = ThreadComponentApi(authorized),
            )
        },
    )
}

internal class RootSessionTest : RootSessionFixture() {
    private fun ownPost() = ReplyFixtures.status.copy(
        account = ReplyFixtures.status.account.copy(id = settings.ownId),
        editedAt = null,
    )

    @Test
    fun publicationFeedbackRunsOnceBeforePopAndNeverReplaysFromAPreviousEditor() {
        mainOutput(ComponentOutput.HomeTab.EditorRequested)
        val first = component.childStack.active.instance as RootComponent.Child.Editor
        val previous = editorOutput
        val published = ComponentOutput.StatusEditor.StatusPublished(ownPost())
        previous(ComponentOutput.Common.ErrorCaught(TackleException.RemoteServerException(null, 422, null)))
        assertThat(confirmedPosts.size).isEqualTo(0)
        previous(published)
        assertThat(component.childStack.active.instance).hasClass(RootComponent.Child.Main::class)
        mainOutput(ComponentOutput.HomeTab.EditorRequested)
        val second = component.childStack.active.instance as RootComponent.Child.Editor
        previous(published)
        assertThat(confirmedPosts).isEqualTo(listOf(first))
        editorOutput(ComponentOutput.StatusEditor.StatusPublished(ownPost().copy(id = "another")))
        assertThat(confirmedPosts).isEqualTo(listOf(first, second))
    }

    @Test
    fun directUnknownEditedForeignAndReplyResultsDoNotTriggerPublicationFeedback() {
        val post = ownPost()
        listOf(
            post.copy(visibility = StatusVisibility.DIRECT),
            post.copy(visibility = StatusVisibility.UNKNOWN),
            post.copy(editedAt = post.createdAt),
            post.copy(account = post.account.copy(id = "different")),
            post.copy(inReplyToId = "parent"),
            post.copy(id = ""),
        ).forEach {
            mainOutput(ComponentOutput.HomeTab.EditorRequested)
            editorOutput(ComponentOutput.StatusEditor.StatusPublished(it))
        }
        val quote = QuoteTarget("42", "alex@other.example", StatusVisibility.PUBLIC, false)
        mainOutput(ComponentOutput.SingleStatus.QuoteCalled(quote))
        editorOutput(ComponentOutput.StatusEditor.StatusPublished(post))
        assertThat(confirmedPosts.size).isEqualTo(0)
    }

    @Test
    fun publicationFeedbackSkipsBackgroundOrReplacedSession() {
        mainOutput(ComponentOutput.HomeTab.EditorRequested)
        host.pause()
        editorOutput(ComponentOutput.StatusEditor.StatusPublished(ownPost()))
        host.resume()
        mainOutput(ComponentOutput.HomeTab.EditorRequested)
        revision.value++
        editorOutput(ComponentOutput.StatusEditor.StatusPublished(ownPost().copy(id = "late")))
        assertThat(confirmedPosts.size).isEqualTo(0)
    }

    @Test
    fun windowCloseProtectsProfileUnderPreferencesWithoutPoppingTheRoute() =
        checkWindowClose(component, mainOutput)

    @Test
    fun instanceCannotRetryAnAnnouncementWriteWithAnotherToken() =
        component.checkInstanceRetry(authorized, mainOutput, settings)

    @Test
    fun openingEditorWaitsForPostingDefaults() = component.checkDelayedPreferences(authorized, mainOutput, settings)

    @Test
    fun cacheClearingKeepsSessionAndPreferencesAndRefreshHandlesUnauthorized() =
        component.checkPreferences(settings, mainOutput, tools, authorized)

    @Test
    fun publicationReturnsToLoadedThreadWithNewReply() =
        component.checkPublishedReply(authorized, mainOutput, { threadOutput(it) }, { editorOutput(it) })

    @Test
    fun replyInNestedThreadAlsoUpdatesOuterDiscussion() =
        component.checkNestedReply(authorized, mainOutput, { threadOutput(it) }, { editorOutput(it) })

    @Test
    fun savedEditorCannotRecoverAnInvalidatedQuote() {
        val quote = QuoteTarget("42", "alex@other.example", StatusVisibility.PUBLIC, false)
        mainOutput(ComponentOutput.SingleStatus.QuoteCalled(quote))
        val editor = (component.childStack.active.instance as RootComponent.Child.Editor).component
        val state = EditorComponentPreview(quoteTarget = quote).model.value.copy(sourceUnavailable = true)
        every { editor.model } returns MutableValue(state)
        systemBack = BackDispatcher()
        stateKeeper = StateKeeperDispatcher(stateKeeper.save())
        createComponent()
        assertThat(editorQuote).isEqualTo(quote.copy(id = "", acct = ""))
    }

    @Test
    fun quoteSourceEventsAndPendingNavigation() = component.checkEditorSource(authorized, mainOutput)

    @Test
    fun quoteEditorAndListReturnToOrigin() {
        val main = component.childStack.active.instance
        val post = ReplyFixtures.status.copy(id = "42")
        val target = QuoteTarget(post.id, post.account.acct, StatusVisibility.PUBLIC, false)
        mainOutput(ComponentOutput.SingleStatus.QuoteCalled(target))
        assertThat(editorQuote).isEqualTo(target)
        editorOutput(ComponentOutput.StatusEditor.BackButtonClicked)
        assertThat(component.childStack.active.instance).isEqualTo(main)
        checkQuoteUpdate(component, authorized, mainOutput)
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
        assertThat(confirmedPosts.size).isEqualTo(0)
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
    fun filterChangesInvalidateHomeAndBackClosesDetailsBeforeLeaving() = runTest {
        component.checkFilterChangesInvalidateHomeAndBackClosesDetailsBeforeLeaving(authorized, mainOutput)
    }

    @Test
    fun blockingQuotingAuthorFromThreadRemovesStaleListEntry() = runTest {
        checkBlockedAuthor(component, authorized, mainOutput)
    }

    @Test
    fun accountMuteCanBeReversedFromOwnSafetyList() = runTest {
        component.checkAccountMuteCanBeReversedFromOwnSafetyList(authorized, mainOutput)
    }

    @Test
    fun threadMenuPreselectsTheReportedPostAndReturnsToTheDiscussion() = runTest {
        component.checkThreadMenuPreselectsTheReportedPostAndReturnsToTheDiscussion(authorized, mainOutput)
    }

    @Test
    fun ownProfileOpensEachTimelineAndAuthorReturnsToTheSamePosts() = runTest {
        component.checkOwnProfile(authorized, settings.ownId, mainOutput)
    }

    @OptIn(com.arkivanov.decompose.ExperimentalDecomposeApi::class)
    @Test
    fun deletingLastProfilePostClearsTimelineAndHome() = runTest {
        val main = (component.childStack.active.instance as RootComponent.Child.Main).component
        val post = ReplyFixtures.status.copy(account = ReplyFixtures.status.account.copy(id = settings.ownId))
        every { main.removeStatus(post.id) } returns Unit
        everySuspend { authorized.getAccount(settings.ownId) } returns post.account
        everySuspend { authorized.accountStatuses(settings.ownId, ProfileSection.POSTS, any()) } returns StatusPage(listOf(post), null)
        everySuspend { authorized.deleteStatus(post.id, true) } returns Unit
        mainOutput(ComponentOutput.ProfileTab.OwnProfileRequested)
        val profile = component.childStack.active.instance as RootComponent.Child.AccountProfile
        val timeline = requireNotNull(profile.component.model.value.feed)
        timeline.items.setActiveItems { mapOf(post to Items.ActiveLifecycleState.RESUMED) }
        timeline.items[post].let { row ->
            row.onMenuActionClick(StatusContextAction.DELETE)
            row.onDeleteDecision(requireNotNull(row.model.value.deleteConfirmation), confirmed = true)
        }
        assertThat(timeline.items.value.items.isEmpty()).isEqualTo(true)
        assertThat(timeline.model.value.emptyPlaceholderVisible).isEqualTo(true)
        verify(exactly(1)) { main.removeStatus(post.id) }
    }

    @Test
    fun authorRequestReflectsApprovalOnReturnFromFamiliarFollower() = runTest {
        component.checkProfileApproval(authorized, mainOutput)
    }

    @OptIn(com.arkivanov.decompose.ExperimentalDecomposeApi::class)
    @Test
    fun unfollowReplacesQuotePermissionsAndRemovesPrivatePostsFromRetainedProfileTabs() = runTest {
        val author = ReplyFixtures.status.account
        val restricted = ReplyFixtures.status.copy(id = "private", visibility = StatusVisibility.PRIVATE)
        val allowed = ReplyFixtures.status.copy(visibility = StatusVisibility.PUBLIC, quoteApproval = QuoteApproval(currentUser = "automatic"))
        val denied = allowed.copy(quoteApproval = QuoteApproval(currentUser = "denied"))
        everySuspend { authorized.getAccount(author.id) } returns author
        everySuspend { authorized.getRelationships(listOf(author.id)) } returns listOf(Relationship(author.id, following = true))
        everySuspend { authorized.accountStatuses(author.id, ProfileSection.POSTS, any()) } returns StatusPage(listOf(allowed, restricted), null)
        everySuspend { authorized.accountStatuses(author.id, ProfileSection.MEDIA, any()) } returns StatusPage(listOf(restricted), null)
        mainOutput(ComponentOutput.SingleStatus.AuthorRequested(author.id))
        val profile = (component.childStack.active.instance as RootComponent.Child.AccountProfile).component
        val posts = requireNotNull(profile.model.value.feed)
        assertThat(posts.items.value.items).isEqualTo(listOf(allowed, restricted))
        profile.onSectionClick(ProfileSection.MEDIA)
        val media = requireNotNull(profile.model.value.feed)
        assertThat(media.items.value.items).isEqualTo(listOf(restricted))

        everySuspend { authorized.unfollow(author.id) } returns Relationship(author.id)
        everySuspend { authorized.accountStatuses(author.id, ProfileSection.POSTS, any()) } returns StatusPage(listOf(denied), null)
        everySuspend { authorized.accountStatuses(author.id, ProfileSection.MEDIA, any()) } returns StatusPage(emptyList(), null)
        profile.onUnfollow()
        assertThat(media.items.value.items).isEqualTo(emptyList())
        assertThat(posts.items.value.items).isEqualTo(listOf(denied))
        profile.onSectionClick(ProfileSection.POSTS)
        assertThat(profile.model.value.feed).isEqualTo(posts)
        assertThat(posts.items[denied].model.value.status.quoteApproval?.currentUser).isEqualTo("denied")
    }

    @Test
    fun knownAddressOpensMovedAccountAndBackRestoresOriginalProfile() = runTest {
        val moved = ReplyFixtures.status.account.copy(id = "new", moved = null)
        val original = moved.copy(id = "old", acct = "old", moved = moved)
        everySuspend { authorized.lookupAccount(original.acct) } returns original
        everySuspend { authorized.getAccount(moved.id) } returns moved
        mainOutput(ComponentOutput.ProfileTab.AddressRequested(original.acct))
        val profile = component.childStack.active.instance as RootComponent.Child.AccountProfile
        repeat(2) { profile.component.onMovedClick() }
        val target = component.childStack.active.instance as RootComponent.Child.AccountProfile
        assertThat(target.component.model.value.account).isEqualTo(moved)
        target.component.onMovedClick()
        target.component.onBack()
        assertThat(component.childStack.active.instance).isEqualTo(profile)
        verifySuspend(exactly(1)) { authorized.getAccount(moved.id) }
        verifySuspend(exactly(0)) { authorized.search(any()) }
    }

    @Test
    fun remoteMentionRetriesUntilExactAddressMatchesAndUsesLocalId() = runTest {
        val address = "x@remote.example"
        val request = SearchRequestBundle(query = address, type = "accounts", resolve = true)
        val other = ReplyFixtures.status.account.copy(id = "55", acct = "x@other.example")
        val match = other.copy(id = "56", acct = "X@Remote.Example")
        everySuspend { authorized.lookupAccount(address) } throws TackleException.RemoteServerException(null, 404, null)
        everySuspend { authorized.search(request) } returns Search(listOf(other), emptyList(), emptyList())
        mainOutput(ComponentOutput.SingleStatus.MentionClicked("@$address"))
        val profile = (component.childStack.active.instance as RootComponent.Child.AccountProfile).component
        assertThat(profile.model.value.failed).isEqualTo(true)
        assertThat(profile.model.value.address).isEqualTo(address)
        assertThat(profile.model.value.account).isNull()
        everySuspend { authorized.search(request) } returns Search(listOf(other, match), emptyList(), emptyList())
        profile.onRetry()
        assertThat(profile.model.value.account).isEqualTo(match)
        everySuspend { authorized.accountConnections(match.id, false, null) } returns AccountPage(listOf(other), null)
        profile.onSectionClick(ProfileSection.FOLLOWING)
        val list = (component.childStack.active.instance as RootComponent.Child.Reactions).component
        assertThat(list.model.value.section).isEqualTo(ProfileSection.FOLLOWING)
        assertThat(list.model.value.accounts).isEqualTo(listOf(other))
        verifySuspend(exactly(2)) { authorized.search(request) }
    }

    @Test
    fun deniedLookupAndUnknownLocalNameDoNotTriggerRemoteSearch() = runTest {
        listOf("x@remote.example" to 403, "local" to 404).forEach { (address, code) ->
            everySuspend { authorized.lookupAccount(address) } throws TackleException.RemoteServerException(null, code, null)
            mainOutput(ComponentOutput.ProfileTab.AddressRequested(address))
            val profile = (component.childStack.active.instance as RootComponent.Child.AccountProfile).component
            assertThat(profile.model.value.failed).isEqualTo(true)
            profile.onBack()
            verifySuspend(exactly(1)) { authorized.lookupAccount(address) }
        }
        verifySuspend(exactly(0)) { authorized.search(any()) }
    }

    @Test
    fun featuredTagUsesResolvedAuthorAndBackRestoresProfile() =
        component.checkFeaturedTag(authorized, mainOutput, settings)

    @Test
    fun hiddenFeaturedTagsAreNeverRequested() = component.checkHiddenTags(authorized, mainOutput)

    @Test
    fun emptyUnsupportedAndFailedFeaturedTagsLeaveProfileUsable() =
        component.checkMissingTags(authorized, mainOutput)

    @Test
    fun featuredTagsOpenFromProfileAndReturnToMain() = component.checkOwnTags(authorized, mainOutput)

    @Test
    fun endorsementsRetryAndReturnFromProfileWithBothPages() = component.checkEndorsements(authorized, mainOutput)

    @Test
    fun followersKeepPagesAcrossRetryAndNestedNavigationAndStopAtRepeatedCursor() = runTest {
        val own = ReplyFixtures.status.account.copy(id = settings.ownId)
        val first = own.copy(id = "first")
        val second = own.copy(id = "second")
        everySuspend { authorized.getAccount(own.id) } returns own
        everySuspend { authorized.getAccount(second.id) } returns second
        everySuspend { authorized.accountConnections(own.id, true, null) } returns AccountPage(listOf(first), "007")
        everySuspend { authorized.accountConnections(own.id, true, "007") } throws TackleException.RemoteServerException(null, 503, null)
        mainOutput(ComponentOutput.ProfileTab.OwnProfileRequested)
        val profile = component.childStack.active.instance as RootComponent.Child.AccountProfile
        profile.component.onSectionClick(ProfileSection.FOLLOWERS)
        val list = component.childStack.active.instance as RootComponent.Child.Reactions
        assertThat(list.component.model.value.section).isEqualTo(ProfileSection.FOLLOWERS)
        list.component.onLoadMore()
        assertThat(list.component.model.value.failed).isEqualTo(true)
        assertThat(list.component.model.value.accounts).isEqualTo(listOf(first))
        everySuspend { authorized.accountConnections(own.id, true, "007") } returns AccountPage(listOf(first, second), "007")
        list.component.onRetry()
        list.component.onLoadMore()
        assertThat(list.component.model.value.hasMore).isEqualTo(false)
        list.component.onAccountClick(second.id)
        val nested = component.childStack.active.instance as RootComponent.Child.AccountProfile
        assertThat(nested.component.model.value.account).isEqualTo(second)
        nested.component.onBack()
        assertThat(component.childStack.active.instance).isEqualTo(list)
        assertThat(list.component.model.value.accounts).isEqualTo(listOf(first, second))
        list.component.onBack()
        assertThat(component.childStack.active.instance).isEqualTo(profile)
        verifySuspend(exactly(2)) { authorized.accountConnections(own.id, true, "007") }
    }

    @Test
    fun repeatedAuthorTapOpensOneProfileAndRetryKeepsTheSameAccount() = runTest {
        val main = component.childStack.active.instance
        val account = ReplyFixtures.status.account.copy(id = "83", acct = "reader@remote.example")
        everySuspend { authorized.getAccount(account.id) } throws TackleException.RemoteServerException(null, 503, null)
        repeat(2) { mainOutput(ComponentOutput.SingleStatus.AuthorRequested(account.id)) }
        val profile = (component.childStack.active.instance as RootComponent.Child.AccountProfile).component
        assertThat(profile.model.value.failed).isEqualTo(true)
        everySuspend { authorized.getAccount(account.id) } returns account
        profile.onRetry()
        assertThat(profile.model.value.account).isEqualTo(account)
        profile.onBack()
        assertThat(component.childStack.active.instance).isEqualTo(main)
        verifySuspend(exactly(2)) { authorized.getAccount(account.id) }
    }

    @OptIn(com.arkivanov.decompose.ExperimentalDecomposeApi::class)
    @Test
    fun replyAuthorProfileReturnsToTheSameDiscussion() = runTest {
        val post = ReplyFixtures.status.copy(id = "42")
        val reply = post.copy(id = "43", inReplyToId = post.id, account = post.account.copy(id = "84"))
        everySuspend { authorized.getStatus(post.id) } returns post
        everySuspend { authorized.getStatusContext(post.id) } returns StatusContext(emptyList(), listOf(reply))
        everySuspend { authorized.getAccount(reply.account.id) } returns reply.account
        mainOutput(ComponentOutput.SingleStatus.ThreadRequested(post.id))
        val thread = component.childStack.active.instance as RootComponent.Child.Thread
        thread.component.items[reply].onAuthorClick()
        val profile = (component.childStack.active.instance as RootComponent.Child.AccountProfile).component
        assertThat(profile.model.value.account).isEqualTo(reply.account)
        profile.onBack()
        assertThat(component.childStack.active.instance).isEqualTo(thread)
        assertThat(thread.component.items.value.items).isEqualTo(listOf(post, reply))
        verifySuspend(exactly(1)) { authorized.getStatusContext(post.id) }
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
    private fun editCases() = EditCases(component, authorized, settings, systemBack, mainOutput) { threadOutput(it) }

    @Test
    fun editingFromThreadKeepsRejectedDraftAndAppliesSuccessfulResponseToBothParents() =
        editCases().editingFromThreadKeepsRejectedDraftAndAppliesSuccessfulResponseToBothParents()

    @Test
    fun editingWithMediaProtectsDraftOnSystemBackAndWindowClose() =
        editCases().editingWithMediaProtectsDraftOnSystemBackAndWindowClose()

    @Test
    fun unauthorizedEditWriteClosesTheCurrentSession() = editCases().unauthorizedWrite(replaceToken = false)

    @Test
    fun unauthorizedEditWriteCannotCloseTheReplacementSession() = editCases().unauthorizedWrite(replaceToken = true)

    @Test
    fun tokenReplacementDuringSourceCheckCannotWriteOrLogOutNewSession() =
        editCases().tokenReplacementDuringSourceCheckCannotWriteOrLogOutNewSession()

    @Test
    fun serverChangeWithSameAccountIdBlocksReadsAndWrites() =
        editCases().serverChangeWithSameAccountIdBlocksReadsAndWrites()

    @Test
    fun oldWriteCompletionCannotPopOrUpdateRowsInANewSession() =
        editCases().oldWriteCompletionCannotPopOrUpdateRowsInANewSession()

    @Test
    fun foreignOrStaleEditRequestsDoNotReadTheSource() =
        editCases().foreignOrStaleEditRequestsDoNotReadTheSource()

    @Test
    fun deletionWhileEditingBlocksSubmissionOfTheDraft() =
        editCases().deletionWhileEditingBlocksSubmissionOfTheDraft()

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
    fun profileFailuresStayInlineAndCurrentUnauthorizedRetryEndsTheSession() =
        checkPublicProfileFailures(component, authorized, mainOutput, settings, oauth)

    @Test
    fun unauthorizedHiddenSectionStillExpiresItsOwnSession() =
        checkHiddenUnauthorized(component, authorized, mainOutput, settings)

    @Test
    fun unauthorizedReactionRequestClearsSession() = runTest {
        everySuspend { authorized.getFavouritedBy("42", null) } throws TackleException.RemoteServerException(null, 401, null)
        mainOutput(ComponentOutput.SingleStatus.ReactionsRequested("42", reblogs = false))
        component.assertSignedOut(settings)
        verifySuspend(exactly(1)) { authorized.getFavouritedBy("42", null) }
    }

    private fun historyCases() = HistoryCases(component, authorized, settings, mainOutput) { threadOutput(it) }

    @Test
    fun deletionInvalidatesOnlyTheOriginalAndIgnoresLateHistory() = historyCases().deletionInvalidatesOnlyTheOriginalAndIgnoresLateHistory()

    @Test
    fun historyBelongsToTheActiveSourceAndSession() = historyCases().historyBelongsToTheActiveSourceAndSession()

    @Test
    fun newRevisionInvalidatesHistory() = historyCases().newRevisionInvalidatesHistory()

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
        component.assertSignedOut(settings)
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
        assertThat(confirmedPosts.size).isEqualTo(0)
        val queue = component.childStack.active.instance as RootComponent.Child.Scheduled
        assertThat(queue.component.model.value.items).isEqualTo(listOf(status))
        queue.component.onBack()
        assertThat(component.childStack.active.instance).hasClass(RootComponent.Child.Main::class)
        mainOutput(ComponentOutput.HomeTab.ScheduledStatusesRequested)
        val reopened = component.childStack.active.instance as RootComponent.Child.Scheduled
        assertThat(reopened.component.model.value.items).isEqualTo(emptyList())
    }

    private fun queueCases() = QueueCases(component, authorized, settings, mainOutput) { editorOutput(it) }

    @Test
    fun scheduledSeedAndAppendStayInTheSameQueueAfterBack() =
        queueCases().scheduledSeedAndAppendStayInTheSameQueueAfterBack()

    @Test
    fun changingAccountsDuringAppendDiscardsRowsAndBlocksAnotherRequest() =
        queueCases().changingAccountsDuringAppendDiscardsRowsAndBlocksAnotherRequest()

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
        details.onMenu()
        details.onCancelPost(details.model.value.panel as Panel.Menu)
        details.onDelete(details.model.value.panel as Panel.Confirm)
        assertThat(queue.details.value.child).isNull()
        assertThat(queue.model.value.items).isEqualTo(emptyList())
        verifySuspend(exactly(1)) { authorized.deleteScheduledStatus("42") }
        queue.onBack()
        assertThat(component.childStack.active.instance).hasClass(RootComponent.Child.Main::class)
    }

    @Test
    fun scheduledConfirmationsCannotCrossVisitsOrSessions() = queueCases().scheduledConfirmationsCannotCrossVisitsOrSessions()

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
        details.onEdit()
        details.onReschedule(details.model.value.panel as Panel.Picker, changed.scheduledAt)
        assertThat(queue.details.value.child).isNull()
        assertThat(queue.model.value.items).isEqualTo(fresh)
        verifySuspend(exactly(1)) { authorized.updateScheduledStatus("42", utc) }
    }

    @Test
    fun pushTapReturnsToExistingMainOnlyForCurrentInstallation() = component.checkPushTap(mainOutput)

    @Test
    fun pushTapWaitsForProfileDiscardAndRechecksInstallation() = component.checkProfileTap()

    @Test
    fun pushTapWaitsForEditorAndRechecksInstallationOnReturn() = component.checkEditorTap(mainOutput) { editorOutput(it) }

    @Test
    fun pushTapPreservesReportUntilReturnToMain() = component.checkReportTap(authorized, mainOutput)

    @Test
    fun pushTapWaitsForAuthenticationAndCannotCrossSessions() = runTest {
        component.checkPendingTap(
            settings, sessions, { mainOutput(unauthorized()) }, { authOutput(ComponentOutput.Auth.AuthFlowCompleted) },
        )
    }
}

internal class LogoutSessionTest : RootSessionFixture() {
    private fun editCases() = EditCases(component, authorized, settings, systemBack, mainOutput) { threadOutput(it) }

    @Test
    fun logoutClearsSessionAndIgnoresStaleOutputsAfterNewLogin() = runTest {
        everySuspend { oauth.revokeToken(any(), any(), any(), any()) } returns Unit
        component.checkLogout(mainOutput, { authOutput(it) }, settings, sessions)
        verifySuspend(exactly(1)) { oauth.revokeToken("https://example.org", "id", "secret", "first") }
    }

    @Test
    fun failedRevocationAfterLocalLogoutLeavesOneAuthAndAllowsOneNewLogin() = runTest {
        val remote = CompletableDeferred<Unit>()
        everySuspend { oauth.revokeToken(any(), any(), any(), any()) } calls {
            component.assertSignedOut(settings)
            remote.await()
        }
        val message = async(start = CoroutineStart.UNDISPATCHED) { component.errorMessages.first() }
        val previous = mainOutput
        repeat(2) { previous(ComponentOutput.ProfileTab.LogoutRequested) }
        component.assertSignedOut(settings)
        assertThat(message.isCompleted).isEqualTo(false)
        remote.completeExceptionally(IllegalStateException())
        assertThat(message.await()).isEqualTo(TackleException.TokenRevocationFailed)
        assertThat(systemBack.back()).isEqualTo(false)
        component.assertSignedOut(settings)

        settings.domainNormalized = "https://example.org"
        settings.domainShort = "example.org"
        settings.ownId = "account"
        settings.token = "second"
        repeat(2) { authOutput(ComponentOutput.Auth.AuthFlowCompleted) }
        previous(unauthorized())
        assertThat(component.childStack.value.items.single().instance).hasClass(RootComponent.Child.Main::class)
        assertThat(sessions).isEqualTo(listOf("ready first", "ended first", "ready second"))
        verifySuspend(exactly(1)) { oauth.revokeToken("https://example.org", "id", "secret", "first") }
        // Mokkery consumes verified calls. No other revocation may remain.
        verifySuspend(exactly(0)) { oauth.revokeToken(any(), any(), any(), any()) }
    }

    @Test
    fun unauthorizedFromLiveMainCannotEndANewerGenerationWithIdenticalCredentials() = runTest {
        val original = component.childStack.active.instance
        val pending = mainOutput
        settings.token = "other"
        settings.ownId = "other-account"
        revision.value++
        settings.token = "first"
        settings.ownId = "account"
        revision.value++
        pending(unauthorized())
        assertThat(component.childStack.active.instance).isEqualTo(original)
        assertThat(sessions).isEqualTo(listOf("ready first"))
        assertThat(settings.token).isEqualTo("first")
        verifySuspend(exactly(0)) { oauth.revokeToken(any(), any(), any(), any()) }
    }

    @Test
    fun currentUnauthorizedResponseDisposesBothOpenSheetsAndCannotNavigateBack() = runTest {
        val pending = CompletableDeferred<List<StatusEdit>>()
        everySuspend { authorized.getStatusHistory("42") } calls { pending.await() }
        mainOutput(ComponentOutput.SingleStatus.HistoryRequested("42"))
        val history = requireNotNull(component.historyDialog.value.child).instance
        mainOutput(ComponentOutput.SingleStatus.AlternateTextClicked("Private description"))
        val sheet = requireNotNull(component.alternateTextDialog.value.child).instance
        pending.completeExceptionally(TackleException.RemoteServerException(null, 401, null))
        assertThat(sheet.model.value.alternateText.descriptions.isEmpty()).isEqualTo(true)
        assertThat(history.model.value).isEqualTo(HistoryComponent.Model())
        assertThat(systemBack.back()).isEqualTo(false)
        component.assertSignedOut(settings)
        assertThat(sessions).isEqualTo(listOf("ready first", "ended first"))
        verifySuspend(exactly(0)) { oauth.revokeToken(any(), any(), any(), any()) }
    }

    @Test
    fun restoredCredentialsDoNotResurrectAnEditorFromAnEarlierGeneration() {
        editCases().openDirtyEdit()
        val saved = stateKeeper.save()
        host.destroy()
        settings.token = "other"
        revision.value++
        settings.token = "first"
        revision.value++
        host = LifecycleRegistry()
        stateKeeper = StateKeeperDispatcher(saved)
        systemBack = BackDispatcher()
        val restored = createComponent()
        host.resume()
        assertThat(restored.childStack.value.items.single().instance).hasClass(RootComponent.Child.Auth::class)
        assertThat(sessions).isEqualTo(listOf("ready first"))
        assertThat(systemBack.back()).isEqualTo(false)
    }

    @Test
    fun forcedLogoutInvalidatesDirtyEditAndPreLogoutSavedStack() = runTest {
        val edit = editCases().openDirtyEdit()
        component.windowClose.request { error("Expired draft cannot approve exit") }
        val prompt = component.windowClose.prompt.value as WindowClose.Prompt.Confirm
        val saved = stateKeeper.save()
        mainOutput(unauthorized())
        prompt.discard()
        assertThat(component.windowClose.prompt.value).isEqualTo(WindowClose.Prompt.Idle)
        component.assertSignedOut(settings)
        edit.onSave()
        edit.onDiscard()
        host.destroy()
        host = LifecycleRegistry()
        stateKeeper = StateKeeperDispatcher(saved)
        systemBack = BackDispatcher()
        val restored = createComponent()
        host.resume()
        assertThat(systemBack.back()).isEqualTo(false)
        restored.assertSignedOut(settings)
        assertThat(sessions).isEqualTo(listOf("ready first", "ended first"))
        verifySuspend(exactly(0)) { authorized.updateStatus(any(), any()) }
        verifySuspend(exactly(0)) { oauth.revokeToken(any(), any(), any(), any()) }
    }

    @Test
    fun systemBackDismissesDescriptionsBeforeThreadAndRejectsStaleRequests() =
        component.checkAlternateBack(authorized, settings, systemBack, mainOutput, { threadOutput(it) })

    @Test
    fun sheetDropsWhitespaceWithoutRenumberingOrRetargetingLateDismissals() =
        component.checkBlankAlternate(mainOutput)

    @Test
    fun alternateTextSlotRetainsSparseNumbersAndSingleViewerInput() =
        component.checkAlternateText(lifecycle, testDispatchers, mainOutput, settings.ownId)

    @Test
    fun unauthorizedFromEditorRemovesBackStackAndSheetWithoutRevocation() = runTest {
        mainOutput(ComponentOutput.HomeTab.EditorRequested)
        editorOutput(ComponentOutput.SingleStatus.AlternateTextClicked("description"))
        editorOutput(unauthorized())
        component.assertSignedOut(settings)
        verifySuspend(exactly(0)) { oauth.revokeToken(any(), any(), any(), any()) }
    }
}

private fun RootComponent.checkLogout(
    oldMain: (ComponentOutput) -> Unit,
    authOutput: (ComponentOutput) -> Unit,
    settings: SessionSettings,
    sessions: List<String>,
) {
    val request = ComponentOutput.SingleStatus.AlternateTextClicked("previous session")
    oldMain(request)
    val sheet = requireNotNull(alternateTextDialog.value.child).instance
    oldMain(ComponentOutput.ProfileTab.LogoutRequested)
    assertThat(sheet.model.value.alternateText.descriptions.isEmpty()).isEqualTo(true)
    assertSignedOut(settings)
    settings.token = "second"
    authOutput(ComponentOutput.Auth.AuthFlowCompleted)
    oldMain(ComponentOutput.ProfileTab.LogoutRequested)
    oldMain(request)
    assertThat(alternateTextDialog.value.child).isNull()
    oldMain(unauthorized())
    assertThat(settings.token).isEqualTo("second")
    assertThat(sessions).isEqualTo(listOf("ready first", "ended first", "ready second"))
    assertThat(childStack.active.instance).hasClass(RootComponent.Child.Main::class)
}

private fun RootComponent.checkAlternateText(
    lifecycle: com.arkivanov.essenty.lifecycle.LifecycleRegistry,
    testDispatchers: TackleDispatchers,
    mainOutput: (ComponentOutput) -> Unit,
    ownId: String,
) {
    val photos = (1..5).map { number ->
        MediaAttachment("photo-$number", MediaAttachmentType.IMAGE, "", "", "", "description-$number", "", null)
    }
    for (slots in listOf(listOf(1, 3, 5), listOf(5), listOf(1))) {
        val source = if (slots == listOf(1)) photos.take(1) else photos.mapIndexed { index, photo ->
            if (index + 1 in slots) photo else photo.copy(description = "  ")
        }
        val row = StatusComponentDefault(
            componentContext = DefaultComponentContext(lifecycle),
            storeFactory = DefaultStoreFactory(),
            api = mock(),
            tools = mock<StatusComponentGateways.Tools> { every { getCurrentLocale() } returns AppLocale("English", "en") },
            dispatchers = testDispatchers,
            output = mainOutput,
            status = ReplyFixtures.status.copy(mediaAttachments = source, sensitive = true, spoilerText = "Result"),
            extendedInfo = false,
            ownId = ownId,
        )
        row.onSpoilerExpandedChange(true)
        row.onAlternateTextRequest(source)
        val sheet = requireNotNull(alternateTextDialog.value.child).instance
        val expected = if (source.size == 1) AlternateText("description-1") else AlternateText(
            AlternateText.Source.MOSAIC, slots.map { AlternateText.Description(it, "description-$it") },
        )
        assertThat(sheet.model.value.alternateText).isEqualTo(expected)
        row.onSpoilerExpandedChange(false)
        assertThat(alternateTextDialog.value.child).isNull()
        assertThat(sheet.model.value.alternateText.descriptions.isEmpty()).isEqualTo(true)
        row.onReadingPreferencesChanged(UserPreferences(expandSpoilers = true))
        row.onSpoilerExpandedChange(false)
        row.onAlternateTextRequest(source)
        assertThat(alternateTextDialog.value.child).isNull()
    }
    mainOutput(ComponentOutput.SingleStatus.AlternateTextClicked(text = "current video"))
    val viewer = requireNotNull(alternateTextDialog.value.child).instance
    assertThat(viewer.model.value.alternateText).isEqualTo(AlternateText("current video"))
    onBack()
    assertThat(alternateTextDialog.value.child).isNull()
    mainOutput(ComponentOutput.SingleStatus.AlternateTextClicked("another"))
    viewer.onDismiss()
    assertThat(alternateTextDialog.value.child?.instance?.model?.value?.alternateText).isEqualTo(AlternateText("another"))
    mainOutput(ComponentOutput.SingleStatus.Updated(ReplyFixtures.status))
    assertThat(alternateTextDialog.value.child).isNull()
    mainOutput(ComponentOutput.SingleStatus.AlternateTextClicked("current"))
    mainOutput(ComponentOutput.SingleStatus.Deleted(ReplyFixtures.status.id))
    assertThat(alternateTextDialog.value.child).isNull()
    mainOutput(ComponentOutput.SingleStatus.AlternateTextClicked(" "))
    assertThat(alternateTextDialog.value.child).isNull()
}

private fun unauthorized() = ComponentOutput.Common.ErrorCaught(
    TackleException.RemoteServerException(null, 401, null)
)

private fun RootComponent.checkReportTap(authorized: AuthorizedApi, mainOutput: (ComponentOutput) -> Unit) {
    val main = childStack.active.instance as RootComponent.Child.Main
    everySuspend { authorized.getRules() } returns emptyList()
    everySuspend { authorized.reportStatuses("2", null) } returns StatusPage(emptyList(), null)
    everySuspend { authorized.getSafetyRelationship("2") } returns SafetyRelationship("2", false, false, false, false)
    mainOutput(ComponentOutput.SingleStatus.ReportRequested("2", "alex", "44"))
    val moderation = childStack.active.instance as RootComponent.Child.Moderation
    moderation.component.onComment("Draft comment")
    openPushNotifications { true }
    assertThat(childStack.active.instance).isEqualTo(moderation)
    assertThat(moderation.component.model.value.report?.comment).isEqualTo("Draft comment")
    onBack()
    val draft = requireNotNull(moderation.component.model.value.report)
    assertThat(draft.discarding).isEqualTo(true)
    moderation.component.onDiscardReport(draft)
    verify(exactly(0)) { main.component.openPushNotifications() }
    onBack()
    verify(exactly(1)) { main.component.openPushNotifications() }
}

private fun RootComponent.checkOwnTags(authorized: AuthorizedApi, mainOutput: (ComponentOutput) -> Unit) {
    val main = childStack.active.instance
    everySuspend { authorized.getFeaturedTags() } returns emptyList()
    everySuspend { authorized.getFeaturedTagSuggestions() } returns listOf("kotlin")
    mainOutput(ComponentOutput.ProfileTab.FeaturedTagsRequested)
    val screen = childStack.active.instance as RootComponent.Child.FeaturedTags
    assertThat(screen.component.model.value.suggestions).isEqualTo(listOf("kotlin"))
    screen.component.onBack()
    assertThat(childStack.active.instance).isEqualTo(main)
}

@OptIn(com.arkivanov.decompose.ExperimentalDecomposeApi::class)
private fun RootComponent.checkFeaturedTag(
    authorized: AuthorizedApi,
    mainOutput: (ComponentOutput) -> Unit,
    settings: SessionSettings,
) {
    val author = ReplyFixtures.status.account.copy(id = "056", acct = "writer@remote.example")
    val post = ReplyFixtures.status.copy(account = author)
    val tag = FeaturedTag("feature-id", "Books")
    everySuspend { authorized.lookupAccount(author.acct) } returns author
    everySuspend { authorized.getAccountFeaturedTags(author.id) } returns listOf(tag)
    everySuspend { authorized.accountStatuses(author.id, ProfileSection.POSTS, any(), tag.name) } returns StatusPage(listOf(post), null)

    mainOutput(ComponentOutput.ProfileTab.AddressRequested(author.acct))
    val profile = childStack.active.instance as RootComponent.Child.AccountProfile
    assertThat(profile.component.model.value.featuredTags).isEqualTo(listOf(tag.name))
    profile.component.onFeaturedTagClick(tag.id)
    assertThat(childStack.active.instance).isEqualTo(profile)
    profile.component.onFeaturedTagClick(tag.name)
    val timeline = (childStack.active.instance as RootComponent.Child.ViewTimeline).component
    assertThat(timeline.model.value.timeline).isEqualTo(Timeline.Account(author.id, ProfileSection.POSTS, tagged = tag.name))
    assertThat(timeline.items.value.items).isEqualTo(listOf(post))
    timeline.onBack()
    assertThat(childStack.active.instance).isEqualTo(profile)
    assertThat(profile.component.model.value.featuredTags).isEqualTo(listOf(tag.name))
    verifySuspend(exactly(1)) { authorized.lookupAccount(author.acct) }
    settings.token = "second"
    profile.component.onFeaturedTagClick(tag.name)
    assertThat(childStack.active.instance).isEqualTo(profile)
}

private fun RootComponent.checkHiddenTags(authorized: AuthorizedApi, mainOutput: (ComponentOutput) -> Unit) {
    val author = ReplyFixtures.status.account.copy(id = "056", showFeatured = false)
    everySuspend { authorized.getAccount(author.id) } returns author
    everySuspend { authorized.getAccountFeaturedTags(author.id) } returns listOf(FeaturedTag("87", "Kotlin"))
    mainOutput(ComponentOutput.SingleStatus.AuthorRequested(author.id))
    val profile = childStack.active.instance as RootComponent.Child.AccountProfile
    assertThat(profile.component.model.value.featuredTags).isEqualTo(emptyList<String>())
    assertThat(profile.component.model.value.relationship?.id).isEqualTo(author.id)
    profile.component.onFeaturedTagClick("Kotlin")
    assertThat(childStack.active.instance).isEqualTo(profile)
    verifySuspend(exactly(0)) { authorized.getAccountFeaturedTags(author.id) }
}

private fun RootComponent.checkMissingTags(authorized: AuthorizedApi, mainOutput: (ComponentOutput) -> Unit) {
    everySuspend { authorized.getAccountFeaturedTags("404") } throws TackleException.RemoteServerException(null, 404, null)
    everySuspend { authorized.getAccountFeaturedTags("500") } throws IllegalStateException("Offline")
    listOf("200", "404", "500").forEach { id ->
        val author = ReplyFixtures.status.account.copy(id = id)
        everySuspend { authorized.getAccount(id) } returns author
        mainOutput(ComponentOutput.SingleStatus.AuthorRequested(id))
        val profile = (childStack.active.instance as RootComponent.Child.AccountProfile).component
        assertThat(profile.model.value.account).isEqualTo(author)
        assertThat(profile.model.value.failed).isEqualTo(false)
        assertThat(profile.model.value.featuredTags).isEqualTo(emptyList<String>())
        assertThat(profile.model.value.relationship?.id).isEqualTo(id)
        verifySuspend(exactly(1)) { authorized.getAccountFeaturedTags(id) }
        profile.onBack()
    }
}

@OptIn(com.arkivanov.decompose.ExperimentalDecomposeApi::class)
private fun RootComponent.checkOwnProfile(authorized: AuthorizedApi, ownId: String, mainOutput: (ComponentOutput) -> Unit) {
    val main = childStack.active.instance
    val own = ReplyFixtures.status.account.copy(id = ownId)
    val post = ReplyFixtures.status.copy(account = own, pinned = true)
    val sections = listOf(ProfileSection.POSTS, ProfileSection.REPLIES, ProfileSection.MEDIA, ProfileSection.PINNED)
    sections.forEach { section ->
        everySuspend { authorized.accountStatuses(own.id, section, any()) } returns StatusPage(listOf(post), null)
    }
    everySuspend { authorized.getAccount(own.id) } returns own
    mainOutput(ComponentOutput.ProfileTab.OwnProfileRequested)
    val profile = childStack.active.instance as RootComponent.Child.AccountProfile
    assertThat(profile.component.model.value.account).isEqualTo(own)
    assertThat(profile.component.model.value.relationship).isNull()
    profile.component.onFollow()
    profile.component.onDetail(com.sedsoftware.tackle.root.DetailAction.OPEN_NOTE, profile.component.model.value)
    profile.component.onEditNote("ignored", profile.component.model.value)
    profile.component.onDetail(com.sedsoftware.tackle.root.DetailAction.CONFIRM, profile.component.model.value)
    verifySuspend(exactly(0)) { authorized.getRelationships(any()) }
    verifySuspend(exactly(0)) { authorized.getFamiliarFollowers(any()) }
    verifySuspend(exactly(0)) { authorized.getAccountFeaturedTags(any()) }
    verifySuspend(exactly(0)) { authorized.follow(any(), any()) }
    verifySuspend(exactly(0)) { authorized.setAccountNote(any(), any()) }
    sections.forEach { section ->
        profile.component.onSectionClick(section)
        val timeline = requireNotNull(profile.component.model.value.feed)
        assertThat(timeline.model.value.timeline).isEqualTo(Timeline.Account(own.id, section))
        assertThat(timeline.items.value.items).isEqualTo(listOf(post))
        assertThat(childStack.active.instance).isEqualTo(profile)
        if (section == ProfileSection.POSTS) {
            timeline.items[post].onAuthorClick()
            val author = childStack.active.instance as RootComponent.Child.AccountProfile
            assertThat(author.component.model.value.account).isEqualTo(own)
            author.component.onBack()
            assertThat(childStack.active.instance).isEqualTo(profile)
            assertThat(profile.component.model.value.feed).isEqualTo(timeline)
        }
        val expected = if (section == ProfileSection.POSTS) 2 else 1
        verifySuspend(exactly(expected)) { authorized.accountStatuses(own.id, section, any()) }
    }
    profile.component.onBack()
    assertThat(childStack.active.instance).isEqualTo(main)
}

private fun RootComponent.checkProfileApproval(authorized: AuthorizedApi, mainOutput: (ComponentOutput) -> Unit) {
    val author = ReplyFixtures.status.account.copy(locked = true)
    val familiar = author.copy(id = "84", acct = "reader@example.org")
    val pending = Relationship(author.id, requested = true)
    val approved = Relationship(author.id, following = true)
    everySuspend { authorized.getAccount(author.id) } returns author
    everySuspend { authorized.getAccount(familiar.id) } returns familiar
    everySuspend { authorized.getFamiliarFollowers(author.id) } returns listOf(familiar)
    everySuspend { authorized.follow(author.id, null) } returns pending
    mainOutput(ComponentOutput.SingleStatus.AuthorRequested(author.id))
    val profile = (childStack.active.instance as RootComponent.Child.AccountProfile).component
    repeat(2) { profile.onFollow() }
    assertThat(profile.model.value.relationship).isEqualTo(pending)
    verifySuspend(exactly(1)) { authorized.follow(author.id, null) }
    profile.onFamiliarClick("unknown")
    assertThat((childStack.active.instance as RootComponent.Child.AccountProfile).component).isEqualTo(profile)
    profile.onFamiliarClick(familiar.id)
    val nested = (childStack.active.instance as RootComponent.Child.AccountProfile).component
    assertThat(nested.model.value.account).isEqualTo(familiar)
    everySuspend { authorized.getRelationships(listOf(author.id)) } returns listOf(approved)
    nested.onBack()
    assertThat((childStack.active.instance as RootComponent.Child.AccountProfile).component).isEqualTo(profile)
    assertThat(profile.model.value.relationship).isEqualTo(approved)
}

private fun RootComponent.checkEndorsementsRetry(authorized: AuthorizedApi, list: RootComponent.Child.Reactions) {
    val first = ReplyFixtures.status.account.copy(id = "first")
    val second = first.copy(id = "second")
    everySuspend { authorized.getEndorsements(null) } returns AccountPage(listOf(first), "007")
    everySuspend { authorized.getEndorsements("007") } returns AccountPage(listOf(second), null)
    everySuspend { authorized.getAccount(second.id) } returns second
    repeat(2) { list.component.onRetry() }
    repeat(2) { list.component.onLoadMore() }
    list.component.onAccountClick(second.id)
    val profile = childStack.active.instance as RootComponent.Child.AccountProfile
    assertThat(profile.component.model.value.account).isEqualTo(second)
    profile.component.onBack()
    assertThat(childStack.active.instance).isEqualTo(list)
    assertThat(list.component.model.value.accounts).isEqualTo(listOf(first, second))
}

private fun RootComponent.assertSignedOut(settings: SessionSettings) {
    assertThat(childStack.value.items.single().instance).hasClass(RootComponent.Child.Auth::class)
    assertThat(alternateTextDialog.value.child).isNull()
    assertThat(historyDialog.value.child).isNull()
    with(settings) {
        assertThat(listOf(token, clientId, clientSecret, ownId, ownUsername, ownAvatar, domainShort, domainNormalized,
            emojiLastCachedTimestamp).all { it.isEmpty() }).isEqualTo(true)
        assertThat(lastSelectedLanguageCode).isEqualTo("en")
    }
}

internal class SessionSettings : TackleSettings {
    override var deletionStep = 0
    override fun eraseSettings() {
        token = ""
        clientId = ""
        clientSecret = ""
        ownId = ""
        domainNormalized = ""
        lastSelectedLanguageCode = ""
    }
    override var domainNormalized = "https://example.org"
    override var domainShort = "example.org"
    override var clientId = "id"
    override var vapidPublicKey = ""
    override var standardPush = false
    override var clientSecret = "secret"
    override var token = "first"
    override var ownAvatar = "avatar"
    override var ownUsername = "alex"
    override var ownId = "account"
    override var emojiLastCachedTimestamp = "yesterday"
    override var lastSelectedLanguageName = "English"
    override var lastSelectedLanguageCode = "en"
    override var preferences = UserPreferences()
    override var useServerPreferences = true
}

private fun RootComponent.checkFilterChangesInvalidateHomeAndBackClosesDetailsBeforeLeaving(
    authorized: AuthorizedApi,
    mainOutput: (ComponentOutput) -> Unit,
) {
    val main = (childStack.active.instance as RootComponent.Child.Main).component
    every { main.refreshAfterSafetyChange() } returns Unit
    val draft = FiltersComponent.Draft.Group("Sports")
    val saved = Filter("8", draft.title, listOf(FilterContext.HOME), null, FilterAction.WARN, emptyList(), emptyList())
    everySuspend { authorized.getFilters() } returns emptyList()
    everySuspend { authorized.createFilter(draft.update()) } returns saved
    mainOutput(ComponentOutput.ProfileTab.FiltersRequested)
    val filters = (childStack.active.instance as RootComponent.Child.Filters).component
    filters.onEdit(draft)
    filters.onSave()
    assertThat(filters.model.value.selected).isEqualTo(saved)
    verify(exactly(1)) { main.refreshAfterSafetyChange() }
    onBack()
    assertThat(filters.model.value.atRoot).isEqualTo(true)
    onBack()
    assertThat(childStack.active.instance).hasClass(RootComponent.Child.Main::class)
}

private fun RootComponent.checkAccountMuteCanBeReversedFromOwnSafetyList(
    authorized: AuthorizedApi,
    mainOutput: (ComponentOutput) -> Unit,
) {
    val main = (childStack.active.instance as RootComponent.Child.Main).component
    every { main.refreshAfterSafetyChange() } returns Unit
    val other = ReplyFixtures.status.account.copy(id = "other", acct = "alex@social.example")
    val flags = SafetyRelationship(other.id, false, false, false, false)
    everySuspend { authorized.getAccount(other.id) } returns other
    everySuspend { authorized.getSafetyRelationship(other.id) } returns flags
    everySuspend { authorized.muteAccount(other.id, true) } returns flags.copy(muting = true, mutingNotifications = true)
    mainOutput(ComponentOutput.SingleStatus.AuthorRequested(other.id))
    val profile = (childStack.active.instance as RootComponent.Child.AccountProfile).component
    profile.onSafetyClick()
    val account = (childStack.active.instance as RootComponent.Child.Moderation).component
    assertThat(account.model.value.handle).isEqualTo(other.acct)
    account.onAction(ModerationComponent.Action.MUTE_WITH_NOTIFICATIONS)
    assertThat(account.model.value.relationship?.mutingNotifications).isEqualTo(true)
    every { main.onAccountBlocked(other.id) } returns Unit
    everySuspend { authorized.setAccountBlocked(other.id, true) } returns flags.copy(blocking = true)
    account.onAction(ModerationComponent.Action.BLOCK)
    account.onConfirm(checkNotNull(account.model.value.confirmation))
    verify(exactly(1)) { main.onAccountBlocked(other.id) }
    onBack()
    profile.onBack()
    everySuspend { authorized.getMutes(null) } returns AccountPage(listOf(other), null)
    everySuspend { authorized.unmuteAccount(other.id) } returns flags
    mainOutput(ComponentOutput.ProfileTab.ModerationRequested)
    val lists = (childStack.active.instance as RootComponent.Child.Moderation).component
    lists.onUndo(lists.model.value.entries.single())
    lists.onConfirm(checkNotNull(lists.model.value.confirmation))
    assertThat(lists.model.value.entries.isEmpty()).isEqualTo(true)
    verify(exactly(3)) { main.refreshAfterSafetyChange() }
}

@OptIn(com.arkivanov.decompose.ExperimentalDecomposeApi::class)
private fun RootComponent.checkThreadMenuPreselectsTheReportedPostAndReturnsToTheDiscussion(
    authorized: AuthorizedApi,
    mainOutput: (ComponentOutput) -> Unit,
) {
    val post = ReplyFixtures.status.copy(id = "44")
    val id = post.account.id
    everySuspend { authorized.getStatus(post.id) } returns post
    everySuspend { authorized.getStatusContext(post.id) } returns StatusContext(emptyList(), emptyList())
    everySuspend { authorized.getRules() } returns emptyList()
    everySuspend { authorized.reportStatuses(id, null) } returns StatusPage(emptyList(), null)
    everySuspend { authorized.getSafetyRelationship(id) } returns SafetyRelationship(id, false, false, false, false)
    val report = AccountReport(id, "spam", "", emptyList(), listOf(post.id))
    everySuspend { authorized.reportAccount(report) } returns Unit
    mainOutput(ComponentOutput.SingleStatus.ThreadRequested(post.id))
    val thread = childStack.active.instance as RootComponent.Child.Thread
    thread.component.items.setActiveItems { mapOf(post to Items.ActiveLifecycleState.RESUMED) }
    val card = thread.component.items[post]
    card.onMenuRequest(true)
    card.onMenuActionClick(StatusContextAction.REPORT)
    val safety = (childStack.active.instance as RootComponent.Child.Moderation).component
    assertThat(safety.model.value.report?.postIds).isEqualTo(setOf(post.id))
    verifySuspend(exactly(0)) { authorized.reportAccount(any()) }
    safety.onReason(ModerationComponent.Reason.SPAM)
    safety.onSend()
    verifySuspend(exactly(0)) { authorized.reportAccount(any()) }
    safety.onConfirmReport(checkNotNull(safety.model.value.report))
    verifySuspend(exactly(1)) { authorized.reportAccount(report) }
    assertThat(safety.model.value.relationship?.id).isEqualTo(id)
    onBack()
    assertThat(childStack.active.instance).isEqualTo(thread)
}

private fun RootComponent.checkPreferences(
    settings: SessionSettings,
    mainOutput: (ComponentOutput) -> Unit,
    tools: TacklePlatformTools,
    authorized: AuthorizedApi,
) {
    val main = childStack.active.instance as RootComponent.Child.Main
    assertThat(settings.preferences.language).isEqualTo("fr")
    mainOutput(ComponentOutput.ProfileTab.PreferencesRequested)
    assertThat(childStack.active.instance).isEqualTo(RootComponent.Child.Preferences)
    everySuspend { tools.clearImageCaches() } returns Unit
    main.preferences.onUseServerPreferencesChange(false)
    main.preferences.onClearCache()
    verifySuspend(exactly(0)) { tools.clearImageCaches() }
    main.preferences.onConfirmClear(checkNotNull(main.preferences.model.value.confirmation))
    verifySuspend(exactly(1)) { tools.clearImageCaches() }
    assertThat(settings.token).isEqualTo("first")
    assertThat(settings.preferences.language).isEqualTo("fr")
    assertThat(settings.useServerPreferences).isEqualTo(false)
    onBack()
    assertThat(childStack.active.instance).isEqualTo(main)
    everySuspend { authorized.getPreferences() } throws TackleException.RemoteServerException(null, 401, null)
    main.preferences.onRefresh()
    assertSignedOut(settings)
}

private fun testTimeline(
    context: ComponentContext,
    authorized: AuthorizedApi,
    settings: SessionSettings,
    dispatchers: TackleDispatchers,
    timeline: Timeline,
    back: () -> Unit,
    output: (ComponentOutput) -> Unit,
) = StatusListComponentDefault(
    componentContext = context,
    storeFactory = DefaultStoreFactory(),
    api = StatusComponentApi(authorized, mock()),
    settings = mock<StatusComponentGateways.Settings> { every { ownUserId } returns settings.ownId },
    tools = mock<StatusComponentGateways.Tools> { every { getCurrentLocale() } returns AppLocale("English", "en") },
    dispatchers = dispatchers,
    output = output,
    onBackClicked = back,
    timeline = timeline,
)

private fun RootComponent.checkDelayedPreferences(
    authorized: AuthorizedApi,
    mainOutput: (ComponentOutput) -> Unit,
    settings: SessionSettings,
) {
    val main = childStack.active.instance as RootComponent.Child.Main
    val pending = CompletableDeferred<UserPreferences>()
    everySuspend { authorized.getPreferences() } calls { pending.await() }
    main.preferences.onRefresh()
    mainOutput(ComponentOutput.HomeTab.EditorRequested)
    assertThat(childStack.active.instance).isEqualTo(main)
    val defaults = UserPreferences(visibility = StatusVisibility.PRIVATE, language = "ru", sensitive = true)
    pending.complete(defaults)
    assertThat(childStack.active.instance).hasClass(RootComponent.Child.Editor::class)
    assertThat(settings.preferences).isEqualTo(defaults)
}

private fun RootComponent.checkInstanceRetry(
    authorized: AuthorizedApi,
    mainOutput: (ComponentOutput) -> Unit,
    settings: SessionSettings,
) {
    val home = childStack.active.instance
    val notice = Announcement("007", "Maintenance", false, emptyList())
    everySuspend { authorized.getServerInfo() } returns Instance()
    everySuspend { authorized.getInstanceDocument(any()) } returns null
    everySuspend { authorized.getAnnouncements() } returns listOf(notice)
    everySuspend { authorized.dismissAnnouncement(notice.id) } throws TackleException.RemoteServerException(null, 503, null)
    mainOutput(ComponentOutput.HomeTab.InstanceRequested)
    val instance = (childStack.active.instance as RootComponent.Child.Instance).component
    instance.onReadClick(notice.id)
    assertThat(instance.model.value.failedId).isEqualTo(notice.id)
    settings.token = "second"
    instance.onRetryWriteClick()
    verifySuspend(exactly(1)) { authorized.dismissAnnouncement(notice.id) }
    verifySuspend(exactly(1)) { authorized.getAnnouncements() }
    assertThat(instance.model.value.announcements).isEqualTo(emptyList())
    instance.onBackClick()
    assertThat(childStack.active.instance).isEqualTo(home)
}

private fun testSession(settings: TackleSettings, oauth: OAuthApi, sessions: MutableList<String>) =
    SessionManager(
        settings, oauth,
        onSessionReady = { sessions.add("ready " + it.token) },
        onSessionEnded = { sessions.add("ended " + it.token) },
    )

private fun testMain(
    context: ComponentContext,
    settings: TackleSettings,
    authorized: AuthorizedApi,
    tools: TacklePlatformTools,
    dispatchers: TackleDispatchers,
    output: (ComponentOutput) -> Unit,
): RootComponent.Child.Main = RootComponent.Child.Main(
    mock<MainComponent> {
        every { childStack } returns MainComponentPreview(MainComponent.Child.ProfileTab(ProfileTabComponentPreview())).childStack
        every { openPushNotifications() } returns Unit
        every { removeStatus(ReplyFixtures.status.id) } returns Unit
        every { updateStatus(ReplyFixtures.status) } returns Unit
        every { showCreatedStatus(any()) } returns Unit
    },
    PreferencesComponentDefault(
        context.childContext("preferences"), DefaultStoreFactory(), dispatchers,
        PreferencesAdapter(settings, authorized, tools),
        onError = { output(ComponentOutput.Common.ErrorCaught(it)) },
    ),
)

private fun RootComponent.checkPushTap(mainOutput: (ComponentOutput) -> Unit) {
    val main = childStack.active.instance as RootComponent.Child.Main
    mainOutput(ComponentOutput.ProfileTab.PreferencesRequested)
    openPushNotifications { false }
    assertThat(childStack.active.instance).isEqualTo(RootComponent.Child.Preferences)
    openPushNotifications { true }
    assertThat(childStack.value.items.single().instance).isEqualTo(main)
    verify(exactly(1)) { main.component.openPushNotifications() }
}

private fun RootComponent.checkProfileTap() {
    val main = (childStack.active.instance as RootComponent.Child.Main).component
    val state = ProfileEditorComponent.Model(open = true, dirty = true)
    val profile = ProfileTabComponentPreview(editorState = state)
    val tabs = MainComponentPreview(MainComponent.Child.ProfileTab(profile))
    every { main.childStack } returns tabs.childStack
    var current = true
    openPushNotifications { current }
    profile.editor.model.value = state.copy(confirmDiscard = true)
    verify(exactly(0)) { main.openPushNotifications() }
    current = false
    profile.editor.model.value = ProfileEditorComponent.Model()
    verify(exactly(0)) { main.openPushNotifications() }
    profile.editor.model.value = state.copy(saving = true)
    openPushNotifications { true }
    profile.editor.model.value = state.copy(dirty = false, failed = true, refreshFailed = true)
    verify(exactly(0)) { main.openPushNotifications() }
    profile.editor.model.value = ProfileEditorComponent.Model()
    verify(exactly(1)) { main.openPushNotifications() }
}

private fun RootComponent.checkEditorTap(mainOutput: (ComponentOutput) -> Unit, editorOutput: (ComponentOutput) -> Unit) {
    val main = childStack.active.instance as RootComponent.Child.Main
    mainOutput(ComponentOutput.HomeTab.EditorRequested)
    var active = true
    openPushNotifications { active }
    assertThat(childStack.active.instance).hasClass(RootComponent.Child.Editor::class)
    active = false
    editorOutput(ComponentOutput.StatusEditor.BackButtonClicked)
    verify(exactly(0)) { main.component.openPushNotifications() }
}

private fun RootComponent.checkPendingTap(
    settings: SessionSettings,
    sessions: List<String>,
    unauthorized: () -> Unit,
    signIn: () -> Unit,
) {
    settings.vapidPublicKey = "first-key"
    settings.standardPush = true
    unauthorized()
    assertThat(sessions).isEqualTo(listOf("ready first", "ended first"))
    assertThat(settings.vapidPublicKey).isEqualTo("")
    assertThat(settings.standardPush).isEqualTo(false)
    settings.token = "second"
    openPushNotifications { true }
    assertThat(childStack.active.instance).hasClass(RootComponent.Child.Auth::class)
    signIn()
    val current = childStack.active.instance as RootComponent.Child.Main
    verify(exactly(1)) { current.component.openPushNotifications() }
    unauthorized()
    openPushNotifications { true }
    settings.token = "third"
    signIn()
    val next = childStack.active.instance as RootComponent.Child.Main
    verify(exactly(0)) { next.component.openPushNotifications() }
}

private fun checkWindowClose(component: RootComponent, mainOutput: (ComponentOutput) -> Unit) {
    val main = (component.childStack.active.instance as RootComponent.Child.Main).component
    val profile = ProfileTabComponentPreview(editorState = ProfileEditorComponent.Model(open = true, dirty = true))
    val tabs = MainComponentPreview(MainComponent.Child.ProfileTab(profile))
    every { main.childStack } returns tabs.childStack
    mainOutput(ComponentOutput.ProfileTab.PreferencesRequested)
    val window = component.windowClose
    window.request { error("Dirty profile must keep the window open") }
    val prompt = window.prompt.value as WindowClose.Prompt.Confirm
    prompt.stay()
    assertThat(component.childStack.active.instance).isEqualTo(RootComponent.Child.Preferences)
    window.request { error("Navigation must cancel the old request") }
    val stale = window.prompt.value as WindowClose.Prompt.Confirm
    component.onBack()
    stale.discard()
    assertThat(window.prompt.value).isEqualTo(WindowClose.Prompt.Idle)
    assertThat(component.childStack.active.instance).hasClass(RootComponent.Child.Main::class)
}

private fun stubSession(authorized: AuthorizedApi) {
    everySuspend { authorized.accountStatuses(any(), any(), any()) } returns StatusPage(emptyList(), null)
    everySuspend { authorized.getRelationships(any()) } calls { (ids: List<String>) -> ids.map { Relationship(it) } }
    everySuspend { authorized.getFamiliarFollowers(any()) } returns emptyList()
    everySuspend { authorized.getAccountFeaturedTags(any()) } returns emptyList()
    everySuspend { authorized.getScheduledStatuses(null) } returns ScheduledStatusPage(emptyList(), null)
    everySuspend { authorized.getPreferences() } returns UserPreferences(language = "fr")
}

@OptIn(com.arkivanov.decompose.ExperimentalDecomposeApi::class)
private fun checkBlockedAuthor(
    component: RootComponent,
    authorized: AuthorizedApi,
    mainOutput: (ComponentOutput) -> Unit,
) {
    val main = (component.childStack.active.instance as RootComponent.Child.Main).component
    every { main.refreshAfterSafetyChange() } returns Unit
    val post = ReplyFixtures.status.copy(id = "42")
    val author = post.account.copy(id = "other", acct = "alex@social.example")
    val quoting = post.copy(id = "43", account = author)
    val flags = SafetyRelationship(author.id, false, false, false, false)
    every { main.onAccountBlocked(author.id) } returns Unit
    everySuspend { authorized.getAccount(author.id) } returns author
    everySuspend { authorized.getSafetyRelationship(author.id) } returns flags
    everySuspend { authorized.setAccountBlocked(author.id, true) } returns flags.copy(blocking = true)
    everySuspend { authorized.getStatus(post.id) } returns post
    everySuspend { authorized.getStatus(quoting.id) } returns quoting
    everySuspend { authorized.getStatusContext(quoting.id) } returns StatusContext(emptyList(), emptyList())
    everySuspend { authorized.getQuotes(post.id, null) } returns StatusPage(listOf(quoting), null)
    mainOutput(ComponentOutput.SingleStatus.QuotesRequested(post.id))
    val list = (component.childStack.active.instance as RootComponent.Child.Quotes).component
    list.onStatusClick(quoting.id)
    val thread = (component.childStack.active.instance as RootComponent.Child.Thread).component
    thread.items[quoting].onAuthorClick()
    val profile = (component.childStack.active.instance as RootComponent.Child.AccountProfile).component
    profile.onSafetyClick()
    val safety = (component.childStack.active.instance as RootComponent.Child.Moderation).component
    safety.onAction(ModerationComponent.Action.BLOCK)
    safety.onConfirm(checkNotNull(safety.model.value.confirmation))
    repeat(3) { component.onBack() }
    assertThat(list.model.value.statuses.isEmpty()).isEqualTo(true)
    list.onStatusClick(quoting.id)
    assertThat(component.childStack.active.instance).isEqualTo(RootComponent.Child.Quotes(list))
}

private fun checkQuoteUpdate(
    component: RootComponent,
    authorized: AuthorizedApi,
    mainOutput: (ComponentOutput) -> Unit,
) {
    val main = component.childStack.active.instance
    val post = ReplyFixtures.status.copy(id = "42")
    val quoting = post.copy(id = "43")
    everySuspend { authorized.getStatus(post.id) } returns post
    everySuspend { authorized.getQuotes(post.id, null) } returns StatusPage(listOf(quoting), null)
    mainOutput(ComponentOutput.SingleStatus.QuotesRequested(post.id))
    val list = (component.childStack.active.instance as RootComponent.Child.Quotes).component
    assertThat(list.model.value.statuses).isEqualTo(listOf(quoting))
    every { (main as RootComponent.Child.Main).component.updateStatus(any()) } returns Unit
    mainOutput(ComponentOutput.SingleStatus.Updated(quoting.copy(spoilerText = "Hidden")))
    assertThat(list.model.value.statuses.single().spoilerText).isEqualTo("Hidden")
    mainOutput(ComponentOutput.SingleStatus.Updated(quoting))
    assertThat(list.model.value.statuses.single().spoilerText).isEqualTo("Hidden")
    list.onBack()
}

private class HistoryCases(
    private val component: RootComponent,
    private val authorized: AuthorizedApi,
    private val settings: SessionSettings,
    private val mainOutput: (ComponentOutput) -> Unit,
    private val threadOutput: (ComponentOutput) -> Unit,
) {
    private val main = (component.childStack.active.instance as RootComponent.Child.Main).component

    fun deletionInvalidatesOnlyTheOriginalAndIgnoresLateHistory() = runTest {
        val pending = CompletableDeferred<List<StatusEdit>>()
        everySuspend { authorized.getStatusHistory("42") } calls { pending.await() }
        every { main.removeStatus(any()) } returns Unit
        mainOutput(ComponentOutput.SingleStatus.HistoryRequested("42"))
        val history = requireNotNull(component.historyDialog.value.child).instance
        mainOutput(ComponentOutput.SingleStatus.Deleted("43"))
        assertThat(component.historyDialog.value.child?.instance).isEqualTo(history)
        mainOutput(ComponentOutput.SingleStatus.Deleted("42"))
        pending.complete(listOf(StatusEdit(LocalDateTime(2026, 10, 25, 2, 5), "02:05", "Private", "Private")))
        assertThat(component.historyDialog.value.child).isNull()
        assertThat(history.model.value.edits).isEqualTo(emptyList())
    }

    fun historyBelongsToTheActiveSourceAndSession() = runTest {
        val post = ReplyFixtures.status.copy(id = "42")
        everySuspend { authorized.getStatus(post.id) } returns post
        everySuspend { authorized.getStatusContext(post.id) } returns StatusContext(emptyList(), emptyList())
        everySuspend { authorized.getStatusHistory(post.id) } returns emptyList()
        val open = ComponentOutput.SingleStatus.HistoryRequested(post.id)
        mainOutput(open)
        mainOutput(ComponentOutput.SingleStatus.ThreadRequested(post.id))
        assertThat(component.historyDialog.value.child).isNull()
        mainOutput(open)
        assertThat(component.historyDialog.value.child).isNull()
        val thread = component.childStack.active.instance
        threadOutput(open)
        component.onBack()
        assertThat(component.historyDialog.value.child).isNull()
        assertThat(component.childStack.active.instance).isEqualTo(thread)
        settings.token = "changed-session"
        threadOutput(open)
        assertThat(component.historyDialog.value.child).isNull()
        verifySuspend(exactly(2)) { authorized.getStatusHistory(post.id) }
    }

    fun newRevisionInvalidatesHistory() = runTest {
        val post = ReplyFixtures.status.copy(id = "42")
        everySuspend { authorized.getStatusHistory(post.id) } returns emptyList()
        every { main.updateStatus(post) } returns Unit
        mainOutput(ComponentOutput.SingleStatus.HistoryRequested(post.id))
        mainOutput(ComponentOutput.SingleStatus.Updated(post))
        assertThat(component.historyDialog.value.child).isNull()
    }
}

private fun RootComponent.checkAlternateBack(
    authorized: AuthorizedApi, settings: SessionSettings, systemBack: BackDispatcher,
    mainOutput: (ComponentOutput) -> Unit, threadOutput: (ComponentOutput) -> Unit,
) {
    everySuspend { authorized.getStatus("42") } throws TackleException.RemoteServerException(null, 404, null)
    mainOutput(ComponentOutput.SingleStatus.ThreadRequested("42"))
    val thread = childStack.active.instance
    val request = ComponentOutput.SingleStatus.AlternateTextClicked("Description")
    mainOutput(request)
    assertThat(alternateTextDialog.value.child).isNull()
    threadOutput(request)
    val sheet = requireNotNull(alternateTextDialog.value.child).instance
    assertThat(systemBack.back()).isEqualTo(true)
    assertThat(sheet.model.value.alternateText.descriptions.isEmpty()).isEqualTo(true)
    assertThat(childStack.active.instance).isEqualTo(thread)
    settings.token = "changed-session"
    threadOutput(request)
    assertThat(alternateTextDialog.value.child).isNull()
    assertThat(systemBack.back()).isEqualTo(true)
    assertThat(childStack.active.instance).hasClass(RootComponent.Child.Main::class)
}

private fun RootComponent.checkBlankAlternate(
    mainOutput: (ComponentOutput) -> Unit,
) {
    val payload = AlternateText(
        AlternateText.Source.MOSAIC,
        listOf(AlternateText.Description(1, " \n"), AlternateText.Description(5, "Finish")),
    )
    val request = ComponentOutput.SingleStatus.AlternateTextClicked(payload, mediaType = MediaAttachmentType.IMAGE)
    mainOutput(request)
    val first = requireNotNull(alternateTextDialog.value.child).instance
    assertThat(first.model.value.alternateText).isEqualTo(payload.copy(descriptions = payload.descriptions.takeLast(1)))
    assertThat(first.model.value.mediaType).isEqualTo(MediaAttachmentType.IMAGE)
    mainOutput(request.copy(alternateText = AlternateText("Clip"), mediaType = MediaAttachmentType.VIDEO))
    first.onDismiss()
    val second = requireNotNull(alternateTextDialog.value.child).instance
    assertThat(second.model.value.mediaType).isEqualTo(MediaAttachmentType.VIDEO)
    assertThat(second.model.value.alternateText).isEqualTo(AlternateText("Clip"))
    onBack()
    assertThat(alternateTextDialog.value.child).isNull()
}

@OptIn(com.arkivanov.decompose.ExperimentalDecomposeApi::class)
private fun RootComponent.checkPublishedReply(
    authorized: AuthorizedApi,
    mainOutput: (ComponentOutput) -> Unit,
    threadOutput: (ComponentOutput) -> Unit,
    editorOutput: (ComponentOutput) -> Unit,
) {
    val parent = ReplyFixtures.status.copy(id = "42")
    val answer = parent.copy(id = "43", inReplyToId = parent.id)
    everySuspend { authorized.getStatus(parent.id) } returns parent
    everySuspend { authorized.getStatusContext(parent.id) } returns StatusContext(emptyList(), emptyList())
    mainOutput(ComponentOutput.SingleStatus.ThreadRequested(parent.id))
    val thread = childStack.active.instance as RootComponent.Child.Thread
    val target = ReplyTarget(parent.id, parent.account.acct, listOf(parent.account.acct), parent.visibility)
    threadOutput(ComponentOutput.SingleStatus.ReplyCalled(target))
    editorOutput(ComponentOutput.StatusEditor.StatusPublished(answer))
    assertThat(childStack.active.instance).isEqualTo(thread)
    assertThat(thread.component.items.value.items).isEqualTo(listOf(parent, answer))
}

private fun RootComponent.checkEditorSource(authorized: AuthorizedApi, output: (ComponentOutput) -> Unit) {
    val main = childStack.active.instance as RootComponent.Child.Main
    val post = ReplyFixtures.status.copy(
        id = "42", visibility = StatusVisibility.PUBLIC, filtered = emptyList(), reblog = null,
        quoteApproval = QuoteApproval(currentUser = "automatic"),
    )
    val request = ComponentOutput.SingleStatus.QuoteCalled(QuoteTarget(post.id, post.account.acct, post.visibility, false))
    every { main.component.updateStatus(any()) } returns Unit
    every { main.component.removeStatus(any()) } returns Unit
    for (event in listOf(
        ComponentOutput.SingleStatus.Deleted(post.id),
        ComponentOutput.SingleStatus.Updated(post.copy(quoteApproval = QuoteApproval(currentUser = "denied"))),
        ComponentOutput.SingleStatus.Updated(post.copy(visibility = StatusVisibility.PRIVATE)),
    )) {
        output(request)
        val editor = (childStack.active.instance as RootComponent.Child.Editor).component
        every { editor.invalidateQuote() } returns Unit
        output(ComponentOutput.SingleStatus.Updated(post))
        output(ComponentOutput.SingleStatus.Deleted("99"))
        output(ComponentOutput.SingleStatus.Updated(post.copy(id = "99", quoteApproval = null)))
        verify(exactly(0)) { editor.invalidateQuote() }
        output(event)
        verify(exactly(1)) { editor.invalidateQuote() }
        onBack()
    }
    val pending = CompletableDeferred<UserPreferences>()
    everySuspend { authorized.getPreferences() } calls { pending.await() }
    main.preferences.onRefresh()
    output(request)
    assertThat(childStack.active.instance).isEqualTo(main)
    output(ComponentOutput.SingleStatus.Deleted(post.id))
    pending.complete(UserPreferences(visibility = StatusVisibility.PUBLIC))
    assertThat(childStack.active.instance).isEqualTo(main)
}


@OptIn(com.arkivanov.decompose.ExperimentalDecomposeApi::class)
private fun RootComponent.checkNestedReply(
    authorized: AuthorizedApi,
    mainOutput: (ComponentOutput) -> Unit,
    threadOutput: (ComponentOutput) -> Unit,
    editorOutput: (ComponentOutput) -> Unit,
) {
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
    val nested = (childStack.active.instance as RootComponent.Child.Thread).component
    assertThat(nested.items.value.items).isEqualTo(listOf(outer, parent, answer))
    nested.onBack()
    val original = (childStack.active.instance as RootComponent.Child.Thread).component
    assertThat(original.model.value.statusId).isEqualTo(outer.id)
    assertThat(original.items.value.items).isEqualTo(listOf(outer, parent, answer))
}

@OptIn(com.arkivanov.decompose.ExperimentalDecomposeApi::class)
private class EditCases(
    private val component: RootComponent,
    private val authorized: AuthorizedApi,
    private val settings: SessionSettings,
    private val systemBack: BackDispatcher,
    private val mainOutput: (ComponentOutput) -> Unit,
    private val threadOutput: (ComponentOutput) -> Unit,
) {
    fun editingFromThreadKeepsRejectedDraftAndAppliesSuccessfulResponseToBothParents() = runTest {
        val main = (component.childStack.active.instance as RootComponent.Child.Main).component
        val post = ownPost()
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
        val pending = CompletableDeferred<Status>()
        everySuspend { authorized.updateStatus(post.id, update) } calls { pending.await() }
        val tabs = MainComponentPreview(MainComponent.Child.ProfileTab(ProfileTabComponentPreview()))
        every { main.childStack } returns tabs.childStack
        repeat(4) { edit.onSave() }
        component.onBack()
        assertThat(edit.model.value.saving).isEqualTo(true)
        component.windowClose.request { error("Write in progress") }
        assertThat(component.windowClose.prompt.value).isEqualTo(WindowClose.Prompt.Saving)
        pending.complete(saved)
        assertThat(component.windowClose.prompt.value).isEqualTo(WindowClose.Prompt.Idle)
        assertThat(component.childStack.active.instance).isEqualTo(thread)
        assertThat(thread.component.items.value.items).isEqualTo(listOf(saved))
        verify(exactly(1)) { main.updateStatus(saved) }
        verifySuspend(exactly(2)) { authorized.updateStatus(post.id, update) }
    }

    fun editingWithMediaProtectsDraftOnSystemBackAndWindowClose() = runTest {
        val main = component.childStack.active.instance as RootComponent.Child.Main
        val tabs = MainComponentPreview(MainComponent.Child.ProfileTab(ProfileTabComponentPreview()))
        val mainComponent = main.component
        every { mainComponent.childStack } returns tabs.childStack
        val photo = MediaAttachment("photo", MediaAttachmentType.IMAGE, "", "", "", "ALT", "", null)
        val edit = openEdit(ownPost().copy(mediaAttachments = listOf(photo)))
        assertThat(edit.model.value.media).isEqualTo(listOf(photo))
        edit.onTextChanged("")
        assertThat(edit.model.value.canSave).isEqualTo(true)
        assertThat(systemBack.back()).isEqualTo(true)
        assertThat(edit.model.value.confirmingDiscard).isEqualTo(true)
        val window = component.windowClose
        window.request { error("The draft must remain open") }
        val decision = window.prompt.value as WindowClose.Prompt.Confirm
        assertThat(decision.forms).isEqualTo(setOf(WindowClose.Form.Edit))
        assertThat(edit.model.value.confirmingDiscard).isEqualTo(false)
        decision.stay()
        decision.discard()
        assertThat(edit.model.value.text).isEqualTo("")
        component.onBack()
        edit.onDiscard()
        assertThat(component.childStack.active.instance).isEqualTo(main)
        val next = openEdit(ownPost())
        edit.onBack()
        edit.onDiscard()
        edit.onSave()
        assertThat((component.childStack.active.instance as RootComponent.Child.Edit).component).isEqualTo(next)
        verifySuspend(exactly(0)) { authorized.updateStatus(any(), any()) }
    }

    fun openDirtyEdit(): EditComponent = openEdit(ownPost()).also {
        it.onTextChanged("Private revision")
        assertThat(it.model.value.dirty).isEqualTo(true)
    }

    fun unauthorizedWrite(replaceToken: Boolean) = runTest {
        val post = ownPost()
        val edit = openEdit(post)
        val pending = CompletableDeferred<Status>()
        everySuspend { authorized.updateStatus(post.id, any()) } calls { pending.await() }
        edit.onTextChanged("My revision")
        edit.onSave()
        assertThat(edit.model.value.saving).isEqualTo(true)
        if (replaceToken) settings.token = "replacement"
        pending.completeExceptionally(TackleException.RemoteServerException(null, 401, null))
        if (replaceToken) {
            assertThat(settings.token).isEqualTo("replacement")
            assertThat(edit.model.value.unavailable).isEqualTo(true)
        } else {
            component.assertSignedOut(settings)
        }
        verifySuspend(exactly(1)) { authorized.updateStatus(post.id, any()) }
    }

    fun tokenReplacementDuringSourceCheckCannotWriteOrLogOutNewSession() = runTest {
        val post = ownPost()
        val edit = openEdit(post)
        edit.onSensitiveChanged(true)
        val pending = CompletableDeferred<StatusSource>()
        everySuspend { authorized.getStatusSource(post.id) } calls { pending.await() }
        edit.onSave()
        assertThat(edit.model.value.saving).isEqualTo(true)
        settings.token = "replacement"
        pending.completeExceptionally(TackleException.RemoteServerException(null, 401, null))
        assertThat(settings.token).isEqualTo("replacement")
        assertThat(edit.model.value.unavailable).isEqualTo(true)
        edit.onSave()
        verifySuspend(exactly(0)) { authorized.updateStatus(any(), any()) }
    }

    fun serverChangeWithSameAccountIdBlocksReadsAndWrites() = runTest {
        val post = ownPost()
        val edit = openEdit(post)
        edit.onTextChanged("Revision")
        settings.domainNormalized = "https://other.example"
        edit.onSave()
        assertThat(edit.model.value.unavailable).isEqualTo(true)
        verifySuspend(exactly(0)) { authorized.updateStatus(any(), any()) }
        verifySuspend(exactly(1)) { authorized.getStatus(post.id) }
    }

    fun oldWriteCompletionCannotPopOrUpdateRowsInANewSession() = runTest {
        val main = (component.childStack.active.instance as RootComponent.Child.Main).component
        val post = ownPost()
        val edit = openEdit(post)
        val pending = CompletableDeferred<Status>()
        val captured = CompletableDeferred<PostRequest>()
        val update = StatusUpdate("Source", "Warning", true, emptyList(), language = post.language)
        everySuspend { authorized.updateStatus(post.id, update) } calls {
            captured.complete(requireNotNull(kotlin.coroutines.coroutineContext[PostRequest]))
            pending.await()
        }
        edit.onSensitiveChanged(true)
        repeat(3) { edit.onSave() }
        assertThat(captured.isCompleted).isEqualTo(true)
        val request = captured.await()
        assertThat(request.host).isEqualTo(settings.domainNormalized)
        assertThat(request.token).isEqualTo(settings.token)
        assertThat(request.current()).isEqualTo(true)
        settings.token = "replacement"
        assertThat(request.current()).isEqualTo(false)
        pending.complete(post.copy(sensitive = true))
        assertThat((component.childStack.active.instance as RootComponent.Child.Edit).component).isEqualTo(edit)
        assertThat(edit.model.value.unavailable).isEqualTo(true)
        verify(exactly(0)) { main.updateStatus(any()) }
        verifySuspend(exactly(1)) { authorized.updateStatus(post.id, update) }
    }

    fun foreignOrStaleEditRequestsDoNotReadTheSource() = runTest {
        val main = component.childStack.active.instance
        mainOutput(ComponentOutput.SingleStatus.EditRequested(ReplyFixtures.status))
        settings.token = "replacement"
        mainOutput(ComponentOutput.SingleStatus.EditRequested(ownPost()))
        assertThat(component.childStack.active.instance).isEqualTo(main)
        verifySuspend(exactly(0)) { authorized.getStatus(any()) }
        verifySuspend(exactly(0)) { authorized.getStatusSource(any()) }
    }

    fun deletionWhileEditingBlocksSubmissionOfTheDraft() = runTest {
        val post = ownPost()
        val edit = openEdit(post)
        edit.onTextChanged("My revision")
        mainOutput(ComponentOutput.SingleStatus.Deleted(post.id))
        assertThat(edit.model.value.unavailable).isEqualTo(true)
        assertThat(edit.model.value.canSave).isEqualTo(false)
        edit.onSave()
        verifySuspend(exactly(0)) { authorized.updateStatus(any(), any()) }
    }

    private fun ownPost(): Status = ReplyFixtures.status.let { it.copy(account = it.account.copy(id = settings.ownId)) }

    private fun openEdit(post: Status): EditComponent {
        everySuspend { authorized.getStatus(post.id) } returns post
        everySuspend { authorized.getStatusSource(post.id) } returns StatusSource(post.id, "Source", "Warning")
        mainOutput(ComponentOutput.SingleStatus.EditRequested(post))
        val edit = (component.childStack.active.instance as RootComponent.Child.Edit).component
        assertThat(edit.model.value.remaining).isEqualTo(51)
        return edit
    }
}

private class QueueCases(
    private val component: RootComponent,
    private val authorized: AuthorizedApi,
    private val settings: SessionSettings,
    private val mainOutput: (ComponentOutput) -> Unit,
    private val editorOutput: (ComponentOutput) -> Unit,
) {
    fun scheduledConfirmationsCannotCrossVisitsOrSessions() = runTest {
        val post = ScheduledStatus("42", LocalDateTime(2090, 1, 1, 12, 0), ScheduledStatusParams("Private"))
        everySuspend { authorized.getScheduledStatuses(null) } returns ScheduledStatusPage(listOf(post), "next")
        everySuspend { authorized.getScheduledStatus(post.id) } returns post
        mainOutput(ComponentOutput.HomeTab.ScheduledStatusesRequested)
        val queue = (component.childStack.active.instance as RootComponent.Child.Scheduled).component
        queue.onOpen(post.id)
        val first = requireNotNull(queue.details.value.child).instance
        first.onEdit()
        val picker = first.model.value.panel as Panel.Picker
        component.onBack()
        first.onMenu()
        first.onCancelPost(first.model.value.panel as Panel.Menu)
        val old = first.model.value.panel as Panel.Confirm
        component.onBack()
        component.onBack()
        queue.onOpen(post.id)
        val current = requireNotNull(queue.details.value.child).instance
        current.onMenu()
        current.onCancelPost(current.model.value.panel as Panel.Menu)
        val confirmation = current.model.value.panel as Panel.Confirm
        first.onDelete(old)
        first.onReschedule(picker, post.scheduledAt)
        current.onDelete(old)
        current.onReschedule(picker, post.scheduledAt)
        assertThat(current.model.value.panel).isEqualTo(confirmation)
        settings.token = "replacement"
        current.onDelete(confirmation)
        assertThat(current.model.value.gone).isEqualTo(true)
        component.onBack()
        assertThat(queue.model.value.items).isEqualTo(emptyList())
        verifySuspend(exactly(0)) { authorized.deleteScheduledStatus(post.id) }
        verifySuspend(exactly(0)) { authorized.updateScheduledStatus(post.id, any()) }
        verifySuspend(exactly(1)) { authorized.getScheduledStatuses(null) }
    }

    fun scheduledSeedAndAppendStayInTheSameQueueAfterBack() = runTest {
        val created = ScheduledStatus("42", LocalDateTime(2090, 1, 2, 0, 0), ScheduledStatusParams("Created"))
        val first = created.copy(id = "1", scheduledAt = LocalDateTime(2090, 1, 1, 23, 59))
        val second = created.copy(id = "2", scheduledAt = LocalDateTime(2090, 1, 2, 1, 0))
        everySuspend { authorized.getScheduledStatuses(null) } returns ScheduledStatusPage(listOf(first, first), "two")
        everySuspend { authorized.getScheduledStatuses("two") } returns ScheduledStatusPage(listOf(created, first, second), "three")
        everySuspend { authorized.getScheduledStatuses("three") } returns ScheduledStatusPage(emptyList(), null)
        everySuspend { authorized.getScheduledStatus("2") } returns second
        mainOutput(ComponentOutput.HomeTab.EditorRequested)
        editorOutput(ComponentOutput.StatusEditor.ScheduledStatusPublished(created))
        val queue = (component.childStack.active.instance as RootComponent.Child.Scheduled).component
        queue.onLoadMore()
        val loaded = queue.model.value
        assertThat(loaded.days(TimeZone.UTC).values.toList()).isEqualTo(listOf(listOf(first), listOf(created, second)))
        queue.onOpen("2")
        assertThat(queue.details.value.child?.instance?.model?.value?.status).isEqualTo(second)
        component.onBack()
        assertThat(queue.details.value.child).isNull()
        assertThat(queue.model.value).isEqualTo(loaded)
        assertThat((component.childStack.active.instance as RootComponent.Child.Scheduled).component).isEqualTo(queue)
        queue.onLoadMore()
        verifySuspend(exactly(1)) { authorized.getScheduledStatuses(null) }
        verifySuspend(exactly(1)) { authorized.getScheduledStatuses("three") }
    }

    fun changingAccountsDuringAppendDiscardsRowsAndBlocksAnotherRequest() = runTest {
        val row = ScheduledStatus("1", LocalDateTime(2090, 1, 1, 0, 0), ScheduledStatusParams("Private"))
        val pending = CompletableDeferred<ScheduledStatusPage>()
        everySuspend { authorized.getScheduledStatuses(null) } returns ScheduledStatusPage(listOf(row), "next")
        everySuspend { authorized.getScheduledStatuses("next") } calls { pending.await() }
        mainOutput(ComponentOutput.HomeTab.ScheduledStatusesRequested)
        val queue = (component.childStack.active.instance as RootComponent.Child.Scheduled).component
        queue.onLoadMore()
        settings.ownId = "replacement"
        pending.complete(ScheduledStatusPage(listOf(row.copy(id = "2")), "stale"))
        assertThat(queue.model.value.items).isEqualTo(emptyList())
        queue.onRefresh()
        queue.onOpen("1")
        assertThat(queue.details.value.child).isNull()
        verifySuspend(exactly(1)) { authorized.getScheduledStatuses(null) }
        verifySuspend(exactly(1)) { authorized.getScheduledStatuses("next") }
    }
}


private fun checkPublicProfileFailures(
    component: RootComponent,
    authorized: AuthorizedApi,
    mainOutput: (ComponentOutput) -> Unit,
    settings: SessionSettings,
    oauth: OAuthApi,
) = runTest {
    val message = async(start = CoroutineStart.UNDISPATCHED) { component.errorMessages.first() }
    val failure = TackleException.RemoteServerException(null, 503, null)
    val author = ReplyFixtures.status.account.copy(id = "83", showFeatured = false)
    everySuspend { authorized.getAccount(author.id) } throws failure
    mainOutput(ComponentOutput.SingleStatus.AuthorRequested(author.id))
    val profile = (component.childStack.active.instance as RootComponent.Child.AccountProfile).component
    assertThat(profile.model.value.failed).isEqualTo(true)
    everySuspend { authorized.getAccount(author.id) } returns author
    everySuspend { authorized.getRelationships(listOf(author.id)) } throws failure
    everySuspend { authorized.getFamiliarFollowers(author.id) } throws failure
    profile.onRetry()
    assertThat(profile.model.value.relationshipFailed && profile.model.value.familiarFailed).isEqualTo(true)
    assertThat(message.isCompleted).isEqualTo(false)
    message.cancel()
    everySuspend { authorized.getRelationships(listOf(author.id)) } throws TackleException.RemoteServerException(null, 401, null)
    profile.onRetryRelationship()
    component.assertSignedOut(settings)
    verifySuspend(exactly(1)) { authorized.getFamiliarFollowers(author.id) }
    verifySuspend(exactly(0)) { oauth.revokeToken(any(), any(), any(), any()) }
}


private fun checkHiddenUnauthorized(
    component: RootComponent,
    authorized: AuthorizedApi,
    mainOutput: (ComponentOutput) -> Unit,
    settings: SessionSettings,
) = runTest {
    val author = ReplyFixtures.status.account.copy(id = settings.ownId)
    val media = CompletableDeferred<StatusPage>()
    everySuspend { authorized.getAccount(author.id) } returns author
    everySuspend { authorized.accountStatuses(author.id, ProfileSection.MEDIA, any()) } calls { media.await() }
    mainOutput(ComponentOutput.ProfileTab.OwnProfileRequested)
    val profile = (component.childStack.active.instance as RootComponent.Child.AccountProfile).component
    profile.onSectionClick(ProfileSection.MEDIA)
    profile.onSectionClick(ProfileSection.POSTS)
    media.completeExceptionally(TackleException.RemoteServerException(null, 401, null))
    component.assertSignedOut(settings)
}


private fun RootComponent.checkEndorsements(authorized: AuthorizedApi, mainOutput: (ComponentOutput) -> Unit) = runTest {
    val main = childStack.active.instance
    everySuspend { authorized.getEndorsements(null) } throws TackleException.RemoteServerException(null, 503, null)
    mainOutput(ComponentOutput.ProfileTab.EndorsementsRequested)
    val list = childStack.active.instance as RootComponent.Child.Reactions
    assertThat(list.component.model.value.section).isEqualTo(ProfileSection.ENDORSEMENTS)
    assertThat(list.component.model.value.failed).isEqualTo(true)
    checkEndorsementsRetry(authorized, list)
    list.component.onBack()
    assertThat(childStack.active.instance).isEqualTo(main)
    verifySuspend(exactly(2)) { authorized.getEndorsements(null) }
    verifySuspend(exactly(1)) { authorized.getEndorsements("007") }
}

// Inspect stale results while the old route is mounted. StartupNavigationTest also
// advances past the replacement and exercises the new owner.
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
internal fun TackleDispatchers.withPausedSessionClock(): TackleDispatchers = object : TackleDispatchers by this {
    override val main = kotlinx.coroutines.test.UnconfinedTestDispatcher()
}
