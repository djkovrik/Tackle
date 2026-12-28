package com.sedsoftware.tackle.root.integration

import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.domain.api.DiscoveryApi
import com.sedsoftware.tackle.domain.api.CollectionsApi
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent.Section
import com.sedsoftware.tackle.discover.discovery.integration.DiscoveryComponentDefault
import com.sedsoftware.tackle.discover.collections.CollectionsComponent
import com.sedsoftware.tackle.discover.collections.integration.CollectionsComponentDefault
import com.sedsoftware.tackle.domain.model.QuoteTarget
import com.sedsoftware.tackle.quotes.integration.QuotesComponentDefault
import com.sedsoftware.tackle.root.gateway.QuotesApi
import com.arkivanov.decompose.Cancellation
import com.arkivanov.essenty.backhandler.BackCallback
import com.sedsoftware.tackle.root.PrivacyComponent
import com.sedsoftware.tackle.profile.preferences.PreferencesComponent
import com.arkivanov.decompose.ComponentContext
import com.sedsoftware.tackle.main.MainComponent
import com.arkivanov.decompose.childContext
import com.sedsoftware.tackle.profile.preferences.integration.PreferencesComponentDefault
import com.sedsoftware.tackle.root.gateway.PreferencesAdapter
import com.arkivanov.decompose.router.slot.ChildSlot
import com.arkivanov.decompose.router.slot.SlotNavigation
import com.arkivanov.decompose.router.slot.activate
import com.arkivanov.decompose.router.slot.childSlot
import com.arkivanov.decompose.router.slot.dismiss
import com.arkivanov.decompose.router.stack.ChildStack
import com.arkivanov.decompose.router.stack.StackNavigation
import com.arkivanov.essenty.statekeeper.SerializableContainer
import com.arkivanov.essenty.statekeeper.consumeRequired
import com.arkivanov.essenty.instancekeeper.InstanceKeeper
import com.arkivanov.essenty.instancekeeper.getOrCreate
import com.arkivanov.decompose.router.stack.active
import com.arkivanov.decompose.router.stack.childStack
import com.arkivanov.decompose.router.stack.pop
import com.arkivanov.decompose.router.stack.pushNew
import com.arkivanov.decompose.router.stack.pushToFront
import com.arkivanov.decompose.router.stack.replaceAll
import com.arkivanov.decompose.router.stack.replaceCurrent
import com.arkivanov.decompose.value.Value
import com.arkivanov.decompose.value.operator.map
import com.arkivanov.essenty.lifecycle.Lifecycle
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.sedsoftware.tackle.auth.AuthComponent
import com.sedsoftware.tackle.auth.integration.AuthComponentDefault
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.MediaSource
import com.sedsoftware.tackle.root.integration.RootComponentDefault.Config
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.TackleExceptionHandler
import com.sedsoftware.tackle.main.domain.StatusSession
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.OAuthApi
import com.sedsoftware.tackle.domain.api.TackleDatabase
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.api.TacklePlatformTools
import com.sedsoftware.tackle.domain.api.SessionRevisionSource
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.api.UnauthorizedApi
import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.ReplyTarget
import com.sedsoftware.tackle.domain.model.ScheduledStatus
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.type.ProfileSection
import com.sedsoftware.tackle.domain.model.type.Timeline
import com.sedsoftware.tackle.editor.EditComponent
import com.sedsoftware.tackle.editor.integration.EditComponentDefault
import com.sedsoftware.tackle.root.gateway.EditComponentApi
import com.sedsoftware.tackle.editor.EditorComponent
import com.sedsoftware.tackle.editor.integration.EditorComponentDefault
import com.sedsoftware.tackle.main.gateway.StatusComponentApi
import com.sedsoftware.tackle.main.gateway.StatusComponentSettings
import com.sedsoftware.tackle.main.gateway.StatusComponentTools
import com.sedsoftware.tackle.main.integration.MainComponentDefault
import com.sedsoftware.tackle.main.viewmedia.ViewMediaComponent
import com.sedsoftware.tackle.main.viewmedia.integration.ViewMediaComponentDefault
import com.sedsoftware.tackle.root.HistoryComponent
import com.sedsoftware.tackle.root.ListsComponent
import com.sedsoftware.tackle.root.ReactionsComponent
import com.sedsoftware.tackle.root.RootComponent
import com.sedsoftware.tackle.root.WindowClose
import com.sedsoftware.tackle.root.RootComponent.Child
import com.sedsoftware.tackle.root.gateway.ScheduledComponentApi
import com.sedsoftware.tackle.root.gateway.ThreadComponentApi
import com.sedsoftware.tackle.root.gateway.auth.AuthComponentApi
import com.sedsoftware.tackle.root.gateway.auth.AuthComponentDatabase
import com.sedsoftware.tackle.root.gateway.auth.AuthComponentSettings
import com.sedsoftware.tackle.root.gateway.auth.AuthComponentTools
import com.sedsoftware.tackle.root.gateway.editor.EditorTabComponentApi
import com.sedsoftware.tackle.root.gateway.editor.EditorTabComponentDatabase
import com.sedsoftware.tackle.root.gateway.editor.EditorTabComponentSettings
import com.sedsoftware.tackle.root.gateway.editor.EditorTabComponentTools
import com.sedsoftware.tackle.root.gateway.media.ViewMediaComponentApi
import com.sedsoftware.tackle.scheduled.ScheduledComponent
import com.sedsoftware.tackle.scheduled.integration.ScheduledComponentDefault
import com.sedsoftware.tackle.statuslist.StatusListComponent
import com.sedsoftware.tackle.statuslist.integration.StatusListComponentDefault
import com.sedsoftware.tackle.inbox.integration.InboxComponentDefault
import com.sedsoftware.tackle.instance.integration.InstanceComponentDefault
import com.sedsoftware.tackle.thread.ThreadComponent
import com.sedsoftware.tackle.thread.integration.ThreadComponentDefault
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import com.sedsoftware.tackle.profile.safety.integration.FiltersComponentDefault
import com.sedsoftware.tackle.profile.safety.integration.ModerationComponentDefault
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

private const val EDITOR_DEFAULTS_WAIT_MS = 1_500L

internal class StatusDependencies(
    val storeFactory: StoreFactory,
    val api: AuthorizedApi,
    val ownId: () -> String,
    val discovery: DiscoveryApi,
    val collections: CollectionsApi,
    val instance: suspend () -> Instance? = { null },
    val createEditor: (ComponentContext, String, (ComponentOutput) -> Unit) -> EditComponent,
)

