package com.sedsoftware.tackle.root

import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.StatusEdit

interface HistoryComponent {
    val model: Value<Model>

    fun onRetry()
    fun onDismiss()

    data class Model(
        val edits: List<StatusEdit> = emptyList(),
        val loading: Boolean = true,
        val failed: Boolean = false,
    )
}
