package com.sedsoftware.tackle.main.integration

import com.sedsoftware.tackle.discover.discovery.domain.DiscoveryPrivacy
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent.Section
import com.sedsoftware.tackle.domain.model.AccountCollection
import com.sedsoftware.tackle.domain.api.DiscoveryApi
import kotlinx.coroutines.flow.firstOrNull
import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.childContext
import com.arkivanov.decompose.router.stack.ChildStack
import com.arkivanov.decompose.router.stack.StackNavigation
import com.arkivanov.decompose.router.stack.active
import com.arkivanov.decompose.router.stack.bringToFront
import com.arkivanov.decompose.router.stack.childStack
import com.arkivanov.decompose.router.stack.pop
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.lifecycle.Lifecycle
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.main.domain.StatusSession
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.TackleDatabase
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.api.TacklePlatformTools
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.explore.ExploreTabComponent
import com.sedsoftware.tackle.explore.integration.ExploreTabComponentDefault
import com.sedsoftware.tackle.home.HomeTabComponent
import com.sedsoftware.tackle.home.integration.HomeTabComponentDefault
import com.sedsoftware.tackle.main.MainComponent
import com.sedsoftware.tackle.main.MainComponent.Child
import com.sedsoftware.tackle.main.gateway.NotificationsComponentApi
import com.sedsoftware.tackle.main.gateway.ProfileComponentApi
import com.sedsoftware.tackle.main.gateway.StatusComponentApi
import com.sedsoftware.tackle.main.gateway.StatusComponentSettings
import com.sedsoftware.tackle.main.gateway.StatusComponentTools
import com.sedsoftware.tackle.main.model.MainScreenTab
import com.sedsoftware.tackle.notifications.NotificationsTabComponent
import com.sedsoftware.tackle.notifications.ProfileFollowRequestsComponent
import com.sedsoftware.tackle.notifications.integration.FollowRequestsComponentDefault
import com.sedsoftware.tackle.notifications.integration.NotificationsTabComponentDefault
import com.sedsoftware.tackle.profile.ProfileTabComponent
import com.sedsoftware.tackle.profile.integration.ProfileTabComponentDefault
import com.sedsoftware.tackle.publications.PublicationsTabComponent
import com.sedsoftware.tackle.publications.integration.PublicationsTabComponentDefault
import com.sedsoftware.tackle.search.SearchApi
import com.sedsoftware.tackle.search.SearchType
import com.sedsoftware.tackle.statuslist.StatusListComponent
import kotlinx.serialization.Serializable