@Suppress("FunctionName")
fun RootComponentDefault(
    componentContext: ComponentContext,
    storeFactory: StoreFactory,
    unauthorizedApi: UnauthorizedApi,
    authorizedApi: AuthorizedApi,
    discoveryApi: DiscoveryApi,
    collectionsApi: CollectionsApi,
    oauthApi: OAuthApi,
    database: TackleDatabase,
    settings: TackleSettings,
    platformTools: TacklePlatformTools,
    dispatchers: TackleDispatchers,
    onSessionReady: (TackleSettings) -> Unit = {},
    onSessionEnded: (TackleSettings) -> Unit = {},
    onPostConfirmed: () -> Unit = {},
): RootComponentDefault {
    val posts = AccountPosts(settings)
    componentContext.lifecycle.doOnDestroy { posts.invalidate() }
    return RootComponentDefault(
        componentContext = componentContext,
        dispatchers = dispatchers,
        session = SessionManager(settings, oauthApi, onSessionReady, posts.onLogout(onSessionEnded)),
        privacy = PrivacyManager(settings, oauthApi, database, platformTools),
        stopPosts = posts::invalidate,
        locales = platformTools::getAvailableLocales,
        onPostConfirmed = onPostConfirmed,
        pendingDeletes = { posts().pendingDeletes },
        actions = statusDependencies(storeFactory, authorizedApi, settings, discoveryApi, collectionsApi, database, dispatchers),
        authComponent = { childContext, output ->
            AuthComponentDefault(
                componentContext = childContext,
                storeFactory = storeFactory,
                api = AuthComponentApi(unauthorizedApi, authorizedApi, oauthApi),
                database = AuthComponentDatabase(database),
                settings = AuthComponentSettings(settings, onSessionEnded = posts.onLogout(onSessionEnded)),
                tools = AuthComponentTools(platformTools),
                dispatchers = dispatchers,
                authOutput = output,
            )
        },
        mainComponent = mainFactory(storeFactory, authorizedApi, discoveryApi, database, settings, platformTools, dispatchers, posts),
        editorComponent = editorFactory(
            storeFactory, unauthorizedApi, authorizedApi, database, settings, platformTools, dispatchers, posts,
        ),
        mediaComponent = { childContext, attachments, index, onBackClicked, componentOutput ->
            ViewMediaComponentDefault(
                componentContext = childContext,
                storeFactory = storeFactory,
                api = ViewMediaComponentApi(unauthorizedApi),
                attachments = attachments,
                selectedIndex = index,
                onBackClicked = onBackClicked,
                dispatchers = dispatchers,
                viewMediaOutput = componentOutput,
            )
        },
        scheduledComponent = { childContext, initial, back, output ->
            ScheduledComponentDefault(
                componentContext = childContext,
                storeFactory = storeFactory,
                api = ScheduledComponentApi(authorizedApi, EditorTabComponentSettings(settings, posts()::isCurrent)),
                onBack = back,
                output = output,
                dispatchers = dispatchers,
                initialStatus = initial,
            )
        },
        threadComponent = { childContext, statusId, onBackClicked, componentOutput ->
            ThreadComponentDefault(
                componentContext = childContext,
                storeFactory = storeFactory,
                api = StatusComponentApi(authorizedApi, database, posts()),
                settings = StatusComponentSettings(settings),
                tools = StatusComponentTools(platformTools),
                dispatchers = dispatchers,
                output = componentOutput,
                onBackClicked = onBackClicked,
                gateway = ThreadComponentApi(authorizedApi),
                statusId = statusId,
            )
        },
        timelineComponent = { childContext, timeline, onBackClicked, componentOutput ->
            StatusListComponentDefault(
                componentContext = childContext,
                storeFactory = storeFactory,
                api = StatusComponentApi(authorizedApi, database, posts()),
                settings = StatusComponentSettings(settings),
                tools = StatusComponentTools(platformTools),
                dispatchers = dispatchers,
                output = componentOutput,
                onBackClicked = onBackClicked,
                timeline = timeline,
            )
        }
    ).also { posts.removed = it::onDeleted }
}

private typealias EditorFactory = (ComponentContext, ReplyTarget?, QuoteTarget?, Boolean, (ComponentOutput) -> Unit) -> EditorComponent

private fun editorFactory(
    storeFactory: StoreFactory,
    unauthorizedApi: UnauthorizedApi,
    authorizedApi: AuthorizedApi,
    database: TackleDatabase,
    settings: TackleSettings,
    platformTools: TacklePlatformTools,
    dispatchers: TackleDispatchers,
    posts: AccountPosts,
): EditorFactory = { childContext, reply, quote, direct, output ->
    val session = EditorTabComponentSettings(settings, posts()::isCurrent)
    EditorComponentDefault(
        componentContext = childContext,
        storeFactory = storeFactory,
        api = EditorTabComponentApi(unauthorizedApi, authorizedApi, session),
        database = EditorTabComponentDatabase(database, session::isCurrentSession),
        settings = session,
        tools = EditorTabComponentTools(platformTools),
        dispatchers = dispatchers,
        editorOutput = output,
        reply = reply, quoteTarget = quote, direct = direct,
    )
}

private fun statusDependencies(
    storeFactory: StoreFactory,
    authorizedApi: AuthorizedApi,
    settings: TackleSettings,
    discoveryApi: DiscoveryApi,
    collectionsApi: CollectionsApi,
    database: TackleDatabase,
    dispatchers: TackleDispatchers,
): StatusDependencies = StatusDependencies(storeFactory, authorizedApi, { settings.ownId }, discoveryApi, collectionsApi, {
    database.getCachedInstanceInfo().firstOrNull()
}) { context, id, output ->
    val api = EditComponentApi(authorizedApi, settings, database)
    EditComponentDefault(context, storeFactory, api, id, dispatchers, output)
}

internal class AccountPosts(private val settings: TackleSettings) : () -> StatusSession {
    private var session = StatusSession()
    private var matches: () -> Boolean = { false }

    var removed: (String) -> Unit = {}

    fun invalidate() {
        session.close()
        session = StatusSession()
        matches = { false }
    }

    fun onLogout(notify: (TackleSettings) -> Unit): (TackleSettings) -> Unit = {
        invalidate()
        notify(it)
    }

    override fun invoke(): StatusSession {
        if (!matches()) {
            val host = settings.domainNormalized
            val account = settings.ownId
            val token = settings.token
            val revisions = (settings as? SessionRevisionSource)?.sessionRevision
            val epoch = revisions?.value
            matches = {
                revisions?.value == epoch && settings.domainNormalized == host && settings.ownId == account && settings.token == token
            }
            session.close()
            session = StatusSession(matches, host, token) { removed(it) }
        }
        return session
    }
}

private fun mainFactory(
    storeFactory: StoreFactory,
    authorizedApi: AuthorizedApi,
    discoveryApi: DiscoveryApi,
    database: TackleDatabase,
    settings: TackleSettings,
    platformTools: TacklePlatformTools,
    dispatchers: TackleDispatchers,
    posts: () -> StatusSession,
): (ComponentContext, (ComponentOutput) -> Unit) -> Child.Main = { context, output ->
    Child.Main(
        MainComponentDefault(
            componentContext = context,
            storeFactory = storeFactory,
            database = database,
            authorizedApi = authorizedApi,
            discoveryApi = discoveryApi,
            settings = settings,
            platformTools = platformTools,
            dispatchers = dispatchers,
            statusSession = posts(),
            mainOutput = output,
        ),
        PreferencesComponentDefault(
            context.childContext("preferences"), storeFactory, dispatchers,
            PreferencesAdapter(settings, authorizedApi, platformTools),
            onError = { output(ComponentOutput.Common.ErrorCaught(it)) },
        ),
    )
}

