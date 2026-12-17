package com.sedsoftware.tackle.root

import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.FeaturedTag

interface FeaturedTagsComponent {
    val model: Value<Model>
    fun onBack()
    fun onRetry()
    fun onAdd(name: String)
    fun onRemove(id: String)
    fun onRetryChange()

    data class Model(
        val tags: List<FeaturedTag> = emptyList(),
        val suggestions: List<String> = emptyList(),
        val loading: Boolean = true,
        val failed: Boolean = false,
        val suggestionsFailed: Boolean = false,
        val busy: Boolean = false,
        val changeFailed: Boolean = false,
        val successCount: Int = 0,
    )
}
