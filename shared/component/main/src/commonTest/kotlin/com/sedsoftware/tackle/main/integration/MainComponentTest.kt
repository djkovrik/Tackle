package com.sedsoftware.tackle.main.integration

import assertk.assertThat
import assertk.assertions.hasClass
import assertk.assertions.isEqualTo
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.decompose.router.stack.active
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.TackleDatabase
import com.sedsoftware.tackle.domain.api.TacklePlatformTools
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.model.AccountPage
import com.sedsoftware.tackle.domain.model.AlertPage
import com.sedsoftware.tackle.domain.model.EditableProfile
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.MarkerTimeline
import com.sedsoftware.tackle.domain.model.PlatformFileWrapper
import com.sedsoftware.tackle.domain.model.ProfileField
import com.sedsoftware.tackle.domain.model.ProfileImage
import com.sedsoftware.tackle.domain.model.ProfileUpdate
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.domain.model.type.Timeline
import com.sedsoftware.tackle.home.HomeTabComponent
import com.sedsoftware.tackle.main.MainComponent
import com.sedsoftware.tackle.main.model.MainScreenTab
import com.sedsoftware.tackle.notifications.NotificationsTabComponent
import com.sedsoftware.tackle.profile.ProfileTabComponent
import com.sedsoftware.tackle.profile.ProfileTabComponent.Approval
import com.sedsoftware.tackle.publications.PublicationsTabComponent
import com.sedsoftware.tackle.search.SearchType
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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

class MainComponentTest : ComponentTest<MainComponent>() {

    private val authorizedApi: AuthorizedApi = mock<AuthorizedApi>()
    private val database: TackleDatabase = mock()
    private val instance = Instance("social.example", config = Instance.Config(mastodonApiVersion = 8))
    private val settings: TackleSettings = mock<TackleSettings>()
    private val platformTools: TacklePlatformTools = mock<TacklePlatformTools>()

    @BeforeTest
    fun beforeTest() {
        every { settings.domainNormalized } returns "https://social.example"
        every { settings.ownId } returns "42"
        every { settings.token } returns "test"
        every { settings.ownUsername } returns "alex"
        every { settings.domainShort } returns "social.example"
        every { settings.ownAvatar = any() } returns Unit
        everySuspend { database.getCachedInstanceInfo() } returns flowOf(instance)
        everySuspend { authorizedApi.getMarker(MarkerTimeline.HOME) } returns null
        everySuspend { authorizedApi.getHomeTimeline(null, null, null, any()) } returns StatusPage(emptyList(), null)
        everySuspend { authorizedApi.getProfileLocked(8) } returns false
        setUp()
    }

    @AfterTest
    fun afterTest() {
        tearDown()
    }

    @Test
    fun `component creation should initialize stack with TabEditor`() {
        // given
        // when
        // then
        assertThat(component.childStack.active.instance).hasClass(MainComponent.Child.HomeTab::class)
    }

    @Test
    fun `click to HOME tab should switch to TabHome`() {
        // given
        // when
        component.onTabClick(MainScreenTab.HOME)
        // then
        assertThat(component.childStack.active.instance).hasClass(MainComponent.Child.HomeTab::class)
    }

    @Test
    fun returningToHomeDoesNotReselectTheRetainedTab() {
        val home = component.childStack.active.instance as MainComponent.Child.HomeTab
        component.onTabClick(MainScreenTab.HOME)
        assertThat(home.reselections.value).isEqualTo(1L)
        component.onTabClick(MainScreenTab.EXPLORE)
        component.onTabClick(MainScreenTab.HOME)
        assertThat(component.childStack.active.instance).isEqualTo(home)
        assertThat(home.reselections.value).isEqualTo(1L)
        component.onTabClick(MainScreenTab.HOME)
        assertThat(home.reselections.value).isEqualTo(2L)
    }