class RootComponentDefault internal constructor(
    componentContext: ComponentContext,
    private val dispatchers: TackleDispatchers,
    private val session: SessionManager,
    private val authComponent: (ComponentContext, (ComponentOutput) -> Unit) -> AuthComponent,
    private val mainComponent: (ComponentContext, (ComponentOutput) -> Unit) -> Child.Main,
    editorComponent: EditorFactory,
    private val mediaComponent: (ComponentContext, List<MediaAttachment>, Int, () -> Unit, (ComponentOutput) -> Unit) -> ViewMediaComponent,
    private val scheduledComponent: (ComponentContext, ScheduledStatus?, () -> Unit, (ComponentOutput) -> Unit) -> ScheduledComponent,
    private val threadComponent: (ComponentContext, String, () -> Unit, (ComponentOutput) -> Unit) -> ThreadComponent,
    private val timelineComponent: (ComponentContext, Timeline, () -> Unit, (ComponentOutput) -> Unit) -> StatusListComponent,
    private val actions: StatusDependencies,
    private val privacy: PrivacyManager? = null,
    private val stopPosts: () -> Unit = {},
    pendingDeletes: () -> Value<Int>? = { null },
    private val locales: () -> List<AppLocale> = { emptyList() },
    onPostConfirmed: () -> Unit = {},
) : RootComponent, ComponentContext by componentContext {

    private val scope: CoroutineScope = CoroutineScope(dispatchers.main)

    init {
        lifecycle.doOnDestroy {
            session.clearMemory()
            scope.cancel()
        }
    }

    private var accountPreferences: PreferencesComponent? = null
    private val childNavigation: StackNavigation<Config> = StackNavigation()

    private val revocation = instanceKeeper.getOrCreate { Revocation(dispatchers) }
    private val exceptionHandler = revocation.handler

    private fun handleError(error: Throwable) {
        val current = session.currentSessionCheck()
        exceptionHandler.consume(error, scope) {
            if (current() && privacy?.pending != true) signOut(revoke = false)
        }
    }

    private val historyNavigation = SlotNavigation<String>()

    override val historyDialog: Value<ChildSlot<*, HistoryComponent>> =
        childSlot(
            source = historyNavigation,
            serializer = null,
            key = "StatusHistory",
            handleBackButton = true,
        ) { id, context ->
            HistoryComponentDefault(
                componentContext = context,
                dispatchers = dispatchers,
                load = { actions.api.getStatusHistory(id) },
                onError = ::handleError,
                dismiss = historyNavigation::dismiss,
                current = session.currentSessionCheck(),
            )
        }

    private val routes = SessionRoutes(session)
    private val editorChildren = EditorChildren(editorComponent, session, actions.ownId, onPostConfirmed)

    private val stack: Value<ChildStack<Config, Child>> =
        childStack(
            source = childNavigation,
            key = "SessionRoutes",
            initialStack = { listOf<Config>(if (privacy?.pending == true) Config.Privacy(erasing = true) else Config.Auth) },
            saveStack = { routes.save(it, editors::forSave) },
            restoreStack = { if (privacy?.pending == true) listOf(Config.Privacy(erasing = true)) else routes.restore(it) },
            handleBackButton = true,
            childFactory = ::createChild,
        )

    override val childStack: Value<ChildStack<*, Child>> = stack
    // Register the transient sheet after the stack so system Back dismisses it first.
    private val descriptions = AlternateTextSlot(componentContext, scope)
    override val alternateTextDialog = descriptions.dialog
    override val windowClose = WindowClose(lifecycle, childStack, session::currentSessionCheck, pendingDeletes)

    override val errorMessages: Flow<TackleException>
        get() = exceptionHandler.messaging

    private val push = DeferredTabPush { stack.active.instance as? Child.Main }

    init {
        // Keep a tap in memory while Auth verifies credentials or a form holds unsaved changes.
        observeCachePrompt(stack)
        routes.observeReplacement(scope) {
            leaveMain()
            session.clearMemory()
            childNavigation.replaceAll(Config.Auth)
        }
        var previous = stack.active.instance
        val subscription = stack.subscribe { state ->
            if (previous !== state.active.instance) {
                historyNavigation.dismiss()
                descriptions.dismiss()
            }
            previous = state.active.instance
            if (state.active.instance is Child.Main) push.resumePush()
        }
        lifecycle.doOnDestroy {
            subscription.cancel()
            push.clear()
        }
    }

    override fun openPushNotifications(isCurrent: () -> Boolean) {
        if (privacy?.pending == true) return
        val sameSession = session.currentSessionCheck()
        val current = { sameSession() && isCurrent() }
        val mainChild = stack.value.items.firstNotNullOfOrNull { it.instance as? Child.Main }
        if (stack.value.items.any { it.instance.deferPush() }) {
            push.pendingPush = current
        } else if (mainChild != null && push.deferForTab(mainChild, current)) {
            return
        } else if (isCurrent()) {
            push.clear()
            editors.cancel()
            descriptions.dismiss()
            historyNavigation.dismiss()
            childNavigation.replaceAll(Config.Main) {
                val main = stack.active.instance as? Child.Main
                if (isCurrent()) main?.component?.openPushNotifications()
            }
        }
    }

    override fun onPrivacy() {
        if (stack.active.instance == Child.Preferences) childNavigation.pushNew(Config.Privacy())
    }

    private fun privacyChild(context: ComponentContext, erasing: Boolean): Child.Privacy {
        val manager = checkNotNull(privacy)
        val current = if (erasing) null else session.currentSessionCheck()
        val component = PrivacyComponentDefault(
            context, PrivacyStoreProvider(actions.storeFactory, manager, dispatchers, erasing), dispatchers,
            preferences = if (erasing) null else checkNotNull(accountPreferences),
            current = { current == null || (current() && stack.active.configuration == Config.Privacy()) },
            begin = {
                leaveMain()
                session.clearMemory()
                stopPosts()
                // The erasing route retries a failed journal write before making any requests.
                runCatching { manager.start() }
                childNavigation.replaceAll(Config.Privacy(erasing = true))
            },
            finished = { childNavigation.replaceAll(Config.Auth) },
        )
        return Child.Privacy(component)
    }

    override fun onBack() {
        if (alternateTextDialog.value.child != null) return descriptions.dismiss()
        if (historyDialog.value.child != null) return historyNavigation.dismiss()
        stack.value.handleBack { childNavigation.pop() }
    }

    private fun createChild(config: Config, componentContext: ComponentContext): Child {
        val output = componentContext.routeOutput(config, session.currentSessionCheck(), { stack.active.configuration }, ::onChildOutput)
        componentContext.observeMedia(config, { stack.active.configuration }, ::invalidateMedia)
        return when (config) {
            is Config.Auth ->
                Child.Auth(authComponent(componentContext, output))

            Config.Main -> {
                revocation.signedIn()
                routes.enter()
                session.ready()
                mainComponent(componentContext, output).also { accountPreferences = it.preferences }
            }

            Config.Preferences -> Child.Preferences
            is Config.Privacy -> privacyChild(componentContext, config.erasing)

            is Config.Scheduled ->
                Child.Scheduled(scheduledComponent(componentContext, config.initialStatus, ::onBack, output))

            is Config.Edit -> Child.Edit(actions.createEditor(componentContext, config.id, output))

            is Config.Quotes -> Child.Quotes(
                QuotesComponentDefault(
                    componentContext = componentContext,
                    dispatchers = dispatchers,
                    statusId = config.id,
                    ownId = actions.ownId(),
                    gateway = QuotesApi(actions.api),
                    session = session.quotesSession(),
                    foreground = { stack.active.configuration == config },
                    openThread = openThreadFrom(config),
                    close = { childNavigation.pop() },
                    onError = { output(ComponentOutput.Common.ErrorCaught(it)) },
                    onUpdated = ::updateRows,
                )
            )

            is Config.Reactions -> Child.Reactions(reactions(config, componentContext, output))

            is Config.Safety -> actions.safetyChild(
                config, componentContext, output, session, dispatchers, ::refreshAfterSafetyChange,
                ::onAccountBlocked, { childNavigation.pop() },
            )

            is Config.AccountProfile -> accountProfile(config, componentContext, output)

            is Config.Editor -> editorChildren.create(componentContext, config, output) { stack.active.configuration }

            is Config.ViewImage ->
                Child.ViewImage(mediaComponent(componentContext, config.attachments, config.index, childNavigation::pop, output))

            is Config.ViewVideo ->
                Child.ViewVideo(mediaComponent(componentContext, listOf(config.attachment), 0, childNavigation::pop, output))

            is Config.HomeDestination -> homeDestination(config, componentContext, output)

            is Config.Thread ->
                Child.Thread(threadComponent(componentContext, config.statusId, ::onBack, output))

            is Config.Lists -> lists(config, componentContext, output)

            is Config.ListTimeline -> Child.ViewTimeline(
                timelineComponent(componentContext, Timeline.List(config.id), listBack(config, componentContext), output),
                title = config.title,
            )

            Config.Favourites -> Child.ViewTimeline(timelineComponent(componentContext, Timeline.Favourites, ::onBack, output))
            Config.Bookmarks -> Child.ViewTimeline(timelineComponent(componentContext, Timeline.Bookmarks, ::onBack, output))

            is Config.Discovery -> discoverChild(config, componentContext, output)

            is Config.ViewHashTagTimeline -> Child.ViewTimeline(
                timelineComponent(componentContext, Timeline.HashTag(config.hashTag), ::onBack, output),
                tag = discovery(componentContext.childContext("Tag details"), Section.Tag(config.hashTag), output),
            )

            is Config.AccountTimeline -> Child.ViewTimeline(
                timelineComponent(componentContext, Timeline.Account(config.id, config.section, config.tagged), ::onBack, output)
            )
        }
    }

    private fun listBack(origin: Config.ListTimeline, context: ComponentContext): () -> Unit = {
        if (context.lifecycle.state != Lifecycle.State.DESTROYED && stack.active.configuration == origin) onBack()
    }

    private fun openThreadFrom(origin: Config): (String) -> Unit = { id ->
        if (stack.active.configuration == origin) childNavigation.pushToFront(Config.Thread(id))
    }

    private fun homeDestination(
        config: Config.HomeDestination,
        componentContext: ComponentContext,
        output: (ComponentOutput) -> Unit,
    ): Child = when (config) {
        Config.Instance -> {
            val sameSession = session.currentSessionCheck()
            Child.Instance(
                InstanceComponentDefault(
                    componentContext = componentContext,
                    storeFactory = actions.storeFactory,
                    api = actions.api,
                    initial = actions.instance,
                    session = session.profileRequest(sameSession),
                    sessionRevision = session.sessionRevision,
                    activeRoute = { stack.active.configuration == config },
                    sessionActive = sameSession,
                    onBack = ::onBack,
                    dispatchers = dispatchers,
                )
            )
        }
        Config.Inbox -> inbox(componentContext, output)
    }

    private fun inbox(componentContext: ComponentContext, output: (ComponentOutput) -> Unit) =
        Child.Inbox(
            InboxComponentDefault(
                componentContext, actions.storeFactory, actions.api,
                onBack = ::onBack,
                openThread = openThreadFrom(Config.Inbox),
                session = session.profileRequest(session.currentSessionCheck()),
                sessionRevision = session.sessionRevision,
                blockedReaders = session.blockedReaders(),
                isCurrent = { stack.active.configuration == Config.Inbox },
                compose = { if (stack.active.configuration == Config.Inbox) editors.open(Config.Editor(direct = true)) },
                output = output,
                dispatchers = dispatchers,
            )
        )

    private fun discoverChild(
        config: Config.Discovery,
        context: ComponentContext,
        output: (ComponentOutput) -> Unit,
    ): Child = when (config) {
        is Config.Collections -> collections(config, context, output)
        Config.FollowedTags -> Child.FollowedTags(discovery(context, Section.FollowedTags, output))
    }

    private suspend fun apiVersion(): Int? = actions.instance()?.config?.mastodonApiVersion

    private fun discovery(
        context: ComponentContext,
        section: Section,
        output: (ComponentOutput) -> Unit,
    ) = DiscoveryComponentDefault(context, actions.discovery, ::apiVersion, section, dispatchers.main, onTagChanged = { tag ->
        stack.value.backStack.forEach { entry ->
            (entry.instance as? Child.FollowedTags)?.component?.onTagChanged(tag)
        }
    }, sessionActive = session.currentSessionCheck(), output = output)

    private fun collections(config: Config.Collections, context: ComponentContext, output: (ComponentOutput) -> Unit): Child.Collections {
        val sameSession = session.currentSessionCheck()
        val component = CollectionsComponentDefault(
            componentContext = context,
            api = actions.collections,
            uncertain = session.pendingMemberships(),
            sessionActive = sameSession,
            sessionRevision = session.sessionRevision,
            viewerId = actions.ownId(),
            mastodonApiVersion = ::apiVersion,
            lookupAccount = { ProfileManager(actions.api).resolve(it, allowLocalSearch = true) },
            dispatcher = dispatchers.main,
            profileId = config.profileId,
            initialCollectionId = config.collectionId,
            onError = { output(ComponentOutput.Common.ErrorCaught(it)) },
            onDismiss = { if (stack.active.configuration == config) childNavigation.pop() },
            onChanged = { id, collection ->
                stack.value.backStack.forEach { entry ->
                    (entry.instance as? Child.Main)?.component?.onCollectionChanged(id, collection)
                }
            },
        )
        return Child.Collections(component) { id ->
            val current = component.model.value
            val visible = !current.busy && current.selected != null
            if (visible && sameSession() && stack.active.configuration == config) openProfile(id)
        }
    }

    private fun openCollections(profileId: String, collectionId: String? = null) {
        childNavigation.pushNew(Config.Collections(profileId, collectionId, stack.value.items.size))
    }

    private fun accountProfile(
        config: Config.AccountProfile,
        componentContext: ComponentContext,
        output: (ComponentOutput) -> Unit,
    ): Child.AccountProfile {
        val sameSession = session.currentSessionCheck()
        return Child.AccountProfile(
            AccountProfileComponentDefault(
                componentContext = componentContext,
                dispatchers = dispatchers,
                address = config.address,
                isCurrentRoute = { stack.active.configuration === config },
                sessionCurrent = sameSession,
                blockedReaders = session.blockedReaders(),
                sessionRevision = session.sessionRevision,
                feedHost = ProfileFeedHost(
                    { context, timeline, send -> timelineComponent(context, timeline, {}, send) }, ::openProfile, output,
                ),
                ownId = actions.ownId(),
                relationships = RelationshipManager(actions.api, session.profileRequest(sameSession)),
                locales = locales,
                featuredTags = { id ->
                    if (sameSession()) actions.api.getAccountFeaturedTags(id).map { it.name }.filter(String::isNotBlank) else emptyList()
                },
                openTag = { id, tag ->
                    if (stack.active.configuration == config && sameSession()) {
                        childNavigation.pushNew(Config.AccountTimeline(id, ProfileSection.POSTS, stack.value.items.size, tag))
                    }
                },
                supportsCollections = { CollectionsComponent.supported(apiVersion()) },
                openCollections = { id -> if (stack.active.configuration == config) openCollections(id) },
                onFollowing = { id, following ->
                    if (sameSession()) stack.value.retainedPickers(id) { it.onFollowingChanged(following) }
                },
                onLists = { account, following ->
                    if (sameSession() && stack.active.configuration == config && account.id != actions.ownId()) {
                        val handle = account.acct.ifBlank { account.username }
                        childNavigation.pushNew(Config.Lists(stack.value.items.size, account.id, handle, following))
                    }
                },
                onSafety = { account -> openSafety(config, account.id, account.acct) },
                load = { actions.api.loadProfile(config, sameSession) },
                openSection = { id, section ->
                    if (stack.active.configuration == config) openSection(id, section)
                },
                close = { childNavigation.pop() },
                onError = { error ->
                    // Profile failures already have a local recovery action.
                    if ((error as? TackleException)?.action == TackleException.Action.LOGOUT && sameSession()) {
                        output(ComponentOutput.Common.ErrorCaught(error))
                    }
                },
            )
        )
    }

    private fun lists(
        config: Config.Lists,
        componentContext: ComponentContext,
        output: (ComponentOutput) -> Unit,
    ): Child.Lists =
        Child.Lists(
            ListsComponentDefault(
                componentContext, dispatchers, actions.api, actions.instance,
                ListOrigin(config.accountId, config.handle, config.following),
                session = session.listRequest(config.accountId),
                isCurrentRoute = { stack.active.configuration == config },
                sessionRevision = session.sessionRevision,
                close = { if (stack.active.configuration == config) childNavigation.pop() },
                open = { list ->
                    if (stack.active.configuration == config) {
                        childNavigation.pushNew(Config.ListTimeline(list.id, list.title, stack.value.items.size))
                    }
                },
                onError = { output(ComponentOutput.Common.ErrorCaught(it)) },
                onUnverified = { account -> stack.value.retainedPickers(account) { it.onInvalidate() } },
                onChanged = { id, affectsHome -> stack.value.onListChanged(id, affectsHome) },
            )
        )

    private fun openSafety(profile: Config.AccountProfile, id: String, handle: String) {
        if (stack.active.configuration == profile && id != actions.ownId()) {
            childNavigation.pushNew(Config.Moderation(id, handle))
        }
    }

    private fun openProfile(id: String = "", address: String = "") {
        if (id.isNotBlank() || address.isNotBlank()) {
            childNavigation.pushNew(Config.AccountProfile(id, address, stack.value.items.size))
        }
    }

    private fun openSection(id: String, section: ProfileSection) {
        val depth = stack.value.items.size
        val target = when (section) {
            ProfileSection.FOLLOWERS, ProfileSection.FOLLOWING, ProfileSection.ENDORSEMENTS ->
                Config.Reactions(id, false, section, depth)
            else -> return
        }
        childNavigation.pushNew(target)
    }

    private fun reactions(config: Config.Reactions, context: ComponentContext, output: (ComponentOutput) -> Unit): ReactionsComponent {
        val access = if (config.section == ProfileSection.ENDORSEMENTS) session.management(config.id) else ProfileManagement()
        return ReactionsComponentDefault(
            componentContext = context,
            dispatchers = dispatchers,
            reblogs = config.reblogs,
            section = config.section,
            profiles = ProfileManager(actions.api, access::current),
            access = access,
            load = { cursor -> actions.api.reactionPage(config, cursor) },
            openAccount = { id ->
                if (stack.active.configuration == config) openProfile(id)
            },
            close = { childNavigation.pop() },
            onError = { output(ComponentOutput.Common.ErrorCaught(it)) },
        )
    }

    private fun leaveMain() {
        accountPreferences = null
        routes.leave()
        push.clear()
        editors.cancel()
        descriptions.dismiss()
        historyNavigation.dismiss()
    }

    private fun signOut(revoke: Boolean) {
        leaveMain()
        val revokeToken = session.clear(revoke)
        childNavigation.replaceAll(Config.Auth)
        if (revokeToken != null) revocation.start(revokeToken)
    }

    private fun onUpdated(status: Status) {
        if ((stack.active.configuration as? Config.Edit)?.id != status.id) return
        updateRows(status, fromEdit = true)
        childNavigation.pop()
    }

    private fun onAccountBlocked(accountId: String) {
        session.blockedReaders().add(accountId)
        session.quotesSession().block(accountId)
        stack.value.backStack.forEach { it.instance.accountBlocked(accountId) }
    }

    private fun refreshAfterSafetyChange() {
        stack.value.backStack.forEach { entry ->
            entry.instance.refreshAfterSafetyChange()
        }
    }

    private fun invalidateMedia(id: String) {
        descriptions.invalidate(id)
        stack.active.closeViewer(id)
    }

    private fun checkEdit(id: String, status: Status? = null) {
        stack.value.items.forEach { entry ->
            if ((entry.configuration as? Config.Edit)?.id == id) {
                (entry.instance as? Child.Edit)?.component?.onSourceChanged(status)
            }
        }
    }

    private fun updateRows(status: Status) = updateRows(status, fromEdit = false)

    private fun updateRows(status: Status, fromEdit: Boolean) {
        val id = (status.reblog ?: status).id
        if (!fromEdit) checkEdit(id, status.reblog ?: status)
        editors.checkSource(id, status.reblog ?: status)
        if (historyDialog.value.child?.configuration == id) historyNavigation.dismiss()
        invalidateMedia(id)
        stack.value.items.forEach { it.instance.updateRow(status) }
    }

    internal fun onDeleted(id: String) {
        checkEdit(id)
        editors.checkSource(id)
        if (historyDialog.value.child?.configuration == id) historyNavigation.dismiss()
        session.onDeleted(id)
        invalidateMedia(id)
        stack.value.items.forEach { it.instance.removeRow(id) }
    }

    private val editors by lazy { EditorNavigation(stack, scope, childNavigation, session) }

    private fun onProfileOutput(output: ComponentOutput.ProfileTab) {
        when (output) {
            ComponentOutput.ProfileTab.CollectionsRequested -> openCollections(actions.ownId())
            ComponentOutput.ProfileTab.FollowedTagsRequested -> childNavigation.pushNew(Config.FollowedTags)
            is ComponentOutput.ProfileTab.OwnProfileRequested -> openProfile(actions.ownId())
            is ComponentOutput.ProfileTab.EndorsementsRequested -> openSection(actions.ownId(), ProfileSection.ENDORSEMENTS)
            ComponentOutput.ProfileTab.PreferencesRequested -> childNavigation.pushNew(Config.Preferences)
            ComponentOutput.ProfileTab.FiltersRequested -> childNavigation.pushNew(Config.Filters)
            ComponentOutput.ProfileTab.ModerationRequested -> childNavigation.pushNew(Config.Moderation())
            is ComponentOutput.ProfileTab.FeaturedTagsRequested -> childNavigation.pushNew(Config.FeaturedTags)
            is ComponentOutput.ProfileTab.AddressRequested -> openProfile(address = output.address)
            is ComponentOutput.ProfileTab.LogoutRequested -> signOut(revoke = true)
        }
    }

    private fun onChildOutput(output: ComponentOutput) {
        if (privacy?.pending == true) return
        when (output) {
            is ComponentOutput.Auth.AuthFlowCompleted -> {
                childNavigation.replaceAll(Config.Main)
            }

            is ComponentOutput.ProfileTab -> onProfileOutput(output)

            is ComponentOutput.HomeTab.EditorRequested -> {
                editors.open(Config.Editor())
            }

            is ComponentOutput.StatusEditor.StatusUpdated -> onUpdated(output.status)

            ComponentOutput.HomeTab.FavouritesRequested -> childNavigation.pushNew(Config.Favourites)
            ComponentOutput.HomeTab.InboxRequested -> if (stack.active.instance is Child.Main) {
                childNavigation.pushNew(Config.Inbox)
            }
            ComponentOutput.HomeTab.InstanceRequested -> if (stack.active.instance is Child.Main) {
                childNavigation.pushNew(Config.Instance)
            }
            ComponentOutput.HomeTab.ListsRequested -> if (stack.active.instance is Child.Main) {
                childNavigation.pushNew(Config.Lists(stack.value.items.size))
            }
            ComponentOutput.HomeTab.BookmarksRequested -> childNavigation.pushNew(Config.Bookmarks)

            is ComponentOutput.HomeTab.ScheduledStatusesRequested -> {
                childNavigation.pushNew(Config.Scheduled())
            }

            is ComponentOutput.StatusEditor.BackButtonClicked -> {
                childNavigation.pop()
            }

            is ComponentOutput.StatusEditor.StatusPublished -> {
                editors.onPublished(output.status)
            }

            is ComponentOutput.StatusEditor.ScheduledStatusPublished -> {
                childNavigation.replaceCurrent(Config.Scheduled(output.status))
            }

            is ComponentOutput.Common.ErrorCaught -> {
                handleError(output.throwable)
            }

            is ComponentOutput.SingleStatus -> onStatusOutput(output)

            else -> Unit
        }
    }

    private fun openEdit(post: Status) {
        if (post.account.id.isBlank() || post.account.id != actions.ownId()) return
        if (post.id.isNotBlank() && post.reblog == null && stack.active.instance !is Child.Edit) {
            childNavigation.pushNew(Config.Edit(post.id))
        }
    }

    private fun onStatusOutput(output: ComponentOutput.SingleStatus) {
        when (output) {
            is ComponentOutput.SingleStatus.CollectionRequested -> openCollections(actions.ownId(), output.id)

            is ComponentOutput.SingleStatus.ReportRequested -> {
                if (output.accountId != actions.ownId() && output.statusId.isNotBlank()) {
                    childNavigation.pushNew(Config.Moderation(output.accountId, output.handle, output.statusId))
                }
            }

            is ComponentOutput.SingleStatus.EditRequested -> openEdit(output.status)

            is ComponentOutput.SingleStatus.QuoteCalled -> {
                editors.open(Config.Editor(quote = output.target))
            }

            is ComponentOutput.SingleStatus.QuotesRequested -> childNavigation.pushToFront(Config.Quotes(output.statusId))

            is ComponentOutput.SingleStatus.ReplyCalled -> {
                editors.open(Config.Editor(output.target))
            }

            is ComponentOutput.SingleStatus.AlternateTextClicked -> descriptions.show(output)

            is ComponentOutput.SingleStatus.ViewImage -> {
                childNavigation.pushToFront(
                    Config.ViewImage(output.attachments, output.selectedIndex, output.statusId, output.source)
                )
            }

            is ComponentOutput.SingleStatus.ViewVideo -> {
                childNavigation.pushToFront(Config.ViewVideo(output.attachment, output.statusId, output.source))
            }

            is ComponentOutput.SingleStatus.Updated -> updateRows(output.status)

            is ComponentOutput.SingleStatus.Deleted -> onDeleted(output.statusId)

            is ComponentOutput.SingleStatus.ReactionsRequested -> {
                childNavigation.pushToFront(Config.Reactions(output.statusId, output.reblogs))
            }

            is ComponentOutput.SingleStatus.HistoryRequested -> historyNavigation.activate(output.statusId)

            is ComponentOutput.SingleStatus.AuthorRequested -> {
                if (stack.active.instance !is Child.AccountProfile) {
                    openProfile(output.accountId)
                }
            }

            is ComponentOutput.SingleStatus.ThreadRequested -> {
                childNavigation.pushToFront(Config.Thread(output.statusId))
            }

            is ComponentOutput.SingleStatus.HashTagClicked -> {
                childNavigation.pushToFront(Config.ViewHashTagTimeline(output.hashTag))
            }

            is ComponentOutput.SingleStatus.MentionClicked -> {
                if (stack.active.instance !is Child.AccountProfile) openProfile(address = output.mention.removePrefix("@"))
            }
        }
    }

    @Serializable
    internal sealed interface Config {

        @Serializable
        data object Auth : Config

        @Serializable
        data object Main : Config

        @Serializable
        data object Preferences : Config

        @Serializable
        data class Privacy(val erasing: Boolean = false) : Config

        @Serializable
        sealed interface Safety : Config

        @Serializable
        data object Filters : Safety

        @Serializable
        data class Moderation(
            val accountId: String? = null,
            val handle: String? = null,
            val postId: String? = null,
        ) : Safety

        @Serializable
        data object FeaturedTags : Safety

        @Serializable
        sealed interface Discovery : Config

        @Serializable
        data object FollowedTags : Discovery

        @Serializable
        data class Collections(val profileId: String, val collectionId: String?, val depth: Int) : Discovery

        @Serializable
        sealed interface HomeDestination : Config

        @Serializable
        data object Inbox : HomeDestination

        @Serializable
        data object Instance : HomeDestination

        @Serializable
        data class Editor(val reply: ReplyTarget? = null, val quote: QuoteTarget? = null, val direct: Boolean = false) : Config

        @Serializable
        data class Edit(val id: String) : Config

        @Serializable
        data class Quotes(val id: String) : Config

        @Serializable
        data class Reactions(
            val id: String,
            val reblogs: Boolean,
            val section: ProfileSection? = null,
            val depth: Int = 0,
        ) : Config

        @Serializable
        data class AccountProfile(val id: String, val address: String, val depth: Int) : Config

        @Serializable
        data class AccountTimeline(val id: String, val section: ProfileSection, val depth: Int, val tagged: String? = null) : Config

        @Serializable
        data class Scheduled(@Transient val initialStatus: ScheduledStatus? = null) : Config

        @Serializable
        data class ViewImage(val attachments: List<MediaAttachment>, val index: Int,
            val statusId: String = "", @Transient val source: MediaSource? = null,
        ) : Config

        @Serializable
        data class ViewVideo(val attachment: MediaAttachment,
            val statusId: String = "", @Transient val source: MediaSource? = null,
        ) : Config

        @Serializable
        data class Thread(val statusId: String) : Config

        @Serializable
        data object Favourites : Config

        @Serializable
        data object Bookmarks : Config

        @Serializable
        data class Lists(
            val depth: Int,
            val accountId: String? = null,
            val handle: String? = null,
            val following: Boolean = false,
        ) : Config

        @Serializable
        data class ListTimeline(val id: String, val title: String, val depth: Int) : Config

        @Serializable
        data class ViewHashTagTimeline(val hashTag: String) : Config
    }
}

