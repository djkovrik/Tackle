package com.sedsoftware.tackle.root

import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.FeaturedTag

interface FeaturedTagsComponent {
    val model: Value<Model>
    fun onBack()
    fun onRetry()
    fun onAdd(name: String, source: Model = model.value)
    fun onRemove(id: String, source: Model = model.value)
    fun onRetryChange(source: Model = model.value)
    fun onOpenAdd()
    fun onCancelAdd(source: Model = model.value)
    fun onEditDraft(text: String, source: Model = model.value)
    fun onCancelRemove(source: Model = model.value)
    fun onConfirmRemove(id: String, source: Model = model.value)
    fun onSuggestion(name: String, source: Model = model.value)

    data class Model(
        val tags: List<FeaturedTag> = emptyList(),
        val suggestions: List<String> = emptyList(),
        val loading: Boolean = true,
        val failed: Boolean = false,
        val suggestionsFailed: Boolean = false,
        val busy: Boolean = false,
        val changeFailed: Boolean = false,
        val successCount: Int = 0,
        val adding: Boolean = false,
        val draftToken: Any? = null,
        val draft: String = "",
        val removalId: String? = null,
        val failedAddition: String? = null,
        val checking: Boolean = false,
        // Keep successive failures observable even when the request finishes within a frame.
        val failureCount: Int = 0,
        val expired: Boolean = false,
        val fromSuggestion: Boolean = false,
    )
}