    @Test
    fun emptyHomeOpensAccountSearchAndReturnsToTheSameTimeline() {
        val home = (component.childStack.active.instance as MainComponent.Child.HomeTab).component
        assertThat(home.homeTimeline.model.value.emptyPlaceholderVisible).isEqualTo(true)
        everySuspend { authorizedApi.search(any()) } returns com.sedsoftware.tackle.domain.model.Search(
            emptyList(), emptyList(), emptyList(),
        )
        component.onTabClick(MainScreenTab.EXPLORE)
        val previous = (component.childStack.active.instance as MainComponent.Child.ExploreTab).component.search
        previous.onTypeSelected(SearchType.STATUSES)
        previous.onQueryChanged("old post")
        previous.onSubmit()
        assertThat(previous.model.value.submitted).isEqualTo(true)
        component.onTabClick(MainScreenTab.HOME)
        home.onFindPeopleClick()
        val search = (component.childStack.active.instance as MainComponent.Child.ExploreTab).component.search
        assertThat(search.model.value.query).isEqualTo("")
        verifySuspend(exactly(1)) { authorizedApi.search(any()) }
        assertThat(search.model.value.type).isEqualTo(SearchType.ACCOUNTS)
        assertThat(search.model.value.submitted).isEqualTo(false)
        component.onTabClick(MainScreenTab.HOME)
        val returned = (component.childStack.active.instance as MainComponent.Child.HomeTab).component
        assertThat(returned.homeTimeline === home.homeTimeline).isEqualTo(true)
        verifySuspend(exactly(1)) { authorizedApi.getHomeTimeline(null, null, null, any()) }
        assertThat(componentOutput.contains(ComponentOutput.HomeTab.FindPeopleRequested)).isEqualTo(false)
    }

    @Test
    fun `click to EXPLORE tab should switch to TabExplore`() {
        // given
        // when
        component.onTabClick(MainScreenTab.EXPLORE)
        // then
        assertThat(component.childStack.active.instance).hasClass(MainComponent.Child.ExploreTab::class)
    }

    @Test
    fun `click to PUBLICATIONS tab should switch to TabPublications`() {
        // given
        // when
        component.onTabClick(MainScreenTab.PUBLICATIONS)
        // then
        assertThat(component.childStack.active.instance).hasClass(MainComponent.Child.PublicationsTab::class)
    }

    @Test
    fun `click to NOTIFICATIONS tab should switch to TabNotifications`() {
        everySuspend { authorizedApi.alerts(null, null, true) } returns AlertPage(emptyList(), null)
        everySuspend { authorizedApi.unreadAlerts(true) } returns 0
        everySuspend { authorizedApi.getMarker(MarkerTimeline.NOTIFICATIONS) } returns null
        everySuspend { authorizedApi.getFollowRequests(null) } returns AccountPage(emptyList(), "next")
        everySuspend { authorizedApi.getFollowRequests("next") } returns AccountPage(emptyList(), null)
        everySuspend { authorizedApi.getFollowRequestNotifications(null) } returns AccountPage(emptyList(), null)
        component.onTabClick(MainScreenTab.NOTIFICATIONS)
        val tab = (component.childStack.active.instance as MainComponent.Child.NotificationsTab).component
        assertThat(tab.section.value).isEqualTo(NotificationsTabComponent.Section.ALERTS)
        tab.onSectionClick(NotificationsTabComponent.Section.FOLLOW)
        assertThat(tab.model.value.hasMore).isEqualTo(true)
        tab.onLoadMore()
        assertThat(tab.model.value.hasMore).isEqualTo(false)
        tab.onSourceClick(true)
        assertThat(tab.model.value.notifications).isEqualTo(true)
        verifySuspend(exactly(1)) { authorizedApi.getFollowRequestNotifications(null) }
        assertThat(componentOutput.size).isEqualTo(0)
    }

    @Test
    fun pushTapLoadsAlertsOnceAndReturnsFromFollowRequestsToFreshAlerts() {
        everySuspend { authorizedApi.alerts(null, null, true) } returns AlertPage(emptyList(), null)
        everySuspend { authorizedApi.unreadAlerts(true) } returns 0
        everySuspend { authorizedApi.getMarker(MarkerTimeline.NOTIFICATIONS) } returns null
        everySuspend { authorizedApi.getFollowRequests(null) } returns AccountPage(emptyList(), null)
        component.openPushNotifications()
        val tab = (component.childStack.active.instance as MainComponent.Child.NotificationsTab).component
        tab.onSectionClick(NotificationsTabComponent.Section.FOLLOW)
        component.onTabClick(MainScreenTab.HOME)
        component.openPushNotifications()
        assertThat(component.childStack.active.instance).hasClass(MainComponent.Child.NotificationsTab::class)
        assertThat(tab.section.value).isEqualTo(NotificationsTabComponent.Section.ALERTS)
        verifySuspend(exactly(2)) { authorizedApi.alerts(null, null, true) }
        assertThat(componentOutput.size).isEqualTo(0)
    }