private fun ChildStack<Config, Child>.preferences(): PreferencesComponent? =
    items.firstNotNullOfOrNull { (it.instance as? Child.Main)?.preferences }

private fun PreferencesComponent.cancelPrompt(): Boolean {
    val prompt = model.value.confirmation ?: return false
    onCancelClear(prompt)
    return true
}

// Preferences lives with Main, but consent belongs only to this visit.
private fun ComponentContext.observeCachePrompt(stack: Value<ChildStack<Config, Child>>) {
    var previous: Child? = null
    var preferences: PreferencesComponent? = null
    val back = BackCallback(isEnabled = false) { preferences?.cancelPrompt() }
    backHandler.register(back)
    var observing: Cancellation? = null
    val subscription = stack.subscribe { state ->
        val next = when (val active = state.active.instance) {
            is Child.Privacy -> active.component.preferences
            Child.Preferences -> state.preferences()
            else -> null
        }
        if (previous !== state.active.instance) {
            previous = state.active.instance
            observing?.cancel()
            back.isEnabled = false
            preferences?.cancelPrompt()
            preferences = next
            observing = next?.model?.subscribe { back.isEnabled = it.confirmation != null }
        }
    }
    lifecycle.doOnDestroy {
        subscription.cancel()
        observing?.cancel()
        backHandler.unregister(back)
    }
}

