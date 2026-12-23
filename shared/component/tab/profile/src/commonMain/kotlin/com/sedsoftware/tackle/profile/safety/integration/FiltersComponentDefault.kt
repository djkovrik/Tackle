package com.sedsoftware.tackle.profile.safety.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.backhandler.BackCallback
import com.arkivanov.essenty.lifecycle.Lifecycle
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.PostRequest
import com.sedsoftware.tackle.domain.api.SafetyFiltersApi
import com.sedsoftware.tackle.domain.model.Filter
import com.sedsoftware.tackle.profile.safety.FiltersComponent
import com.sedsoftware.tackle.profile.safety.FiltersComponent.Draft
import com.sedsoftware.tackle.profile.safety.FiltersComponent.Model
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class FiltersComponentDefault(
    componentContext: ComponentContext,
    private val api: SafetyFiltersApi,
    private val apiVersion: suspend () -> Int?,
    dispatcher: CoroutineDispatcher = Dispatchers.Main,
    private val onError: (Throwable) -> Unit = {},
    private val session: PostRequest? = null,
    revisions: StateFlow<Long>? = null,
    private val onChanged: () -> Unit,
) : FiltersComponent, ComponentContext by componentContext {
    private val scope = CoroutineScope(dispatcher + (session ?: EmptyCoroutineContext))
    private val state = MutableValue(Model())
    override val model: Value<Model> = state

    init {
        val back = BackCallback { onBack() }
        val subscription = state.subscribe { back.isEnabled = !it.atRoot }
        backHandler.register(back)
        lifecycle.doOnDestroy {
            subscription.cancel()
            backHandler.unregister(back)
            scope.cancel()
            state.value = Model(expiredSession = true)
        }
        if (revisions != null) scope.launch {
            revisions.collect {
                if (!sessionActive()) {
                    state.value = Model(expiredSession = true)
                    scope.cancel()
                }
            }
        }
        onReload()
    }

    private fun sessionActive() = scope.isActive && session?.current?.invoke() != false

    override fun canNavigate() = lifecycle.state == Lifecycle.State.RESUMED

    override fun onReload() {
        if (state.value.atRoot) request {
            val version = runCatching { apiVersion() }.onFailure { if (it is CancellationException) throw it }.getOrNull()
            if (!sessionActive()) throw CancellationException()
            it.copy(filters = api.getFilters(), supportsBlur = (version ?: 0) >= BLUR_VERSION)
        }
    }

    override fun onOpen(id: String) {
        if (state.value.atRoot && state.value.filters.any { it.id == id }) {
            request(openId = id) { model ->
                val filter = api.getFilter(id)
                check(filter.id == id)
                model.select(filter)
            }
        }
    }

    override fun onEdit(draft: Draft) {
        val current = state.value
        if (!sessionActive() || current.busy || current.confirmDiscard) return
        if (draft !is Draft.Group && current.selected == null) return
        state.value = current.copy(draft = draft, failed = false, failedOpenId = null)
    }

    override fun onSave() {
        val current = state.value
        val draft = current.draft ?: return
        if (!current.canSave || current.confirmDiscard) return
        request(write = true) { model ->
            val filter = model.selected
            val updated = when (draft) {
                is Draft.Group -> if (filter == null) api.createFilter(draft.update()) else api.updateFilter(filter.id, draft.update())
                is Draft.Keyword -> saveKeyword(requireNotNull(filter), draft)
                is Draft.Post -> {
                    requireNotNull(filter)
                    val post = api.addFilterStatus(filter.id, draft.statusId.trim())
                    filter.copy(statuses = filter.statuses + post)
                }
            }
            model.select(updated)
        }
    }

    private suspend fun saveKeyword(filter: Filter, draft: Draft.Keyword): Filter {
        val id = draft.id
        val item = if (id == null) {
            api.addFilterKeyword(filter.id, draft.text.trim(), draft.wholeWord)
        } else {
            require(filter.keywords.any { it.id == id })
            api.updateFilterKeyword(id, draft.text.trim(), draft.wholeWord)
        }
        return filter.copy(keywords = filter.keywords.filterNot { it.id == id } + item)
    }

    override fun onDelete() {
        val filter = state.value.selected ?: return
        if (state.value.draft == null) {
            request(write = true) { model ->
                api.deleteFilter(filter.id)
                model.copy(filters = model.filters - filter, selectedId = null)
            }
        }
    }

    override fun onRemoveKeyword(id: String) {
        val filter = state.value.selected ?: return
        if (state.value.draft == null && filter.keywords.any { it.id == id }) {
            request(write = true) { model ->
                api.deleteFilterKeyword(id)
                model.select(filter.copy(keywords = filter.keywords.filterNot { it.id == id }))
            }
        }
    }

    override fun onRemovePost(id: String) {
        val filter = state.value.selected ?: return
        if (state.value.draft == null && filter.statuses.any { it.id == id }) {
            request(write = true) { model ->
                api.deleteFilterStatus(id)
                model.select(filter.copy(statuses = filter.statuses.filterNot { it.id == id }))
            }
        }
    }

    override fun onBack() {
        val current = state.value
        if (!sessionActive() || current.busy) return
        state.value = when {
            current.confirmDiscard -> current.copy(confirmDiscard = false)
            current.draft != null -> current.copy(confirmDiscard = true)
            else -> current.copy(selectedId = null, failed = false, failedOpenId = null)
        }
    }

    override fun onDiscard(discard: Boolean) {
        val current = state.value
        if (sessionActive() && current.confirmDiscard) {
            state.value = current.copy(confirmDiscard = false, draft = if (discard) null else current.draft, failed = false)
        }
    }

    private fun Model.select(filter: Filter): Model {
        val updated = if (filters.any { it.id == filter.id }) filters.map { if (it.id == filter.id) filter else it } else filters + filter
        return copy(filters = updated, selectedId = filter.id, draft = null)
    }

    private fun request(write: Boolean = false, openId: String? = null, operation: suspend (Model) -> Model) {
        val previous = state.value
        if (!sessionActive() || previous.busy) return
        val start = previous.copy(failed = false, failedOpenId = null, requestNumber = previous.requestNumber + 1)
        state.value = start.copy(busy = true)
        scope.launch {
            if (!sessionActive()) return@launch
            val result = runCatching { operation(start) }.onFailure { if (it is CancellationException) throw it }
            ensureActive()
            if (!sessionActive()) return@launch
            state.value = result.getOrNull() ?: start.copy(failed = true, failedOpenId = openId)
            val failure = result.exceptionOrNull() as? TackleException
            if (failure?.action == TackleException.Action.LOGOUT) onError(failure)
            if (write && result.isSuccess) onChanged()
        }
    }

    private companion object {
        const val BLUR_VERSION = 5
    }
}