    @Test
    fun accountBlockReachesRetainedNotificationsTabWithoutNavigating() {
        val notifications = mock<NotificationsTabComponent>()
        every { notifications.onAccountBlocked("applicant") } returns Unit
        val tabs = MainComponentDefault(
            componentContext = DefaultComponentContext(lifecycle),
            mainComponentOutput = componentOutput::add,
            homeTabComponent = { _, _ -> mock<HomeTabComponent>() },
            exploreTabComponent = { _, _, _, _ -> error("Unexpected Explore") },
            publicationsTabComponent = { _, _, _ -> error("Unexpected Publications") },
            notificationsTabComponent = { _, _ -> notifications },
            profileTabComponent = { _, _ -> error("Unexpected Profile") },
        )
        tabs.onAccountBlocked("applicant")
        tabs.onTabClick(MainScreenTab.NOTIFICATIONS)
        tabs.onTabClick(MainScreenTab.HOME)
        tabs.onAccountBlocked("applicant")
        verify(exactly(1)) { notifications.onAccountBlocked("applicant") }
        assertThat(tabs.childStack.active.instance).hasClass(MainComponent.Child.HomeTab::class)
    }

    @Test
    fun profileOpensFiltersAndModeration() {
        val profile = component.openProfile()
        profile.onFiltersClick()
        profile.onModerationClick()
        assertThat(componentOutput).isEqualTo(
            listOf(ComponentOutput.ProfileTab.FiltersRequested, ComponentOutput.ProfileTab.ModerationRequested)
        )
    }

    @Test
    fun safetyChangesReloadHomeAndAllRetainedPublicTimelinesFromProfile() {
        everySuspend { authorizedApi.publicFeedAccess() } returns null
        everySuspend { authorizedApi.getPublicTimeline(any(), any(), null, null, null, null, any()) } returns StatusPage(emptyList(), null)
        component.onTabClick(MainScreenTab.PUBLICATIONS)
        val tab = (component.childStack.active.instance as MainComponent.Child.PublicationsTab).component
        val all = tab.childStack.active.instance as PublicationsTabComponent.Child.AllTimeline
        assertThat(all.component.model.value.timeline).isEqualTo(Timeline.Public(local = false, remote = false))
        tab.onLocalTabClick()
        val local = tab.childStack.active.instance as PublicationsTabComponent.Child.LocalTimeline
        assertThat(local.component.model.value.timeline).isEqualTo(Timeline.Public(local = true, remote = false))
        tab.onRemoteTabClick()
        val remote = tab.childStack.active.instance as PublicationsTabComponent.Child.RemoteTimeline
        assertThat(remote.component.model.value.timeline).isEqualTo(Timeline.Public(local = false, remote = true))
        tab.onAllTabClick()
        assertThat(tab.childStack.active.instance).isEqualTo(all)
        component.openProfile()
        component.refreshAfterSafetyChange()
        verifySuspend(exactly(2)) { authorizedApi.getHomeTimeline(null, null, null, any()) }
        verifySuspend(exactly(2)) { authorizedApi.getPublicTimeline(null, null, null, null, null, null, any()) }
        verifySuspend(exactly(2)) { authorizedApi.getPublicTimeline(true, null, null, null, null, null, any()) }
        verifySuspend(exactly(2)) { authorizedApi.getPublicTimeline(null, true, null, null, null, null, any()) }
        assertThat(component.childStack.active.instance).hasClass(MainComponent.Child.ProfileTab::class)
    }

    @Test
    fun profileRequestsEndorsementsForTheSignedInAccount() {
        component.openProfile().onEndorsementsClick()
        assertThat(componentOutput.single()).isEqualTo(ComponentOutput.ProfileTab.EndorsementsRequested)
    }

    @Test
    fun profileRequestsFeaturedTagsForTheSignedInAccount() {
        component.openProfile().onFeaturedTagsClick()
        assertThat(componentOutput.single()).isEqualTo(ComponentOutput.ProfileTab.FeaturedTagsRequested)
    }

    @Test
    fun profileOpensFollowedTagsOnOlderServersWithoutOfferingCollections() {
        val profile = component.openProfile()
        assertThat(profile.supportsCollections.value).isEqualTo(false)
        profile.onCollectionsClick()
        profile.onFollowedTagsClick()
        assertThat(componentOutput.single()).isEqualTo(ComponentOutput.ProfileTab.FollowedTagsRequested)
        everySuspend { authorizedApi.getEditableProfile(8) } returns EditableProfile(discoverable = true)
        profile.editor.onOpen()
        assertThat(profile.editor.model.value.supportsCollections).isEqualTo(false)
    }

