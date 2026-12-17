package com.sedsoftware.tackle.discover.discovery.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.backhandler.BackCallback
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent.Feedback
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent.Model
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent.Section
import com.sedsoftware.tackle.discover.discovery.domain.DiscoveryManager
import com.sedsoftware.tackle.discover.discovery.domain.DiscoveryManager.Cursor
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.ComponentOutput.SingleStatus
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.DiscoveryApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

class DiscoveryComponentDefault(
    componentContext: ComponentContext,
    api: DiscoveryApi,
    mastodonApiVersion: suspend () -> Int?,
    initialSection: Section = Section.Tags,
    dispatcher: CoroutineDispatcher = Dispatchers.Main,
    private val output: (ComponentOutput) -> Unit,
) : DiscoveryComponent, ComponentContext by componentContext {
    private val manager = DiscoveryManager(api, mastodonApiVersion)
    private val scope = CoroutineScope(dispatcher)
    private val state = MutableValue(Model(section = initialSection))
    override val model: Value<Model> = state
    private var next: Cursor? = null
    private val seen = mutableSetOf<Cursor>()
    private var retry: (() -> Unit)? = null
    private var pending: Job? = null
    private val back = BackCallback(isEnabled = false) { onCloseLink() }
    private var previousLinks: Pair<Model, Cursor?>? = null

    init {
        backHandler.register(back)
        lifecycle.doOnDestroy {
            backHandler.unregister(back)
            scope.cancel()
        }
        onRefresh()
    }

    override fun onSection(section: Section) {
        if (state.value.busy || section == state.value.section) return
        if (section is Section.Link) return onOpenLink(section.url)
        previousLinks = null
        back.isEnabled = false
        next = null
        state.value = Model(section = section)
        onRefresh()
    }

    override fun onRefresh() = load(null)

    override fun onLoadMore() {
        if (state.value.feedback == null) next?.let { load(it) }
    }

    override fun onRetry() {
        retry?.invoke()
    }

    private fun load(cursor: Cursor?) {
        request(Feedback.LOAD_FAILED) { current ->
            val base = if (cursor == null) Model(section = current.section) else current
            val page = manager.load(base, cursor ?: Cursor())
            currentCoroutineContext().ensureActive()
            if (cursor == null) seen.clear()
            next = page.next?.takeIf { seen.add(it) }
            page.model.copy(hasMore = next != null)
        }
    }

    override fun onTagClick(name: String) {
        if (state.value.tags.any { it.name == name }) output(SingleStatus.HashTagClicked(name))
    }

    override fun onAccountClick(id: String) {
        if (state.value.accounts.any { it.id == id }) output(SingleStatus.AuthorRequested(id))
    }

    override fun onStatusClick(id: String) {
        if (state.value.statuses.any { it.id == id }) output(SingleStatus.ThreadRequested(id))
    }

    override fun onOpenLink(url: String) {
        val current = state.value
        if (current.busy || !current.canOpenLink) return
        if (url.isBlank() || current.links.none { it.url == url }) return
        previousLinks = current.copy(feedback = null) to next
        back.isEnabled = true
        next = null
        state.value = Model(section = Section.Link(url))
        onRefresh()
    }

    override fun onCloseLink() {
        val (links, cursor) = previousLinks ?: return
        pending?.cancel()
        previousLinks = null
        retry = null
        back.isEnabled = false
        seen.clear()
        next = cursor
        state.value = links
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
            it.copy(tag = manager.setFollowing(tag, following))
        }
    }

    private fun request(failure: Feedback, operation: suspend (Model) -> Model) {
        val current = state.value
        if (current.busy) return
        retry = null
        state.value = current.copy(busy = true, feedback = null)
        pending = scope.launch {
            val result = runCatching { operation(current.copy(feedback = null)) }
            ensureActive()
            state.value = result.getOrElse { error ->
                if (error is CancellationException) throw error
                if (error is TackleException && error.action == TackleException.Action.LOGOUT) {
                    output(ComponentOutput.Common.ErrorCaught(error))
                }
                retry = { request(failure, operation) }
                current.copy(feedback = failure)
            }
        }
    }
}
