package com.sedsoftware.tackle.auth.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.lifecycle.subscribe
import com.arkivanov.decompose.value.operator.map
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.arkivanov.mvikotlin.core.instancekeeper.getStore
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.labelsChannel
import com.sedsoftware.tackle.auth.AuthComponent
import com.sedsoftware.tackle.auth.AuthComponent.Model
import com.sedsoftware.tackle.auth.AuthComponentGateways
import com.sedsoftware.tackle.auth.domain.AuthFlowManager
import com.sedsoftware.tackle.auth.store.AuthStore
import com.sedsoftware.tackle.auth.store.AuthStore.Label
import com.sedsoftware.tackle.auth.store.AuthStoreProvider
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.utils.extension.asValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class AuthComponentDefault(
    private val componentContext: ComponentContext,
    private val storeFactory: StoreFactory,
    private val api: AuthComponentGateways.Api,
    private val database: AuthComponentGateways.Database,
    private val settings: AuthComponentGateways.Settings,
    private val tools: AuthComponentGateways.Tools,
    private val dispatchers: TackleDispatchers,
    private val authOutput: (ComponentOutput) -> Unit,
) : AuthComponent, ComponentContext by componentContext {

    private val store: AuthStore =
        instanceKeeper.getStore {
            AuthStoreProvider(
                storeFactory = storeFactory,
                manager = AuthFlowManager(api, database, settings, tools),
                mainContext = dispatchers.main,
                ioContext = dispatchers.io,
            ).create(autoInit = false)
        }

    private val scope = CoroutineScope(dispatchers.main)

    override val visit = MutableValue(AuthComponent.Visit(false))

    init {
        lifecycle.subscribe(
            onResume = {
                visit.value = AuthComponent.Visit(true)
                deliverAuthorization()
            },
            onPause = { visit.value = AuthComponent.Visit(false) },
        )
        val labels = store.labelsChannel(scope)

        scope.launch {
            for (label in labels) {
                when (label) {
                    is Label.NavigateToMainScreen -> deliverAuthorization()
                    is Label.ErrorCaught -> authOutput(ComponentOutput.Common.ErrorCaught(label.exception))
                }
            }
        }

        lifecycle.doOnDestroy {
            scope.cancel()
        }

        store.init()
    }

    override val model: Value<Model> = store.asValue().map(stateToModel)

    private fun deliverAuthorization() {
        if (visit.value.active && store.consumeAuthorization()) authOutput(ComponentOutput.Auth.AuthFlowCompleted)
    }

    override fun onTextInput(text: String) {
        if (!visit.value.active) return
        store.accept(AuthStore.Intent.OnTextInput(text))
    }

    override fun onRetryButtonClick() {
        if (visit.value.active) store.accept(AuthStore.Intent.OnRetryButtonClicked)
    }

    override fun onAuthenticateClick() {
        if (!visit.value.active) return
        store.accept(AuthStore.Intent.OnAuthenticateButtonClicked)
    }

    override fun onRegisterClick() {
        if (!visit.value.active) return
        store.accept(AuthStore.Intent.OnRegisterClicked)
    }

    override fun onCancelAuthClick() {
        if (!visit.value.active) return
        store.accept(AuthStore.Intent.OnCancelAuthClicked)
    }

    override fun onShowLearnMore() {
        if (!visit.value.active) return
        store.accept(AuthStore.Intent.ShowLearnMore(true))
    }

    override fun onHideLearnMore() {
        store.accept(AuthStore.Intent.ShowLearnMore(false))
    }

    override fun onJoinMastodonClick() {
        if (!visit.value.active) return
        store.accept(AuthStore.Intent.ShowLearnMore(false))
        scope.launch {
            runCatching { tools.openUrl(JOIN_MASTODON_URL) }.onFailure {
                if (it is CancellationException) throw it
                authOutput(ComponentOutput.Common.ErrorCaught(it))
            }
        }
    }

    private companion object {
        const val JOIN_MASTODON_URL = "https://joinmastodon.org/"
    }
}
