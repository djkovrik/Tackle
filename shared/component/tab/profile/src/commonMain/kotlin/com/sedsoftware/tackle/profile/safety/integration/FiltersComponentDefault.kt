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
import com.sedsoftware.tackle.profile.safety.FiltersComponent.Expiry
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
            it.copy(filters = catalog(), supportsBlur = (version ?: 0) >= BLUR_VERSION)
        }
    }

    override fun onOpen(id: String) {
        if (canNavigate() && state.value.atRoot && state.value.filters.any { it.id == id }) {
            request(openId = id) { model ->
                val filter = api.getFilter(id).checked()
                check(filter.id == id)
                model.select(filter)
            }
        }
    }

    override fun onEdit(draft: Draft) {
        val current = state.value
        if (!canNavigate() || !sessionActive() || current.busy) return
        if (current.confirmDiscard || current.needsCheck || !current.accepts(draft)) return
        state.value = current.copy(
            draft = draft, failed = false, failedOpenId = null, savedRuleId = null,
            editorId = if (current.draft == null) current.editorId + 1 else current.editorId,
        )
    }

    private fun Model.accepts(input: Draft): Boolean {
        val previous = draft
        return when (input) {
            is Draft.Group -> previous == null || previous is Draft.Group
            is Draft.Post -> selected != null && (previous == null || previous is Draft.Post)
            is Draft.Keyword -> {
                val known = input.id == null || selected?.keywords?.any { it.id == input.id } == true
                known && selected != null && (previous == null || previous is Draft.Keyword && previous.id == input.id)
            }
        }
    }

    override fun onSave() {
        val current = state.value
        val draft = current.draft ?: return
        if (!canNavigate() || !current.canSave) return
        request(write = true) { model ->
            if (model.needsCheck) return@request reconcile(model, draft)
            val filter = model.selected
            val updated = when (draft) {
                is Draft.Group -> {
                    val result = if (filter == null) api.createFilter(draft.update()) else api.updateFilter(filter.id, draft.update())
                    check(if (filter == null) model.filters.none { it.id == result.id } else result.id == filter.id)
                    result
                }
                is Draft.Keyword -> saveKeyword(requireNotNull(filter), draft)
                is Draft.Post -> {
                    requireNotNull(filter)
                    val post = api.addFilterStatus(filter.id, draft.statusId.trim())
                    filter.copy(statuses = listOf(post) + filter.statuses)
                }
            }
            checkNotNull(model.applied(draft, updated.checked()))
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
        val words = if (id == null) {
            listOf(item) + filter.keywords
        } else {
            check(item.id == id)
            filter.keywords.map { if (it.id == id) item else it }
        }
        return filter.copy(keywords = words)
    }

    // A missing/invalid response can follow a committed write. Rechecking never replays it.
    private suspend fun reconcile(model: Model, draft: Draft): Model {
        val previous = model.selected
        val retry = model.copy(needsCheck = false, failed = true)
        if (previous == null) {
            require(draft is Draft.Group)
            val fresh = catalog()
            val candidates = fresh.filter { item -> model.filters.none { it.id == item.id } && draft.matches(item, null) }
            check(candidates.size <= 1)
            val refreshed = retry.copy(filters = fresh)
            return candidates.singleOrNull()?.let { refreshed.select(it) } ?: refreshed
        }
        val fresh = api.getFilter(previous.id).checked()
        check(fresh.id == previous.id)
        model.applied(draft, fresh)?.let { return it }
        // The server may have committed a relative duration even if another field now conflicts.
        val retained = if (draft is Draft.Group && fresh.expiresAt != previous.expiresAt) {
            draft.copy(expiry = Draft.Group(fresh).expiry)
        } else draft
        return model.select(fresh).copy(draft = retained, failed = true)
    }

    private fun Model.applied(input: Draft, fresh: Filter): Model? {
        val previous = selected
        if (input is Draft.Group) return select(fresh).takeIf { input.matches(fresh, previous) }
        requireNotNull(previous)
        val record = when (input) {
            is Draft.Keyword -> fresh.keywords.singleOrNull { word ->
                val target = input.id?.let { it == word.id } ?: previous.keywords.none { it.id == word.id }
                target && word.keyword == input.text.trim() && word.wholeWord == input.wholeWord
            }?.id
            is Draft.Post -> fresh.statuses.singleOrNull { post ->
                post.statusId == input.statusId.trim() && previous.statuses.none { it.id == post.id }
            }?.id
            else -> null
        }
        return record?.let { select(fresh).copy(savedRuleId = it) }
    }

    private fun Draft.Group.matches(item: Filter, previous: Filter?): Boolean {
        val expiryMatches = when (expiry) {
            Expiry.KEEP -> item.expiresAt == previous?.expiresAt
            Expiry.NEVER -> item.expiresAt == null
            else -> item.expiresAt != null && item.expiresAt != previous?.expiresAt
        }
        return expiryMatches && item.title == title.trim() && item.filterAction == action && item.context.toSet() == contexts.toSet()
    }

    private suspend fun catalog(): List<Filter> = api.getFilters().also { filters ->
        check(filters.distinctBy { it.id }.size == filters.size)
        filters.forEach { it.checked() }
    }

    private fun Filter.checked(): Filter {
        check(id.isNotBlank())
        check(keywords.all { it.id.isNotBlank() } && keywords.distinctBy { it.id }.size == keywords.size)
        check(statuses.all { it.id.isNotBlank() && it.statusId.isNotBlank() } && statuses.distinctBy { it.id }.size == statuses.size)
        return this
    }

    override fun onDelete() {
        val filter = state.value.selected ?: return
        if (canNavigate() && state.value.draft == null) {
            request(write = true) { model ->
                api.deleteFilter(filter.id)
                model.copy(filters = model.filters - filter, selectedId = null)
            }
        }
    }

    override fun onRemoveKeyword(id: String) {
        val filter = state.value.selected ?: return
        if (canNavigate() && state.value.draft == null && filter.keywords.any { it.id == id }) {
            request(write = true) { model ->
                api.deleteFilterKeyword(id)
                model.select(filter.copy(keywords = filter.keywords.filterNot { it.id == id }))
            }
        }
    }

    override fun onRemovePost(id: String) {
        val filter = state.value.selected ?: return
        if (canNavigate() && state.value.draft == null && filter.statuses.any { it.id == id }) {
            request(write = true) { model ->
                api.deleteFilterStatus(id)
                model.select(filter.copy(statuses = filter.statuses.filterNot { it.id == id }))
            }
        }
    }

    override fun onBack() {
        val current = state.value
        if (!canNavigate() || !sessionActive() || current.busy) return
        state.value = when {
            current.confirmDiscard -> current.copy(confirmDiscard = false)
            current.dirty -> current.copy(confirmDiscard = true)
            current.draft != null -> current.copy(draft = null, failed = false, needsCheck = false)
            else -> current.copy(selectedId = null, failed = false, failedOpenId = null, savedRuleId = null)
        }
    }

    override fun onDiscard(discard: Boolean) {
        val current = state.value
        if (canNavigate() && sessionActive() && current.confirmDiscard) {
            state.value = if (discard) current.copy(confirmDiscard = false, draft = null, failed = false, needsCheck = false)
            else current.copy(confirmDiscard = false)
        }
    }

    private fun Model.select(filter: Filter): Model {
        val updated = if (filters.any { it.id == filter.id }) filters.map { if (it.id == filter.id) filter else it } else filters + filter
        return copy(
            filters = updated, selectedId = filter.id, draft = null, needsCheck = false, failed = false, savedRuleId = null,
        )
    }

    private fun request(write: Boolean = false, openId: String? = null, operation: suspend (Model) -> Model) {
        val previous = state.value
        if (!sessionActive() || previous.busy) return
        val start = previous.copy(failed = false, failedOpenId = null, requestNumber = previous.requestNumber + 1, savedRuleId = null)
        state.value = start.copy(busy = true, writing = write)
        scope.launch {
            if (!sessionActive()) return@launch
            val result = runCatching { operation(start) }
            ensureActive()
            if (!sessionActive()) return@launch
            state.value = result.getOrNull() ?: start.copy(
                failed = true, failedOpenId = openId, needsCheck = write && start.draft != null,
            )
            val failure = result.exceptionOrNull() as? TackleException
            if (failure?.action == TackleException.Action.LOGOUT) onError(failure)
            if (write && result.getOrNull()?.failed == false && sessionActive()) onChanged()
        }
    }

    private companion object {
        const val BLUR_VERSION = 5
    }
}