    @Test
    fun profileOffersCollectionsAndExplainsConsentOnApiTen() {
        val version = 10
        everySuspend { database.getCachedInstanceInfo() } returns flowOf(Instance(config = Instance.Config(mastodonApiVersion = version)))
        everySuspend { authorizedApi.getProfileLocked(version) } returns false
        everySuspend { authorizedApi.getEditableProfile(version) } returns EditableProfile(discoverable = false)
        val profile = component.openProfile()
        assertThat(profile.supportsCollections.value).isEqualTo(true)
        profile.onCollectionsClick()
        assertThat(componentOutput.single()).isEqualTo(ComponentOutput.ProfileTab.CollectionsRequested)
        profile.editor.onOpen()
        assertThat(profile.editor.model.value.supportsCollections).isEqualTo(true)
        verifySuspend(exactly(0)) { authorizedApi.updateProfile(any(), any()) }
    }

    @Test
    fun profileOpensOwnAccountAndSubmitsOnlyValidAddresses() {
        val profile = component.openProfile()
        profile.onProfileClick()
        listOf("", "@", "x@@remote.example", "x@-remote.example", "two words", "https://remote.example/@x").forEach {
            assertThat(profile.onAddressSubmit(it)).isEqualTo(false)
        }
        assertThat(profile.onAddressSubmit("local_user")).isEqualTo(true)
        assertThat(profile.onAddressSubmit(" @x@remote.example ")).isEqualTo(true)
        assertThat(componentOutput).isEqualTo(
            listOf(
                ComponentOutput.ProfileTab.OwnProfileRequested,
                ComponentOutput.ProfileTab.AddressRequested("local_user"),
                ComponentOutput.ProfileTab.AddressRequested("x@remote.example"),
            )
        )
    }

    @Test
    fun `profile shows the current account and forwards confirmed logout`() {
        val profile = component.openProfile()
        assertThat(profile.accountLabel).isEqualTo("@alex@social.example")
        profile.onLogoutClick()
        assertThat(componentOutput.single()).isEqualTo(ComponentOutput.ProfileTab.LogoutRequested)
    }

    @Test
    fun approvalIgnoresUnchangedValueAndShowsServerResponse() {
        val profile = component.openProfile()
        assertThat(profile.approval.value).isEqualTo(Approval(locked = false))
        profile.onApprovalChange(false)
        verifySuspend(exactly(0)) { authorizedApi.updateProfileLocked(any(), any()) }

        everySuspend { authorizedApi.updateProfileLocked(8, true) } returns false
        profile.onApprovalChange(true)
        assertThat(profile.approval.value).isEqualTo(Approval(locked = false))
        verifySuspend(exactly(1)) { authorizedApi.updateProfileLocked(8, true) }
    }

    @Test
    fun approvalUsesLegacyEndpointsWhenInstanceCacheIsEmpty() {
        everySuspend { database.getCachedInstanceInfo() } returns flow { throw NoSuchElementException() }
        everySuspend { authorizedApi.getProfileLocked(null) } returns false
        everySuspend { authorizedApi.updateProfileLocked(null, true) } returns true

        val profile = component.openProfile()
        assertThat(profile.supportsCollections.value).isEqualTo(false)
        assertThat(profile.approval.value).isEqualTo(Approval(locked = false))
        profile.onApprovalChange(true)
        assertThat(profile.approval.value).isEqualTo(Approval(locked = true))
    }