private class DeferredTabPush(private val activeMain: () -> Child.Main?) {
    private var tabWatch: Cancellation? = null
    var pendingPush: (() -> Boolean)? = null

    fun clear() {
        pendingPush = null
        tabWatch?.cancel()
        tabWatch = null
    }

    fun resumePush() {
        val current = pendingPush ?: return
        val main = activeMain() ?: return
        if (deferForTab(main, current)) return
        pendingPush = null
        if (current()) main.component.openPushNotifications()
    }

    // Editing on a retained tab does not change the Root stack.
    fun deferForTab(main: Child.Main, current: () -> Boolean): Boolean {
        val tabs = main.component.childStack.value.items
        val blocked = tabs.firstNotNullOfOrNull { tab ->
            when (val child = tab.instance) {
                is MainComponent.Child.ProfileTab -> child.component.editor.model.map { it.open }
                is MainComponent.Child.NotificationsTab -> child.component.alertRequests.model.map {
                    it.policyDraft != null || it.policyPicker != null || it.policyDiscard != null
                }
                else -> null
            }?.takeIf { it.value }
        } ?: return false
        pendingPush = current
        tabWatch?.cancel()
        tabWatch = blocked.subscribe {
            if (!it) {
                tabWatch?.cancel()
                tabWatch = null
                resumePush()
            }
        }
        return true
    }
}

