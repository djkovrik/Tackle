package com.sedsoftware.tackle.root.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.model.AccountPage
import com.sedsoftware.tackle.domain.model.type.ProfileSection
import com.sedsoftware.tackle.root.ReactionsComponent
import com.sedsoftware.tackle.root.ReactionsComponent.Model
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class ReactionsComponentDefault(
    componentContext: ComponentContext,
    private val dispatchers: TackleDispatchers,
    reblogs: Boolean,
    section: ProfileSection?,
    private val load: suspend (String?) -> AccountPage,
    private val openAccount: (String) -> Unit,
    private val close: () -> Unit,
    private val onError: (Throwable) -> Unit,
) : ReactionsComponent, ComponentContext by componentContext {
    private val scope = CoroutineScope(dispatchers.main)
    private val state = MutableValue(Model(reblogs = reblogs, section = section))
    override val model: Value<Model> = state
    private var next: String? = null
    private val seenCursors = mutableSetOf<String>()

    init {
        lifecycle.doOnDestroy { scope.cancel() }
        requestPage()
    }

    override fun onBack() = close()

    override fun onAccountClick(id: String) {
        if (state.value.accounts.any { it.id == id }) openAccount(id)
    }

    override fun onRetry() {
        if (state.value.failed) requestPage()
    }

    override fun onLoadMore() {
        if (next != null && !state.value.loading && !state.value.failed) requestPage()
    }

    private fun requestPage() {
        state.value = state.value.copy(loading = true, failed = false)
        scope.launch {
            val result = withContext(dispatchers.io) { runCatching { load(next) } }
            val page = result.getOrElse { error ->
                if (error is CancellationException) throw error
                state.value = state.value.copy(loading = false, failed = true)
                onError(error)
                return@launch
            }
            next = page.nextMaxId?.takeIf { it.isNotBlank() && seenCursors.add(it) }
            state.value = state.value.copy(
                accounts = (state.value.accounts + page.items).distinctBy { it.id },
                loading = false,
                hasMore = next != null,
            )
        }
    }
}