    @Test
    fun approvalRetriesLoadAndSaveWithoutApiVersion() {
        everySuspend { database.getCachedInstanceInfo() } returns flowOf(Instance("social.example"))
        val loadFailure = IllegalStateException("load")
        everySuspend { authorizedApi.getProfileLocked(null) } throws loadFailure
        val profile = component.openProfile()
        assertThat(profile.approval.value).isEqualTo(Approval(failed = true))
        profile.onApprovalChange(false)
        verifySuspend(exactly(0)) { authorizedApi.updateProfileLocked(any(), any()) }

        everySuspend { authorizedApi.getProfileLocked(null) } returns true
        profile.onApprovalRetry()
        assertThat(profile.approval.value).isEqualTo(Approval(locked = true))

        val saveFailure = IllegalStateException("save")
        everySuspend { authorizedApi.updateProfileLocked(null, false) } throws saveFailure
        profile.onApprovalChange(false)
        assertThat(profile.approval.value).isEqualTo(Approval(locked = true, failed = true))
        // Coroutine stack recovery can wrap exceptions at the request context boundary.
        val failures = componentOutput.map { (it as ComponentOutput.Common.ErrorCaught).throwable }
        assertThat(failures.map { it::class to it.message }).isEqualTo(
            listOf(loadFailure, saveFailure).map { it::class to it.message }
        )
        everySuspend { authorizedApi.updateProfileLocked(null, false) } returns false
        profile.onApprovalRetry()
        profile.onApprovalRetry()
        assertThat(profile.approval.value).isEqualTo(Approval(locked = false))
        verifySuspend(exactly(2)) { authorizedApi.updateProfileLocked(null, false) }
    }

    @Test
    fun capturedActionsCannotLeaveTheCurrentTabOrWriteAfterAnAccountSwitch() {
        val profile = component.openProfile()
        component.onTabClick(MainScreenTab.HOME)
        profile.onLogoutClick()
        profile.onProfileClick()
        assertThat(profile.onAddressSubmit("alex")).isEqualTo(false)
        component.openProfile()
        val pending = CompletableDeferred<Instance>()
        everySuspend { database.getCachedInstanceInfo() } returns flow { emit(pending.await()) }
        profile.onApprovalChange(true)
        every { settings.ownId } returns "replacement"
        pending.complete(instance)
        profile.onApprovalRetry()
        profile.onFollowedTagsClick()
        profile.onLogoutClick()
        verifySuspend(exactly(0)) { authorizedApi.updateProfileLocked(any(), any()) }
        assertThat(componentOutput.isEmpty()).isEqualTo(true)
        assertThat(profile.approval.value.locked).isEqualTo(false)
    }

    @Test
    fun approvalBlocksDuplicateSavesAndReloadsForNewComponent() {
        val profile = component.openProfile()
        val pending = CompletableDeferred<Instance>()
        everySuspend { database.getCachedInstanceInfo() } returns flow { emit(pending.await()) }
        everySuspend { authorizedApi.updateProfileLocked(8, true) } returns true
        profile.onApprovalChange(true)
        assertThat(profile.approval.value.busy).isEqualTo(true)
        profile.onApprovalChange(true)
        profile.onApprovalRetry()
        pending.complete(instance)
        assertThat(profile.approval.value).isEqualTo(Approval(locked = true))
        verifySuspend(exactly(1)) { authorizedApi.updateProfileLocked(8, true) }

        everySuspend { authorizedApi.getProfileLocked(8) } returns true
        val reopened = createComponent().openProfile()
        assertThat(reopened.approval.value).isEqualTo(Approval(locked = true))
        verifySuspend(exactly(2)) { authorizedApi.getProfileLocked(8) }
    }

    @Test
    fun editorOnlyChangesDiscoverabilityWhenExplicitlySelectedAndReloadsOnOpen() {
        val original = EditableProfile(displayName = "Alex", discoverable = null)
        val updated = original.copy(discoverable = false)
        val editor = component.openProfile().editor
        verifySuspend(exactly(0)) { authorizedApi.getEditableProfile(any()) }
        everySuspend { authorizedApi.getEditableProfile(8) } returns original
        editor.onOpen()
        assertThat(editor.model.value.profile).isEqualTo(original)
        editor.onSave()
        verifySuspend(exactly(0)) { authorizedApi.updateProfile(any(), any()) }

        editor.onChange(updated)
        assertThat(editor.model.value.dirty).isEqualTo(true)
        everySuspend { authorizedApi.updateProfile(8, ProfileUpdate(discoverable = false)) } returns Unit
        everySuspend { authorizedApi.getEditableProfile(8) } returns updated
        editor.onSave()
        assertThat(editor.model.value.saved).isEqualTo(true)
        assertThat(editor.model.value.dirty).isEqualTo(false)
        editor.onClose()
        assertThat(editor.model.value.open).isEqualTo(false)
        editor.onOpen()
        assertThat(editor.model.value.profile).isEqualTo(updated)
        verifySuspend(exactly(3)) { authorizedApi.getEditableProfile(8) }
        verifySuspend(exactly(0)) { authorizedApi.updateProfileLocked(any(), any()) }
    }