private fun ChildStack<Config, Child>.onListChanged(id: String, affectsHome: Boolean) {
    backStack.forEach { entry ->
        when (val child = entry.instance) {
            is Child.Lists -> child.component.onInvalidate()
            is Child.ViewTimeline -> if (child.component.model.value.timeline == Timeline.List(id)) {
                child.component.refreshAfterSafetyChange()
            }
            is Child.Main -> if (affectsHome) child.component.reloadHomeAfterListChange()
            else -> Unit
        }
    }
}

private fun ChildStack<Config, Child>.retainedPickers(account: String, update: (ListsComponent) -> Unit) {
    backStack.forEach { entry ->
        if ((entry.configuration as? Config.Lists)?.accountId == account) {
            (entry.instance as? Child.Lists)?.component?.let(update)
        }
    }
}

private fun QuoteTarget.authorizedBy(post: Status?): Boolean {
    if (post == null || post.account.acct != acct || post.filtered.isNotEmpty()) return false
    if (post.visibility > visibility || post.visibility >= StatusVisibility.DIRECT) return false
    return post.quoteApproval?.currentUser == if (manual) "manual" else "automatic"
}

private fun Child.updateRow(status: Status) {
    when (this) {
        is Child.Main -> component.updateStatus(status)
        is Child.Inbox -> component.updateStatus(status)
        is Child.Quotes -> component.updateStatus(status.reblog ?: status)
        is Child.Thread -> component.updateStatus(status)
        is Child.AccountProfile -> component.retainedFeeds.forEach { it.updateStatus(status) }
        is Child.ViewTimeline -> component.updateStatus(status)
        else -> Unit
    }
}

private fun Child.removeRow(id: String) {
    when (this) {
        is Child.Main -> component.removeStatus(id)
        is Child.Inbox -> component.removeStatus(id)
        is Child.Thread -> component.removeStatus(id)
        is Child.AccountProfile -> component.retainedFeeds.forEach { it.removeStatus(id) }
        is Child.ViewTimeline -> component.removeStatus(id)
        else -> Unit
    }
}

