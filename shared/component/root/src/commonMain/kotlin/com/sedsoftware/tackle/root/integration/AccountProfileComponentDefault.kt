package com.sedsoftware.tackle.root.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.type.ProfileSection
import com.sedsoftware.tackle.root.AccountProfileComponent
import com.sedsoftware.tackle.root.AccountProfileComponent.Model
import com.sedsoftware.tackle.utils.StringUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class AccountProfileComponentDefault(
    componentContext: ComponentContext,
    private val dispatchers: TackleDispatchers,
    private val address: String,
    private val openAccount: (String) -> Unit,
    private val openSection: (String, ProfileSection) -> Unit,
    private val load: suspend () -> Account,
    private val close: () -> Unit,
    private val onError: (Throwable) -> Unit,
) : AccountProfileComponent, ComponentContext by componentContext {
    private val scope = CoroutineScope(dispatchers.main)
    private val state = MutableValue(Model(address = address))
    override val model: Value<Model> = state

    init {
        lifecycle.doOnDestroy { scope.cancel() }
        refresh()
    }

    override fun onBack() = close()

    override fun onMovedClick() {
        val account = state.value.account ?: return
        account.moved?.id?.takeIf { it.isNotBlank() && it != account.id }?.let(openAccount)
    }

    override fun onSectionClick(section: ProfileSection) {
        state.value.account?.let { openSection(it.id, section) }
    }

    override fun onRetry() {
        if (state.value.failed) refresh()
    }

    private fun refresh() {
        state.value = Model(address = address)
        scope.launch {
            val result = withContext(dispatchers.io) {
                runCatching {
                    val account = load()
                    Model(account, StringUtils.decodeHtml(account.note), loading = false)
                }
            }
            state.value = result.getOrElse { error ->
                if (error is CancellationException) throw error
                onError(error)
                Model(loading = false, failed = true, address = address)
            }
        }
    }
}