    @Test
    fun editorRetriesLegacyLoadAndKeepsDraftUntilSaveSucceeds() {
        everySuspend { database.getCachedInstanceInfo() } returns flowOf(Instance(version = "4.2.0"))
        everySuspend { authorizedApi.getProfileLocked(null) } returns false
        val original = EditableProfile(displayName = "Alex", note = "Old", discoverable = true)
        val fields = listOf(ProfileField("Website", "https://example.org"))
        val draft = original.copy(displayName = "Alex Smith", note = "", fields = fields)
        val update = ProfileUpdate(displayName = draft.displayName, note = "", fields = fields)
        val loadFailure = IllegalStateException("load")
        val saveFailure = IllegalStateException("save")
        everySuspend { authorizedApi.getEditableProfile(null) } throws loadFailure
        val editor = component.openProfile().editor
        editor.onOpen()
        assertThat(editor.model.value.failed).isEqualTo(true)
        everySuspend { authorizedApi.getEditableProfile(null) } returns original
        editor.onRetry()
        assertThat(editor.model.value.profile).isEqualTo(original)
        everySuspend { authorizedApi.updateProfile(null, update) } throws saveFailure
        editor.onChange(draft)
        editor.onSave()
        assertThat(editor.model.value.failed).isEqualTo(true)
        assertThat(editor.model.value.profile).isEqualTo(draft)
        assertThat(editor.model.value.dirty).isEqualTo(true)
        assertThat(componentOutput.isEmpty()).isEqualTo(true)
        everySuspend { authorizedApi.updateProfile(null, update) } returns Unit
        everySuspend { authorizedApi.getEditableProfile(null) } returns draft
        editor.onRetry()
        editor.onRetry()
        assertThat(editor.model.value.saved).isEqualTo(true)
        assertThat(editor.model.value.failed).isEqualTo(false)
        verifySuspend(exactly(2)) { authorizedApi.updateProfile(null, update) }
        editor.onClose()
        editor.onOpen()
        assertThat(editor.model.value.profile).isEqualTo(draft)
    }

    @Test
    fun editorIgnoresConcurrentSavesAndReadsServerNormalizedResult() {
        val original = EditableProfile(fields = listOf(ProfileField("Website", "https://example.org")))
        everySuspend { authorizedApi.getEditableProfile(8) } returns original
        val editor = component.openProfile().editor
        editor.onOpen()
        val draft = original.copy(note = "Hello ", fields = emptyList())
        val confirmed = draft.copy(note = "Hello")
        val pending = CompletableDeferred<Instance>()
        everySuspend { database.getCachedInstanceInfo() } returns flow { emit(pending.await()) }
        everySuspend { authorizedApi.updateProfile(8, ProfileUpdate(note = draft.note, fields = emptyList())) } returns Unit
        everySuspend { authorizedApi.getEditableProfile(8) } returns confirmed
        editor.onChange(draft)
        editor.onSave()
        assertThat(editor.model.value.busy).isEqualTo(true)
        editor.onClose()
        assertThat(editor.model.value.open).isEqualTo(true)
        editor.onSave()
        editor.onRetry()
        pending.complete(instance)
        assertThat(editor.model.value.profile).isEqualTo(confirmed)
        assertThat(editor.model.value.busy).isEqualTo(false)
        verifySuspend(exactly(1)) { authorizedApi.updateProfile(any(), any()) }
    }

    @Test
    fun lostProfileReceiptReconcilesOnlyChangedFieldsBeforeAnyNewWrite() {
        val editor = component.openProfile().editor
        val original = EditableProfile(displayName = "Old", note = "Before")
        everySuspend { authorizedApi.getEditableProfile(8) } returns original
        editor.onOpen()
        editor.onChange(original.copy(displayName = "New", note = "Draft"))
        val lost = com.sedsoftware.tackle.domain.TackleException.NetworkException(IllegalStateException())
        everySuspend { authorizedApi.updateProfile(8, any()) } throws lost
        everySuspend { authorizedApi.getEditableProfile(8) } throws lost
        editor.onSave()
        assertThat(editor.model.value.checkingReceipt).isEqualTo(true)
        assertThat(editor.model.value.dirty).isEqualTo(true)
        editor.onSave()
        val server = original.copy(displayName = "New", discoverable = true)
        everySuspend { authorizedApi.getEditableProfile(8) } returns server
        editor.onRetry()
        assertThat(editor.model.value.profile).isEqualTo(server.copy(note = "Draft"))
        assertThat(editor.model.value.readOnly).isEqualTo(false)
        verifySuspend(exactly(1)) { authorizedApi.updateProfile(any(), any()) }
        everySuspend { authorizedApi.getEditableProfile(8) } returns server.copy(note = "Draft")
        editor.onRetry()
        verifySuspend(exactly(1)) { authorizedApi.updateProfile(8, ProfileUpdate(note = "Draft")) }
        assertThat(editor.model.value.saved).isEqualTo(true)
        assertThat(editor.model.value.dirty).isEqualTo(false)
    }