private fun List<Config>.withoutViewers(): List<Config> =
    filterNot { it is Config.ViewImage || it is Config.ViewVideo }.ifEmpty { listOf(Config.Auth) }

private fun Config.mediaSource(): String? = when (this) {
    is Config.ViewImage -> statusId
    is Config.ViewVideo -> statusId
    else -> null
}

private fun com.arkivanov.decompose.Child.Created<Config, Child>.closeViewer(id: String) {
    if (configuration.mediaSource() != id) return
    // Close synchronously before popping. Held callbacks, including picker completions,
    // must fail even while the old rendering surface is animating out.
    when (val viewer = instance) {
        is Child.ViewImage -> viewer.component.onBack()
        is Child.ViewVideo -> viewer.component.onBack()
        else -> Unit
    }
}

private fun ComponentContext.observeMedia(config: Config, active: () -> Config, invalidate: (String) -> Unit) {
    val source = when (config) {
        is Config.ViewImage -> config.source
        is Config.ViewVideo -> config.source
        else -> null
    } ?: return
    val id = requireNotNull(config.mediaSource())
    val cancel = source.observeRemoval { if (active() === config) invalidate(id) }
    lifecycle.doOnDestroy { cancel() }
}

// Retained lists can still propagate updates and deletions while another destination is active.
private fun ComponentOutput.opensFromList(config: Config): Boolean =
    config is Config.ListTimeline && this is ComponentOutput.SingleStatus &&
        this !is ComponentOutput.SingleStatus.Updated && this !is ComponentOutput.SingleStatus.Deleted

private fun ComponentOutput.isStaleOutput(config: Config, current: () -> Boolean): Boolean {
    if (config == Config.Main) return !current()
    if (this !is ComponentOutput.Common.ErrorCaught) return false
    // Auth handles invalid credentials itself. Public lookups cannot expire another session.
    return if (config == Config.Auth) (throwable as? TackleException)?.action == TackleException.Action.LOGOUT else !current()
}

private fun ComponentOutput.opensPostMenuDestination(): Boolean =
    this is ComponentOutput.SingleStatus.QuotesRequested ||
        this is ComponentOutput.SingleStatus.ReactionsRequested || this is ComponentOutput.SingleStatus.ReportRequested

private fun ComponentOutput.requiresActiveSession(config: Config): Boolean {
    val history = this is ComponentOutput.SingleStatus.HistoryRequested
    val description = this is ComponentOutput.SingleStatus.AlternateTextClicked
    val media = this is ComponentOutput.SingleStatus.ViewImage || this is ComponentOutput.SingleStatus.ViewVideo
    val composing = this is ComponentOutput.SingleStatus.QuoteCalled || this is ComponentOutput.SingleStatus.ReplyCalled
    val edit = this is ComponentOutput.SingleStatus.EditRequested ||
        (config is Config.Edit && this != ComponentOutput.StatusEditor.BackButtonClicked)
    return history || description || media || composing || edit || opensPostMenuDestination()
}

private fun ComponentContext.routeOutput(
    config: Config,
    current: () -> Boolean,
    active: () -> Config,
    dispatch: (ComponentOutput) -> Unit,
): (ComponentOutput) -> Unit {
    return output@{ event ->
        if (lifecycle.state == Lifecycle.State.DESTROYED) return@output
        if (event.isStaleOutput(config, current)) return@output
        val lists = event == ComponentOutput.HomeTab.ListsRequested || config is Config.ListTimeline
        val protected = event.requiresActiveSession(config)
        val account = config is Config.AccountProfile || event is ComponentOutput.ProfileTab
        val scoped = protected || lists || account
        if (scoped && !current()) return@output
        val requiresActive = protected || config is Config.Edit || event is ComponentOutput.ProfileTab || event.opensFromList(config)
        if (requiresActive && active() != config) return@output
        val statusId = config.mediaSource()
        if (event is ComponentOutput.SingleStatus.AlternateTextClicked && statusId != null) {
            dispatch(event.copy(statusId = statusId))
        } else {
            dispatch(event)
        }
    }
}


private class SessionRoutes(private val session: SessionManager) {
    private var mainRevision: Long? = null

    @Serializable
    private data class SavedRoutes(val revision: Long?, val routes: List<Config>)

    fun enter() {
        mainRevision = session.sessionRevision?.value
    }

    fun leave() {
        mainRevision = null
    }

    // A retained media payload cannot be revalidated against a fresh session.
    fun save(routes: List<Config>, forSave: (Config) -> Config): SerializableContainer =
        SerializableContainer(SavedRoutes(mainRevision, routes.withoutViewers().map(forSave)), SavedRoutes.serializer())

    fun restore(container: SerializableContainer): List<Config> {
        val saved = container.consumeRequired(SavedRoutes.serializer())
        return if (session.canRestore(saved.revision)) saved.routes.withoutViewers() else listOf(Config.Auth)
    }

    fun observeReplacement(scope: CoroutineScope, recheck: () -> Unit) {
        val revisions = session.sessionRevision ?: return
        scope.launch {
            revisions.collectLatest { revision ->
                val previous = mainRevision ?: return@collectLatest
                if (revision == previous) return@collectLatest
                // Coalesce synchronous identity changes. The old child cannot emit commands in the meantime.
                delay(1)
                if (mainRevision == previous && revisions.value == revision) recheck()
            }
        }
    }
}

private class Revocation(dispatchers: TackleDispatchers) : InstanceKeeper.Instance {
    val handler = TackleExceptionHandler()
    private val scope = CoroutineScope(dispatchers.main)

    // Editing the server or cancelling an OAuth attempt does not end the signed-out visit.
    private var signedOutVisit: Any? = null

    fun signedIn() {
        signedOutVisit = null
    }

    fun start(revoke: suspend () -> Unit) {
        val visit = Any()
        signedOutVisit = visit
        scope.launch {
            try {
                revoke()
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                if (signedOutVisit === visit) handler.reportRevocationFailure { signedOutVisit === visit }
            }
        }
    }

    override fun onDestroy() = scope.cancel()
}

private class EditorChildren(
    private val factory: EditorFactory,
    private val session: SessionManager,
    private val ownId: () -> String,
    private val onPostConfirmed: () -> Unit,
) {
    fun create(
        context: ComponentContext,
        config: Config.Editor,
        output: (ComponentOutput) -> Unit,
        active: () -> Config,
    ): Child.Editor {
        val send = if (config.direct || config.reply != null || config.quote != null) output else {
            publicationOutput(output) { context.lifecycle.state == Lifecycle.State.RESUMED && active() == config }
        }
        return Child.Editor(factory(context, config.reply, config.quote, config.direct, send), config.direct)
    }

    private fun publicationOutput(output: (ComponentOutput) -> Unit, visible: () -> Boolean): (ComponentOutput) -> Unit {
        val current = session.currentSessionCheck()
        var completed = false
        return { event ->
            if (!completed && event is ComponentOutput.StatusEditor.StatusPublished) {
                // Consume even in the background. A resumed or replacement editor must never replay feedback.
                completed = true
                if (visible() && current() && event.status.isOrdinaryPost(ownId())) onPostConfirmed()
            }
            output(event)
        }
    }
}

private fun Status.isOrdinaryPost(owner: String): Boolean =
    owner.isNotBlank() && account.id == owner && id.isNotBlank() && visibility < StatusVisibility.DIRECT &&
        inReplyToId.isBlank() && inReplyToAccountId.isBlank() && reblog == null && quote == null && editedAt == null

