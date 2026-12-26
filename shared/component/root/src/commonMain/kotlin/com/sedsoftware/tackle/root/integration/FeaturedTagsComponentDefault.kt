package com.sedsoftware.tackle.root.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.lifecycle.Lifecycle
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.model.FeaturedTag
import com.sedsoftware.tackle.root.FeaturedTagsComponent
import com.sedsoftware.tackle.root.FeaturedTagsComponent.Model
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal class FeaturedTagsComponentDefault(
    componentContext: ComponentContext,
    private val dispatchers: TackleDispatchers,
    private val api: AuthorizedApi,
    private val close: () -> Unit,
    private val access: ProfileManagement = ProfileManagement(),
    private val onError: (Throwable) -> Unit,
) : FeaturedTagsComponent, ComponentContext by componentContext {
    private val scope = CoroutineScope(dispatchers.main)
    private val state = MutableValue(Model())
    override val model: Value<Model> = state
    private var suggestions = emptyList<String>()
    private val uncertain = mutableSetOf<String>()

    init {
        access.bind(this, scope, state, { it.adding || it.removalId != null || it.busy }, ::onBack) {
            suggestions = emptyList()
            uncertain.clear()
            state.value = Model(loading = false, expired = true)
        }
        if (access.current()) load(includeTags = true) else state.value = Model(loading = false, expired = true)
    }

    override fun onBack() {
        val current = state.value
        when {
            lifecycle.state != Lifecycle.State.RESUMED -> Unit
            !access.current() -> close()
            current.busy -> Unit
            current.removalId != null -> onCancelRemove()
            current.adding -> onCancelAdd()
            else -> close()
        }
    }

    private fun ready(source: Model) =
        source === state.value && access.active(this) && !source.loading && !source.busy && !source.failed

    override fun onRetry() {
        val current = state.value
        if (!access.active(this)) return
        if (current.loading || current.busy || current.removalId != null) return
        if (current.failed || current.suggestionsFailed) load(includeTags = current.failed)
    }

    override fun onOpenAdd() {
        val current = state.value
        if (ready(current) && current.removalId == null) state.value = current.copy(adding = true, draftToken = Any())
    }

    override fun onCancelAdd(source: Model) {
        if (source.draftToken !== state.value.draftToken) return
        val current = state.value
        if (!access.active(this) || current.busy || current.removalId != null) return
        state.value = if (current.fromSuggestion) current.copy(adding = false, draft = "")
        else current.copy(adding = false, draft = "", changeFailed = false, failedAddition = null, checking = false)
    }

    override fun onEditDraft(text: String, source: Model) {
        if (source.draftToken !== state.value.draftToken) return
        val current = state.value
        if (!access.active(this)) return
        if (!current.adding || current.busy || current.removalId != null) return
        if (current.failedAddition != null && !current.fromSuggestion) {
            state.value = current.copy(draft = text, changeFailed = false, failedAddition = null, checking = false)
        } else {
            state.value = current.copy(draft = text)
        }
    }

    override fun onAdd(name: String, source: Model) = add(name, source, false)

    override fun onSuggestion(name: String, source: Model) {
        if (name in source.suggestions) add(name, source, true)
    }

    private fun add(name: String, source: Model, recent: Boolean) {
        val tag = normalize(name)
        if (!ready(source) || source.removalId != null || !valid(tag)) return
        if (source.tags.any { it.name.equals(tag, true) }) return
        change(source, tag, recent)
    }

    override fun onRemove(id: String, source: Model) {
        if (!ready(source) || source.removalId != null) return
        if (id.isBlank() || source.tags.none { it.id == id }) return
        state.value = source.copy(removalId = id, changeFailed = false, failedAddition = null, checking = false, fromSuggestion = false)
    }

    override fun onCancelRemove(source: Model) {
        if (source !== state.value) return
        val current = state.value
        if (ready(current) && current.removalId != null) {
            state.value = current.copy(removalId = null, changeFailed = false, checking = false)
        }
    }

    override fun onConfirmRemove(id: String, source: Model) {
        if (ready(source) && source.removalId == id && !source.changeFailed) change(source, null, false)
    }

    override fun onRetryChange(source: Model) {
        if (ready(source) && source.changeFailed) change(source, source.failedAddition, source.fromSuggestion)
    }

    private fun load(includeTags: Boolean) {
        state.value = state.value.copy(loading = true, failed = false, suggestionsFailed = false)
        scope.launch {
            if (includeTags) {
                val result = access.run(dispatchers) { managementTags() }
                val tags = result.getOrElse {
                    state.value = state.value.copy(loading = false, failed = true)
                    onError(it)
                    return@launch
                }
                state.value = state.value.copy(tags = tags)
            }
            val result = access.run(dispatchers) { api.getFeaturedTagSuggestions() }
            suggestions = result.getOrNull().orEmpty().map(::normalize).filter(::valid).distinctBy { it.tagKey() }
            state.value = state.value.copy(
                loading = false, suggestionsFailed = result.isFailure, suggestions = availableSuggestions(state.value.tags),
            )
            result.exceptionOrNull()?.let(onError)
        }
    }

    private suspend fun managementTags() = api.getFeaturedTags().also { tags ->
        require(tags.all { it.id.isNotBlank() && valid(it.name) } && tags.distinctBy { it.id }.size == tags.size)
    }

    private fun change(source: Model, name: String?, recent: Boolean) {
        val id = source.removalId
        val key = if (name == null) "remove:$id" else "add:${name.tagKey()}"
        val read = key in uncertain
        state.value = source.copy(busy = true, changeFailed = false, checking = read, fromSuggestion = recent)
        scope.launch {
            val result = access.run(dispatchers) {
                when {
                    read -> managementTags()
                    name != null -> {
                        val added = api.addFeaturedTag(name)
                        require(added.name.equals(name, true) && added.id.isNotBlank() && source.tags.none { it.id == added.id })
                        source.tags + added
                    }
                    else -> {
                        api.removeFeaturedTag(requireNotNull(id))
                        source.tags.filterNot { it.id == id }
                    }
                }
            }
            val tags = result.getOrElse {
                uncertain.add(key)
                state.value = source.copy(
                    changeFailed = true, failedAddition = name, fromSuggestion = recent,
                    checking = true, failureCount = source.failureCount + 1,
                )
                onError(it)
                return@launch
            }
            uncertain.remove(key)
            val applied = if (name == null) tags.none { it.id == id } else tags.any { it.name.equals(name, true) }
            // A read never falls through to a second write. Only a fresh click may retry.
            state.value = if (applied) {
                val typed = name != null && !recent
                source.copy(
                    tags = tags, suggestions = availableSuggestions(tags), removalId = null,
                    adding = source.adding && !typed, draft = if (typed) "" else source.draft,
                    failureCount = 0, successCount = source.successCount + 1, failedAddition = null,
                    changeFailed = false, checking = false, fromSuggestion = false,
                )
            } else {
                source.copy(
                    changeFailed = true, failedAddition = name, fromSuggestion = recent,
                    checking = false, failureCount = source.failureCount + 1,
                )
            }
        }
    }

    // Match equals(ignoreCase = true) per character, including final and medial sigma.
    private fun String.tagKey() = buildString {
        for (char in this@tagKey) append(char.uppercaseChar().lowercaseChar())
    }

    private fun normalize(name: String) = name.trim().removePrefix("#")

    private fun valid(tag: String) = tag.isNotBlank() && tag.none { it.isWhitespace() || it == '#' }

    private fun availableSuggestions(tags: List<FeaturedTag>) =
        suggestions.filterNot { name -> tags.any { it.name.equals(name, ignoreCase = true) } }
}