    @Test
    fun editorRetriesReadWithoutRepeatingSuccessfulDeletion() {
        val original = EditableProfile(avatar = "https://example.org/avatar.jpg")
        everySuspend { authorizedApi.getEditableProfile(8) } returns original
        val editor = component.openProfile().editor
        editor.onOpen()
        assertThat(editor.model.value.canDelete).isEqualTo(true)
        editor.onChange(original.copy(note = "draft"))
        editor.onDelete(ProfileImage.AVATAR)
        verifySuspend(exactly(0)) { authorizedApi.deleteProfileImage(any()) }
        editor.onChange(original)
        everySuspend { authorizedApi.deleteProfileImage(ProfileImage.AVATAR) } returns Unit
        everySuspend { authorizedApi.getEditableProfile(8) } throws IllegalStateException("refresh")
        editor.onDelete(ProfileImage.AVATAR)
        assertThat(editor.model.value.failed).isEqualTo(true)
        assertThat(editor.model.value.refreshFailed).isEqualTo(true)
        assertThat(editor.model.value.profile).isEqualTo(original)
        val confirmed = original.copy(avatar = "", avatarStatic = "")
        everySuspend { authorizedApi.getEditableProfile(8) } returns confirmed
        editor.onRetry()
        assertThat(editor.model.value.profile).isEqualTo(confirmed)
        assertThat(editor.model.value.failed).isEqualTo(false)
        verifySuspend(exactly(1)) { authorizedApi.deleteProfileImage(ProfileImage.AVATAR) }
        verify(exactly(1)) { settings.ownAvatar = "" }
    }

    @Test
    fun editorAllowsImageDeletionOnlyFromMastodon42AndRetriesFailedDeletion() {
        val original = EditableProfile(header = "https://example.org/header.jpg")
        everySuspend { database.getCachedInstanceInfo() } returns flowOf(Instance(version = "4.1.9"))
        everySuspend { authorizedApi.getProfileLocked(null) } returns false
        everySuspend { authorizedApi.getEditableProfile(null) } returns original
        val editor = component.openProfile().editor
        editor.onOpen()
        assertThat(editor.model.value.canDelete).isEqualTo(false)
        editor.onDelete(ProfileImage.HEADER)
        verifySuspend(exactly(0)) { authorizedApi.deleteProfileImage(any()) }
        editor.onClose()
        everySuspend { database.getCachedInstanceInfo() } returns flowOf(Instance(version = "4.2.0"))
        editor.onOpen()
        assertThat(editor.model.value.canDelete).isEqualTo(true)
        everySuspend { authorizedApi.deleteProfileImage(ProfileImage.HEADER) } throws IllegalStateException("delete")
        editor.onDelete(ProfileImage.HEADER)
        assertThat(editor.model.value.failed).isEqualTo(true)
        assertThat(editor.model.value.profile).isEqualTo(original)
        everySuspend { authorizedApi.deleteProfileImage(ProfileImage.HEADER) } returns Unit
        everySuspend { authorizedApi.getEditableProfile(null) } returns original.copy(header = "")
        editor.onRetry()
        assertThat(editor.model.value.profile?.header).isEqualTo("")
        verifySuspend(exactly(2)) { authorizedApi.deleteProfileImage(ProfileImage.HEADER) }
    }

    @Test
    fun editorCanKeepOrDiscardUnsavedChangesWithoutSendingThem() {
        everySuspend { database.getCachedInstanceInfo() } returns flow { throw NoSuchElementException() }
        everySuspend { authorizedApi.getProfileLocked(null) } returns false
        val original = EditableProfile(note = "Original")
        everySuspend { authorizedApi.getEditableProfile(null) } returns original
        val editor = component.openProfile().editor
        editor.onOpen()
        assertThat(editor.model.value.canDelete).isEqualTo(false)
        val draft = original.copy(note = "Draft")
        editor.onChange(draft)
        editor.onClose()
        assertThat(editor.model.value.confirmDiscard).isEqualTo(true)
        editor.onKeepEditing()
        assertThat(editor.model.value.confirmDiscard).isEqualTo(false)
        assertThat(editor.model.value.profile).isEqualTo(draft)
        editor.onClose()
        editor.onDiscard()
        assertThat(editor.model.value.open).isEqualTo(false)
        editor.onOpen()
        assertThat(editor.model.value.profile).isEqualTo(original)
        verifySuspend(exactly(0)) { authorizedApi.updateProfile(any(), any()) }
    }

