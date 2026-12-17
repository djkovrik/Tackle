package com.sedsoftware.tackle.root.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.model.FeaturedTag
import com.sedsoftware.tackle.root.FeaturedTagsComponent
import com.sedsoftware.tackle.root.FeaturedTagsComponent.Model
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class FeaturedTagsComponentDefault(
    componentContext: ComponentContext,
    private val dispatchers: TackleDispatchers,
    private val api: AuthorizedApi,
    private val close: () -> Unit,
    private val onError: (Throwable) -> Unit,
) : FeaturedTagsComponent, ComponentContext by componentContext {
    private val scope = CoroutineScope(dispatchers.main)
    private val state = MutableValue(Model())
    override val model: Value<Model> = state
    private var suggestions = emptyList<String>()
    private var retry: (() -> Unit)? = null

    init {
        lifecycle.doOnDestroy { scope.cancel() }
        load(includeTags = true)
    }

    override fun onBack() = close()

    override fun onRetry() {
        val current = state.value
        if (current.loading || current.busy) return
        if (current.failed || current.suggestionsFailed) load(includeTags = current.failed)
    }

    override fun onAdd(name: String) {
        val tag = normalize(name)
        if (tag.isBlank() || containsTag(tag)) return
        if (tag.any { it.isWhitespace() || it == '#' }) return
        change {
            val added = api.addFeaturedTag(tag)
            (it + added).distinctBy { item -> item.id }
        }
    }

    override fun onRemove(id: String) {
        if (state.value.tags.none { it.id == id }) return
        change { tags ->
            api.removeFeaturedTag(id)
            tags.filterNot { it.id == id }
        }
    }

    override fun onRetryChange() {
        retry?.invoke()
    }

    private fun load(includeTags: Boolean) {
        state.value = state.value.copy(loading = true, failed = false, suggestionsFailed = false)
        scope.launch {
            if (includeTags) {
                val result = request { api.getFeaturedTags() }
                val tags = result.getOrElse {
                    state.value = state.value.copy(loading = false, failed = true)
                    onError(it)
                    return@launch
                }
                state.value = state.value.copy(tags = tags)
            }
            val result = request { api.getFeaturedTagSuggestions() }
            suggestions = result.getOrNull().orEmpty().map(::normalize).filter { it.isNotBlank() }.distinctBy { it.lowercase() }
            state.value = state.value.copy(loading = false, suggestionsFailed = result.isFailure, suggestions = availableSuggestions())
            result.exceptionOrNull()?.let(onError)
        }
    }

    private fun change(operation: suspend (List<FeaturedTag>) -> List<FeaturedTag>) {
        val current = state.value
        if (current.loading || current.failed || current.busy) return
        retry = null
        state.value = current.copy(busy = true, changeFailed = false)
        scope.launch {
            val result = request { operation(current.tags) }
            val tags = result.getOrElse {
                retry = { change(operation) }
                state.value = current.copy(changeFailed = true)
                onError(it)
                return@launch
            }
            state.value = current.copy(
                tags = tags,
                suggestions = availableSuggestions(tags),
                changeFailed = false,
                successCount = current.successCount + 1,
            )
        }
    }

    private fun normalize(name: String) = name.trim().removePrefix("#").trim()

    private fun containsTag(name: String) = state.value.tags.any { it.name.equals(name, ignoreCase = true) }

    private fun availableSuggestions(tags: List<FeaturedTag> = state.value.tags) =
        suggestions.filterNot { name -> tags.any { it.name.equals(name, ignoreCase = true) } }

    private suspend fun <T> request(block: suspend () -> T): Result<T> = withContext(dispatchers.io) {
        runCatching { block() }.onFailure { if (it is CancellationException) throw it }
    }
}
