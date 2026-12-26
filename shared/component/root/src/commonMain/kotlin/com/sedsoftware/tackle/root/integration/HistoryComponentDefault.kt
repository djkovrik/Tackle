package com.sedsoftware.tackle.root.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.model.StatusEdit
import com.sedsoftware.tackle.root.HistoryComponent
import com.sedsoftware.tackle.root.HistoryComponent.Model
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class HistoryComponentDefault(
    componentContext: ComponentContext,
    private val dispatchers: TackleDispatchers,
    private val load: suspend () -> List<StatusEdit>,
    private val onError: (Throwable) -> Unit,
    private val dismiss: () -> Unit,
    private val current: () -> Boolean,
) : HistoryComponent, ComponentContext by componentContext {

    private val scope = CoroutineScope(dispatchers.main)
    private val state = MutableValue(Model())
    override val model: Value<Model> = state

    init {
        lifecycle.doOnDestroy {
            scope.cancel()
            state.value = Model()
        }
        refresh()
    }

    override fun onDismiss() = dismiss()

    override fun onRetry() {
        if (state.value.failed) refresh()
    }

    private fun refresh() {
        state.value = Model()
        scope.launch {
            if (!current()) return@launch dismiss()
            val result = withContext(dispatchers.io) { runCatching { load() } }
            if (!current()) return@launch dismiss()
            val edits = result.getOrElse { error ->
                if (error is CancellationException) throw error
                state.value = Model(loading = false, failed = true)
                if ((error as? TackleException)?.action == TackleException.Action.LOGOUT) onError(error)
                return@launch
            }
            // Mastodon sends oldest first. Local clock time can go backwards during a DST change.
            state.value = Model(edits = edits.reversed(), loading = false)
        }
    }
}