    @Test
    fun editorRespectsInstanceFieldLimitAndPreservesStaticAvatar() {
        val config = instance.config.copy(accounts = Instance.Config.Accounts(maxProfileFields = 1))
        everySuspend { database.getCachedInstanceInfo() } returns flowOf(instance.copy(config = config))
        val original = EditableProfile(avatar = "animated.gif", avatarStatic = "static.png")
        everySuspend { authorizedApi.getEditableProfile(8) } returns original
        val editor = component.openProfile().editor
        editor.onOpen()
        verify(exactly(1)) { settings.ownAvatar = "static.png" }
        assertThat(editor.model.value.maxFields).isEqualTo(1)
        val oneField = original.copy(fields = listOf(ProfileField("Website", "https://example.org")))
        editor.onChange(oneField)
        editor.onChange(oneField.copy(fields = oneField.fields + ProfileField("City", "Paris")))
        assertThat(editor.model.value.profile).isEqualTo(oneField)
    }

    @Test
    fun editorUploadsBothImagesAndRefreshesCachedAvatarAfterRetry() {
        val original = EditableProfile()
        val withAvatar = EditableProfile(avatar = "https://example.org/photo.jpg")
        val withBoth = withAvatar.copy(header = "https://example.org/header.jpg")
        val avatar = PlatformFileWrapper("photo.jpg", "jpg", "", "image/jpeg", 4L, "4 B") { ByteArray(4) }
        val header = avatar.copy(name = "header.jpg")
        everySuspend { authorizedApi.getEditableProfile(8) } returns original
        val editor = component.openProfile().editor
        editor.onOpen()
        editor.onChange(original.copy(note = "draft"))
        editor.onUploadWrapped(ProfileImage.AVATAR, avatar)
        verifySuspend(exactly(0)) { authorizedApi.uploadProfileImage(any(), any(), any()) }
        editor.onChange(original)
        everySuspend { authorizedApi.uploadProfileImage(8, ProfileImage.AVATAR, avatar) } throws IllegalStateException("upload")
        editor.onUploadWrapped(ProfileImage.AVATAR, avatar)
        assertThat(editor.model.value.failed).isEqualTo(true)
        assertThat(editor.model.value.profile).isEqualTo(original)
        everySuspend { authorizedApi.uploadProfileImage(8, ProfileImage.AVATAR, avatar) } returns Unit
        everySuspend { authorizedApi.getEditableProfile(8) } returns withAvatar
        editor.onRetry()
        assertThat(editor.model.value.profile).isEqualTo(withAvatar)
        verify(exactly(1)) { settings.ownAvatar = withAvatar.avatar }
        everySuspend { authorizedApi.uploadProfileImage(8, ProfileImage.HEADER, header) } returns Unit
        everySuspend { authorizedApi.getEditableProfile(8) } returns withBoth
        editor.onUploadWrapped(ProfileImage.HEADER, header)
        assertThat(editor.model.value.profile).isEqualTo(withBoth)
        verifySuspend(exactly(2)) { authorizedApi.uploadProfileImage(8, ProfileImage.AVATAR, avatar) }
        verifySuspend(exactly(1)) { authorizedApi.uploadProfileImage(8, ProfileImage.HEADER, header) }
    }

    private fun MainComponent.openProfile(): ProfileTabComponent {
        onTabClick(MainScreenTab.PROFILE)
        return (childStack.active.instance as MainComponent.Child.ProfileTab).component
    }

    override fun createComponent(): MainComponent =
        MainComponentDefault(
            componentContext = DefaultComponentContext(lifecycle),
            storeFactory = DefaultStoreFactory(),
            authorizedApi = authorizedApi,
            discoveryApi = mock(),
            database = database,
            settings = settings,
            platformTools = platformTools,
            dispatchers = testDispatchers,
            mainOutput = { componentOutput.add(it) }
        )
}
