package com.sedsoftware.tackle.discover.discovery.integration

import com.arkivanov.essenty.lifecycle.Lifecycle
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent.Article
import com.sedsoftware.tackle.utils.extension.webDestination
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.HashTag
import com.sedsoftware.tackle.main.model.withUpdatedStatus
import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.backhandler.BackCallback
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.sedsoftware.tackle.discover.discovery.DirectoryEditor
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent.Feedback
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent.Model
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent.Section
import com.sedsoftware.tackle.discover.discovery.domain.DiscoveryPrivacy
import com.sedsoftware.tackle.discover.discovery.domain.DiscoveryManager
import com.sedsoftware.tackle.discover.discovery.domain.DiscoveryManager.Cursor
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.ComponentOutput.SingleStatus
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.DiscoveryApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

private const val NOT_FOUND = 404
private const val NOT_IMPLEMENTED = 501

class DiscoveryComponentDefault(
    componentContext: ComponentContext,
    api: DiscoveryApi,
    mastodonApiVersion: suspend () -> Int?,
    initialSection: Section = Section.Tags,
    dispatcher: CoroutineDispatcher = Dispatchers.Main,
    private val onTagChanged: (HashTag) -> Unit = {},
    private val sessionActive: () -> Boolean = { true },
    privacy: DiscoveryPrivacy = DiscoveryPrivacy(),
    private val output: (ComponentOutput) -> Unit,
) : DiscoveryComponent, ComponentContext by componentContext {
    private val manager = DiscoveryManager(api, privacy, sessionActive, mastodonApiVersion)
    private val scope = CoroutineScope(dispatcher)
    private val initial = initialSection as? Section.Directory ?: Section.Directory()
    private val state = MutableValue(Model(section = initialSection, initialDirectory = initial))
    private val filters = MutableStateFlow<DirectoryEditor?>(null)
    override val editor: StateFlow<DirectoryEditor?> = filters
    private var destroyed = false
    private var saving = false
    private var failureNumber = 0L

    // Each overview tab owns its continuation and any explicit retry.
    private data class SavedPage(val model: Model, val cursor: Cursor?, val retry: (() -> Unit)?, val seen: Set<Cursor>)
    private val pages = mutableMapOf<Section, SavedPage>()
    override val model: Value<Model> = state
    // Row actions can finish on another screen while a page is in flight.
    private val pendingChanges = mutableListOf<(List<Status>) -> List<Status>>()
    private var next: Cursor? = null
    private val seen = mutableSetOf<Cursor>()
    private var retry: (() -> Unit)? = null
    private var pending: Job? = null
    private val back = BackCallback(isEnabled = false) {
        filters.value?.cancel() ?: state.value.article?.let(::onDismissArticle) ?: onCloseLink()
    }
    private var previousLinks: SavedPage? = null

    init {
        backHandler.register(back)
        // A delayed page in either visit can restrict a row already mounted in the other.
        val unsubscribe = privacy.subscribe {
            if (!destroyed && state.value.statuses.isNotEmpty()) {
                val current = state.value
                val visible = privacy.visible(current.statuses)
                if (visible != current.statuses) state.value = current.copy(statuses = visible)
            }
        }
        lifecycle.subscribe(object : Lifecycle.Callbacks {
            override fun onResume() {
                canUseSession()
            }
        })
        lifecycle.doOnDestroy {
            destroyed = true
            filters.value = null
            retry = null
            pages.clear()
            unsubscribe()
            previousLinks = null
            pendingChanges.clear()
            backHandler.unregister(back)
            scope.cancel()
        }
        onRefresh()
    }

    override fun onOpenFilters() {
        val applied = state.value.section as? Section.Directory ?: return
        if (destroyed || filters.value != null) return
        back.isEnabled = true
        filters.value = DirectoryEditor(applied, initial) { owner, selection ->
            if (filters.value === owner) {
                back.isEnabled = false
                filters.value = null
                if (selection != null) onSection(selection)
            }
        }
    }

    private fun Model.hasRows() = listOf(accounts, tags, links, statuses).any { it.isNotEmpty() }

    override fun onSection(section: Section) {
        val current = state.value
        if (!canUseSession() || saving || section == current.section) return
        if (section is Section.Link) return onOpenLink(section.url)
        filters.value?.cancel()
        pending?.cancel()
        pendingChanges.clear()
        previousLinks = null
        back.isEnabled = false
        val overview = current.section in listOf(Section.Tags, Section.Links, Section.Posts, current.people)
        val populated = current.hasMore || current.hasRows()
        if (overview && (!current.busy || populated)) {
            pages[current.section] = snapshot(current)
        }
        val directory = section as? Section.Directory ?: current.directory
        if (directory != current.directory) pages.remove(current.directory)
        val people = when (section) {
            is Section.Directory, Section.Suggestions -> section
            else -> current.people
        }
        val page = pages.remove(section)
        next = page?.cursor
        seen.clear()
        page?.let { seen.addAll(it.seen) }
        retry = page?.retry
        state.value = (page?.model ?: Model(section = section)).copy(
            initialDirectory = initial, directory = directory, people = people,
            statuses = manager.privacy.visible(page?.model?.statuses.orEmpty()),
        )
        if (page == null) onRefresh()
    }

    private fun snapshot(current: Model) =
        SavedPage(current.copy(busy = false, article = null), next, retry, seen.toSet())

    override fun invalidateResults() {
        if (!canUseSession()) return
        filters.value?.cancel()
        pages.clear()
        pending?.cancel()
        saving = false
        onCloseLink()
        next = null
        state.value = state.value.fresh()
        onRefresh()
    }

    private fun Model.fresh() = Model(section = section, initialDirectory = initial, directory = directory, people = people)

    override fun updateStatus(status: Status) {
        if (!canUseSession()) return
        manager.privacy.observe(listOf(status))
        changePosts { manager.privacy.visible(it.withUpdatedStatus(status)) }
    }

    override fun removeStatus(statusId: String) {
        if (!canUseSession()) return
        manager.privacy.remove(statusId)
        changePosts(manager.privacy::visible)
    }

    private fun changePosts(transform: (List<Status>) -> List<Status>) {
        val current = state.value
        pages[Section.Posts]?.let { saved ->
            pages[Section.Posts] = saved.copy(model = saved.model.copy(statuses = transform(saved.model.statuses)))
        }
        if (current.section != Section.Posts && current.section !is Section.Link) return
        if (current.busy) pendingChanges += transform
        state.value = current.copy(statuses = transform(current.statuses))
    }

    override fun onTagChanged(tag: HashTag) {
        val current = state.value
        if (!canUseSession() || current.section != Section.FollowedTags) return
        pending?.cancel()
        retry = null
        val others = current.tags.filterNot { it.name.equals(tag.name, ignoreCase = true) }
        val tags = if (tag.following) listOf(tag) + others else others
        state.value = current.copy(tags = tags, busy = false, feedback = null)
    }

    override fun onRefresh() {
        if (!state.value.linkClosed) load(null)
    }

    override fun onLoadMore() {
        if (state.value.feedback == null) next?.let { load(it) }
    }

    override fun onRetry() {
        retry?.invoke()
    }

    private fun load(cursor: Cursor?) {
        request(Feedback.LOAD_FAILED) { current ->
            val base = if (cursor == null) current.fresh() else current
            val page = manager.load(base, cursor ?: Cursor())
            currentCoroutineContext().ensureActive()
            if (cursor == null) seen.clear()
            next = page.next?.takeIf { seen.add(it) }
            page.model.copy(hasMore = next != null, statuses = pendingChanges.fold(page.model.statuses) { posts, apply -> apply(posts) })
        }
    }

    override fun onTagClick(name: String) {
        if (canUseSession() && state.value.tags.any { it.name == name }) output(SingleStatus.HashTagClicked(name))
    }

    override fun onAccountClick(id: String) {
        if (!destroyed && state.value.accounts.any { it.id == id }) output(SingleStatus.AuthorRequested(id))
    }

    override fun onStatusClick(id: String) {
        if (!canUseSession()) return
        val post = state.value.statuses.firstOrNull { it.id == id } ?: return
        output(SingleStatus.ThreadRequested(post.reblog?.id ?: post.id))
    }

    override fun onSelectArticle(url: String) {
        val current = state.value
        if (!canUseSession() || current.busy) return
        if (current.article != null || current.section != Section.Links) return
        val card = current.links.firstOrNull { it.url == url } ?: return
        back.isEnabled = true
        state.value = current.copy(article = Article(card))
    }

    override fun onDismissArticle(article: Article) {
        if (!canUseSession() || state.value.article !== article) return
        back.isEnabled = false
        state.value = state.value.copy(article = null)
    }

    override fun onWebsite(article: Article): String? {
        if (!canUseSession() || state.value.article !== article) return null
        val url = article.card.url
        if (webDestination(url)?.url != url) return null
        onDismissArticle(article)
        return url
    }

    private fun Model.allowsLink(url: String): Boolean {
        val selected = article?.card?.url
        return canOpenLink && section == Section.Links && (selected == null || selected == url) &&
            webDestination(url)?.url == url && links.any { it.url == url }
    }

    override fun onOpenLink(url: String) {
        val current = state.value
        if (!canUseSession() || current.busy) return
        if (!current.allowsLink(url)) return
        previousLinks = snapshot(current)
        back.isEnabled = true
        next = null
        retry = null
        seen.clear()
        val timeline = current.fresh().copy(section = Section.Link(url))
        state.value = timeline
        if (state.value === timeline) onRefresh()
    }

    override fun onCloseLink() {
        if (!canUseSession()) return
        state.value.article?.let { return onDismissArticle(it) }
        val saved = previousLinks ?: return
        pending?.cancel()
        previousLinks = null
        pendingChanges.clear()
        retry = saved.retry
        back.isEnabled = false
        seen.clear()
        seen.addAll(saved.seen)
        next = saved.cursor
        state.value = if (state.value.feedback == Feedback.LINK_UNSUPPORTED) saved.model.copy(canOpenLink = false) else saved.model
    }

    override fun onDismissSuggestion(id: String) {
        val current = state.value
        if (current.section != Section.Suggestions || current.accounts.none { it.id == id }) return
        request(Feedback.SAVE_FAILED) {
            manager.dismiss(id)
            it.copy(accounts = it.accounts.filterNot { account -> account.id == id })
        }
    }

    override fun onSetFollowing(following: Boolean) {
        val tag = state.value.tag ?: return
        if (tag.following == following) return
        request(Feedback.SAVE_FAILED) {
            val response = manager.setFollowing(tag, following)
            // Writes confirm relationship state. Only the detail read owns the displayed week.
            val updated = response.copy(history = tag.history)
            currentCoroutineContext().ensureActive()
            if (sessionActive()) onTagChanged.invoke(updated)
            it.copy(tag = updated)
        }
    }

    private fun canUseSession(): Boolean {
        if (destroyed) return false
        if (sessionActive()) return true
        pending?.cancel()
        retry = null
        next = null
        previousLinks = null
        back.isEnabled = false
        pages.clear()
        pendingChanges.clear()
        saving = false
        state.value = if (state.value.section is Section.Link) Model(section = Section.Links) else state.value.fresh()
        return false
    }

    private fun request(failure: Feedback, operation: suspend (Model) -> Model) {
        val current = state.value
        if (!canUseSession() || current.busy || current.article != null) return
        saving = failure == Feedback.SAVE_FAILED
        retry = null
        pendingChanges.clear()
        val job = scope.launch(start = CoroutineStart.LAZY) {
            if (!canUseSession()) return@launch
            val result = runCatching { operation(current.copy(feedback = null)) }
            ensureActive()
            if (!canUseSession()) return@launch
            pendingChanges.clear()
            saving = false
            state.value = result.getOrElse { error ->
                if (error is CancellationException) throw error
                if (error is TackleException && error.action == TackleException.Action.LOGOUT) {
                    output(ComponentOutput.Common.ErrorCaught(error))
                    ensureActive()
                }
                val readingPeople = failure == Feedback.LOAD_FAILED && current.section == current.people
                if (readingPeople &&
                    error is TackleException.RemoteServerException && error.code in listOf(NOT_FOUND, NOT_IMPLEMENTED)
                ) {
                    return@getOrElse state.value.copy(busy = false, feedback = Feedback.PEOPLE_UNAVAILABLE)
                }
                retry = { request(failure, operation) }
                failureNumber++
                state.value.copy(busy = false, feedback = failure, failureNumber = failureNumber)
            }.copy(writing = false)
        }
        // A synchronous observer may switch sections on the busy notification.
        pending = job
        state.value = current.copy(busy = true, writing = saving, feedback = null)
        job.start()
    }
}