class MainComponentDefault internal constructor(
    private val componentContext: ComponentContext,
    private val mainComponentOutput: (ComponentOutput) -> Unit,
    private val homeTabComponent: (ComponentContext, (ComponentOutput) -> Unit) -> HomeTabComponent,
    private val exploreTabComponent: (ComponentContext, Section, DiscoveryPrivacy, (ComponentOutput) -> Unit) -> ExploreTabComponent,
    private val publicationsTabComponent: (ComponentContext, () -> Unit, (ComponentOutput) -> Unit) -> PublicationsTabComponent,
    private val notificationsTabComponent: (ComponentContext, (ComponentOutput) -> Unit) -> NotificationsTabComponent,
    private val profileTabComponent: (ComponentContext, (ComponentOutput) -> Unit) -> ProfileTabComponent,
    private val profileRequests: ((ComponentContext) -> ProfileFollowRequestsComponent)? = null,
) : MainComponent, ComponentContext by componentContext {

    constructor(
        componentContext: ComponentContext,
        storeFactory: StoreFactory,
        authorizedApi: AuthorizedApi,
        discoveryApi: DiscoveryApi,
        database: TackleDatabase,
        settings: TackleSettings,
        platformTools: TacklePlatformTools,
        dispatchers: TackleDispatchers,
        statusSession: StatusSession = StatusSession(),
        mainOutput: (ComponentOutput) -> Unit,
    ) : this(
        componentContext = componentContext,
        mainComponentOutput = mainOutput,
        homeTabComponent = { childContext, componentOutput ->
            HomeTabComponentDefault(
                componentContext = childContext,
                storeFactory = storeFactory,
                api = StatusComponentApi(authorizedApi, database, statusSession),
                settings = StatusComponentSettings(settings),
                tools = StatusComponentTools(platformTools),
                dispatchers = dispatchers,
                output = componentOutput,
            )
        },
        exploreTabComponent = { childContext, section, privacy, componentOutput ->
            val server = settings.domainNormalized
            val owner = settings.ownId
            val token = settings.token
            ExploreTabComponentDefault(
                initialSection = section,
                privacy = privacy,
                searchSessionActive = {
                    statusSession.isCurrent() && server == settings.domainNormalized && owner == settings.ownId && token == settings.token
                },
                componentContext = childContext,
                storeFactory = storeFactory,
                api = SearchApi(authorizedApi::search),
                discoveryApi = discoveryApi,
                apiVersion = { database.getCachedInstanceInfo().firstOrNull()?.config?.mastodonApiVersion },
                dispatchers = dispatchers,
                output = { event ->
                    if (event !is ComponentOutput.SingleStatus || childContext.lifecycle.state == Lifecycle.State.RESUMED) {
                        componentOutput(event)
                    }
                },
            )
        },
        publicationsTabComponent = { childContext, trending, componentOutput ->
            PublicationsTabComponentDefault(
                sessionActive = statusSession::isCurrent,
                openTrendingPosts = trending,
                componentContext = childContext,
                storeFactory = storeFactory,
                api = StatusComponentApi(authorizedApi, database, statusSession),
                settings = StatusComponentSettings(settings),
                tools = StatusComponentTools(platformTools),
                dispatchers = dispatchers,
                output = componentOutput,
            )
        },
        notificationsTabComponent = { childContext, componentOutput ->
            NotificationsTabComponentDefault(
                queueContext = componentContext,
                revisions = (settings as? com.sedsoftware.tackle.domain.api.SessionRevisionSource)?.sessionRevision,
                api = NotificationsComponentApi(authorizedApi),
                alertsApi = authorizedApi,
                statusApi = StatusComponentApi(authorizedApi, database, statusSession),
                settings = StatusComponentSettings(settings),
                tools = StatusComponentTools(platformTools),
                session = { "${settings.domainNormalized}|${settings.ownId}|${settings.token}" },
                dispatchers = dispatchers,
                componentContext = childContext,
                storeFactory = storeFactory,
                output = componentOutput,
            )
        },
        profileRequests = { context ->
            FollowRequestsComponentDefault(
                componentContext = context.childContext("Follow requests"),
                queueContext = componentContext,
                revisions = (settings as? com.sedsoftware.tackle.domain.api.SessionRevisionSource)?.sessionRevision,
                storeFactory = storeFactory,
                api = NotificationsComponentApi(authorizedApi),
                owner = statusSession,
                session = { "${settings.domainNormalized}|${settings.ownId}|${settings.token}" },
                dispatchers = dispatchers,
                output = mainOutput,
            )
        },
        profileTabComponent = { childContext, componentOutput ->
            val gateway = ProfileComponentApi(authorizedApi, database, settings)
            ProfileTabComponentDefault(
                current = gateway::current,
                revisions = gateway.revisions,
                componentContext = childContext,
                storeFactory = storeFactory,
                api = gateway,
                dispatchers = dispatchers,
                accountLabel = "@${settings.ownUsername}@${settings.domainShort}",
                output = componentOutput,
            )
        },
    )

    private val discoveryPrivacy = DiscoveryPrivacy()
    private val navigation: StackNavigation<Config> = StackNavigation()

    private val stack: Value<ChildStack<Config, Child>> =
        childStack(
            source = navigation,
            serializer = Config.serializer(),
            initialConfiguration = Config.HomeTab,
            handleBackButton = true,
            childFactory = ::createChild,
        )

    override val childStack: Value<ChildStack<*, Child>> = stack

    override fun onTabClick(tab: MainScreenTab) {
        // The shortcut is one Explore visit above Publications. Leaving it restores normal
        // tab history, including any previous query, filter, results and scroll position.
        if (stack.active.configuration == Config.TrendingPosts) {
            if (tab == MainScreenTab.EXPLORE) return
            navigation.pop()
        }
        when (tab) {
            MainScreenTab.HOME -> {
                val home = stack.active.instance as? Child.HomeTab
                if (home == null) navigation.bringToFront(Config.HomeTab) else home.reselect()
            }
            MainScreenTab.EXPLORE -> navigation.bringToFront(Config.ExploreTab)
            MainScreenTab.PUBLICATIONS -> navigation.bringToFront(Config.PublicationsTab)
            MainScreenTab.NOTIFICATIONS -> navigation.bringToFront(Config.NotificationsTab)
            MainScreenTab.PROFILE -> navigation.bringToFront(Config.ProfileTab)
        }
    }

    override fun openPushNotifications() {
        // A new tab loads automatically. Refresh a retained list without changing its filters.
        val retained = notifications
        retained?.onSectionClick(NotificationsTabComponent.Section.ALERTS)
        onTabClick(MainScreenTab.NOTIFICATIONS)
        retained?.alerts?.refresh()
    }

    override fun onCollectionChanged(id: String, collection: AccountCollection?) {
        exploreTabs.forEach { it.search.onCollectionChanged(id, collection) }
    }

    override fun onAccountBlocked(accountId: String) {
        invalidateExplore()
        notifications?.onAccountBlocked(accountId) ?: stack.value.items.firstNotNullOfOrNull {
            (it.instance as? Child.ProfileTab)?.followRequests
        }?.onAccountBlocked(accountId)
    }

    override fun reloadHomeAfterListChange() {
        // A gap refresh would retain posts that are now exclusive to a list.
        stack.value.items.forEach { entry ->
            (entry.instance as? Child.HomeTab)?.component?.homeTimeline?.refreshAfterSafetyChange()
        }
    }

    private fun invalidateExplore() {
        discoveryPrivacy.resetRestrictions()
        exploreTabs.forEach {
            it.search.invalidateResults()
            it.discovery.invalidateResults()
        }
    }

    private val exploreTabs: List<ExploreTabComponent>
        get() = stack.value.items.mapNotNull { (it.instance as? Child.ExploreTab)?.component }

    private val notifications: NotificationsTabComponent?
        get() = stack.value.items.firstNotNullOfOrNull { (it.instance as? Child.NotificationsTab)?.component }

    override fun refreshAfterSafetyChange() {
        notifications?.alerts?.refreshAfterSafetyChange()
        notifications?.alertRequests?.onDetailsDismiss()
        invalidateExplore()
        forEachTimeline { it.refreshAfterSafetyChange() }
    }

    override fun removeStatus(statusId: String) {
        discoveryPrivacy.remove(statusId)
        notifications?.alerts?.removeStatus(statusId)
        exploreTabs.forEach {
            it.search.removeStatus(statusId)
            it.discovery.removeStatus(statusId)
        }
        forEachTimeline { it.removeStatus(statusId) }
    }

    override fun updateStatus(status: Status) {
        notifications?.alerts?.updateStatus(status)
        exploreTabs.forEach {
            it.search.updateStatus(status)
            it.discovery.updateStatus(status)
        }
        forEachTimeline { it.updateStatus(status) }
    }

    private fun forEachTimeline(action: (StatusListComponent) -> Unit) {
        stack.value.items.forEach { entry ->
            when (val tab = entry.instance) {
                is Child.HomeTab -> action(tab.component.homeTimeline)
                is Child.PublicationsTab -> tab.component.forEachTimeline(action)
                else -> Unit
            }
        }
    }

    private fun PublicationsTabComponent.forEachTimeline(action: (StatusListComponent) -> Unit) {
        childStack.value.items.forEach { action(it.instance.component) }
    }

    override fun showCreatedStatus(status: Status) {
        (stack.active.instance as? Child.HomeTab)?.component?.showCreatedStatus(status)
    }

    private fun onHomeOutput(output: ComponentOutput) {
        if (output == ComponentOutput.HomeTab.FindPeopleRequested) {
            onTabClick(MainScreenTab.EXPLORE)
            (stack.active.instance as? Child.ExploreTab)?.component?.search?.apply {
                // Selecting a new type resubmits an existing search. Start a fresh people search.
                onQueryChanged("")
                onTypeSelected(SearchType.ACCOUNTS)
            }
        } else {
            mainComponentOutput(output)
        }
    }

    private fun createChild(config: Config, componentContext: ComponentContext): Child =
        when (config) {
            is Config.HomeTab -> Child.HomeTab(homeTabComponent(componentContext, ::onHomeOutput))
            Config.ExploreTab, Config.TrendingPosts -> {
                val section = if (config == Config.TrendingPosts) Section.Posts else Section.Tags
                Child.ExploreTab(exploreTabComponent(componentContext, section, discoveryPrivacy, mainComponentOutput))
            }
            Config.PublicationsTab -> Child.PublicationsTab(
                publicationsTabComponent(componentContext, { navigation.bringToFront(Config.TrendingPosts) }, mainComponentOutput),
            )
            is Config.NotificationsTab -> Child.NotificationsTab(notificationsTabComponent(componentContext, mainComponentOutput))
            is Config.ProfileTab -> Child.ProfileTab(
                profileTabComponent(componentContext, mainComponentOutput), profileRequests?.invoke(componentContext),
            )
        }

    @Serializable
    private sealed interface Config {

        @Serializable
        data object HomeTab : Config

        @Serializable
        data object ExploreTab : Config

        @Serializable
        data object TrendingPosts : Config

        @Serializable
        data object PublicationsTab : Config

        @Serializable
        data object NotificationsTab : Config

        @Serializable
        data object ProfileTab : Config
    }
}