private class EditorNavigation(
    private val stack: Value<ChildStack<Config, Child>>,
    private val scope: CoroutineScope,
    private val childNavigation: StackNavigation<Config>,
    private val session: SessionManager,
) {
    private var openingQuote: QuoteTarget? = null
    private var openingEditor: Job? = null

    fun onPublished(status: Status) {
        val editor = stack.active.configuration as? Config.Editor ?: return
        stack.value.backStack.forEach { (it.instance as? Child.Inbox)?.component?.refresh() }
        if (editor.reply == null) {
            childNavigation.pop()
            (stack.active.instance as? Child.Main)?.component?.showCreatedStatus(status)
            return
        }

        val history = stack.value.backStack
        val previous = history.lastOrNull()?.instance
        var returnToThread = false
        history.forEach { entry ->
            val child = entry.instance
            if (child is Child.Thread && child.component.showReply(status) && child === previous) {
                returnToThread = true
            }
        }
        if (returnToThread) {
            childNavigation.pop()
        } else {
            childNavigation.replaceCurrent(Config.Thread(status.id))
        }
    }

    fun open(config: Config.Editor) {
        val origin = stack.active.instance
        if (origin is Child.Editor) return
        openingEditor?.cancel()
        openingQuote = config.quote
        val model = stack.value.items.firstNotNullOfOrNull { (it.instance as? Child.Main)?.preferences?.model }
        if (model == null || !model.value.loading || !model.value.useServerPreferences) {
            childNavigation.pushNew(config)
            return
        }

        // Never overwrite edits with a late response. Give the first request a short head start.
        val current = session.currentSessionCheck()
        openingEditor = scope.launch {
            withTimeoutOrNull(EDITOR_DEFAULTS_WAIT_MS) {
                callbackFlow {
                    val subscription = model.subscribe { trySend(it) }
                    awaitClose { subscription.cancel() }
                }.first { !it.loading || !it.useServerPreferences }
            }
            if (stack.active.instance === origin && current()) childNavigation.pushNew(config)
        }
    }

    fun forSave(config: Config): Config {
        if (config !is Config.Editor || config.quote == null) return config
        val entry = stack.value.items.firstOrNull { it.configuration == config }
        val editor = (entry?.instance as? Child.Editor)?.component
        // Retain the quote constraints, never convert an unavailable quote to an ordinary post.
        return if (editor?.model?.value?.sourceUnavailable == false) config
        else config.copy(quote = config.quote.copy(id = "", acct = ""))
    }

    fun checkSource(id: String, status: Status? = null) {
        fun rejected(target: QuoteTarget?): Boolean = target?.id == id && !target.authorizedBy(status)
        if (rejected(openingQuote)) openingEditor?.cancel()
        for (entry in stack.value.items) {
            val config = entry.configuration as? Config.Editor ?: continue
            if (rejected(config.quote)) (entry.instance as Child.Editor).component.invalidateQuote()
        }
    }

    fun cancel() {
        openingEditor?.cancel()
        openingQuote = null
    }
}

private fun Child.Moderation.back(pop: () -> Unit) {
    val model = component.model.value
    when {
        model.confirmation != null -> component.onCancel(requireNotNull(model.confirmation))
        model.report != null -> component.onCloseReport()
        !model.busy -> pop()
    }
}

private fun Child.deferPush(): Boolean = when (this) {
    is Child.Privacy, is Child.Auth, is Child.Editor, is Child.Edit -> true
    is Child.AccountProfile -> component.model.value.let { it.dirtyNote || (it.detail != null && it.relationshipBusy) }
    is Child.FeaturedTags -> component.model.value.let { it.busy || it.draft.isNotEmpty() || it.removalId != null || it.changeFailed }
    is Child.Reactions -> component.model.value.let { it.busy || it.draft.isNotEmpty() || it.removalId != null || it.changeFailed }
    is Child.Moderation -> component.model.value.deferNavigation
    is Child.Collections -> component.model.value.draft != null
    is Child.Filters -> component.model.value.draft != null
    is Child.Lists -> component.model.value.let { it.editor != null || it.removal != null || it.pendingMembership != null }
    else -> false
}

private fun Child.accountBlocked(accountId: String) {
    when (this) {
        is Child.Main -> component.onAccountBlocked(accountId)
        is Child.Collections -> component.onAccountBlocked(accountId)
        is Child.Inbox -> component.onAccountBlocked(accountId)
        is Child.AccountProfile -> component.onReaderBlocksChanged(accountId)
        else -> Unit
    }
}

private fun Child.refreshAfterSafetyChange() {
    when (this) {
        is Child.Main -> component.refreshAfterSafetyChange()
        is Child.Inbox -> component.refreshAfterSafetyChange()
        is Child.Quotes -> component.refreshAfterSafetyChange()
        is Child.Thread -> component.refreshAfterSafetyChange()
        is Child.AccountProfile -> component.retainedFeeds.forEach { it.refreshAfterSafetyChange() }
        is Child.ViewTimeline -> component.refreshAfterSafetyChange()
        else -> Unit
    }
}


private suspend fun AuthorizedApi.loadProfile(config: Config.AccountProfile, current: () -> Boolean) =
    if (config.id.isNotBlank()) {
        getAccount(config.id).also { require(it.id == config.id) }
    } else {
        ProfileManager(this, current).resolve(config.address)
    }

private suspend fun AuthorizedApi.reactionPage(config: Config.Reactions, cursor: String?) =
    when (config.section) {
        ProfileSection.ENDORSEMENTS -> getEndorsements(cursor)
        ProfileSection.FOLLOWERS -> accountConnections(config.id, true, cursor)
        ProfileSection.FOLLOWING -> accountConnections(config.id, false, cursor)
        null -> if (config.reblogs) getRebloggedBy(config.id, cursor)
            else getFavouritedBy(config.id, cursor)
        else -> error("Expected an account list")
    }

private fun StatusDependencies.safetyChild(
    config: Config.Safety,
    componentContext: ComponentContext,
    output: (ComponentOutput) -> Unit,
    session: SessionManager,
    dispatchers: TackleDispatchers,
    refresh: () -> Unit,
    blocked: (String) -> Unit,
    back: () -> Unit,
): Child = when (config) {
    Config.Filters -> Child.Filters(
        FiltersComponentDefault(
            componentContext, api, { instance()?.config?.mastodonApiVersion }, dispatchers.main,
            onError = { output(ComponentOutput.Common.ErrorCaught(it)) },
            session = session.profileRequest(session.currentSessionCheck()),
            revisions = session.sessionRevision,
            onChanged = refresh,
        )
    )

    is Config.Moderation -> Child.Moderation(
        ModerationComponentDefault(
            componentContext, api, config.accountId, config.handle, dispatchers.main,
            onError = { output(ComponentOutput.Common.ErrorCaught(it)) },
            initialPostId = config.postId,
            pendingModeration = session.pendingModeration(),
            session = session.profileRequest(session.currentSessionCheck()),
            revisions = session.sessionRevision,
            onAccountBlocked = blocked,
            onAccountUnblocked = session::onAccountUnblocked,
            onChanged = refresh,
        )
    )

    Config.FeaturedTags -> Child.FeaturedTags(
        FeaturedTagsComponentDefault(
            componentContext, dispatchers, api, back, session.management(),
        ) {
            output(ComponentOutput.Common.ErrorCaught(it))
        }
    )
}

private fun ChildStack<Config, Child>.handleBack(pop: () -> Unit) {
    when (val child = active.instance) {
        is Child.Privacy -> if (child.component.preferences?.cancelPrompt() == false) {
            if (child.component.model.value.stage == PrivacyComponent.Stage.IDLE) {
                pop()
            } else {
                child.component.onAction(PrivacyComponent.Action.CANCEL)
            }
        }
        Child.Preferences -> if (preferences()?.cancelPrompt() != true) pop()
        is Child.Scheduled -> if (child.component.details.value.child != null) child.component.onBack() else pop()
        is Child.Quotes -> child.component.onBack()
        is Child.Edit -> child.component.onBack()
        is Child.Editor -> child.component.onBackButtonClick()
        is Child.AccountProfile -> child.component.onBack()
        is Child.FeaturedTags -> child.component.onBack()
        is Child.Reactions -> child.component.onBack()
        is Child.Lists -> child.component.onBack()
        is Child.Collections -> child.component.onClose()
        is Child.Filters -> if (child.component.model.value.atRoot) pop() else child.component.onBack()
        is Child.Moderation -> child.back(pop)
        else -> pop()
    }
}
