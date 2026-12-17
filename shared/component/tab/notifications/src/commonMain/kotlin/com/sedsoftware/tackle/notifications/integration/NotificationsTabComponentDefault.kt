package com.sedsoftware.tackle.notifications.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import com.arkivanov.decompose.value.operator.map
import com.arkivanov.essenty.lifecycle.Lifecycle
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.arkivanov.mvikotlin.core.instancekeeper.getStore
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.labelsChannel
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.notifications.NotificationsApi
import com.sedsoftware.tackle.notifications.NotificationsTabComponent
import com.sedsoftware.tackle.notifications.NotificationsTabComponent.Model
import com.sedsoftware.tackle.notifications.domain.RequestsManager
import com.sedsoftware.tackle.notifications.store.RequestsStore
import com.sedsoftware.tackle.notifications.store.RequestsStore.Intent
import com.sedsoftware.tackle.notifications.store.RequestsStoreProvider
import com.sedsoftware.tackle.utils.extension.asValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class NotificationsTabComponentDefault(
    componentContext: ComponentContext,
    storeFactory: StoreFactory,
    api: NotificationsApi,
    dispatchers: TackleDispatchers,
    private val output: (ComponentOutput) -> Unit,
) : NotificationsTabComponent, ComponentContext by componentContext {
    private val store: RequestsStore = instanceKeeper.getStore {
        RequestsStoreProvider(storeFactory, RequestsManager(api), dispatchers).create()
    }

    override val model: Value<Model> = store.asValue().map { it.model }

    private var returningFromProfile = false

    init {
        val scope = CoroutineScope(dispatchers.main)
        val labels = store.labelsChannel(scope)
        scope.launch {
            for (error in labels) output(ComponentOutput.Common.ErrorCaught(error))
        }
        lifecycle.doOnDestroy { scope.cancel() }
        lifecycle.subscribe(object : Lifecycle.Callbacks {
            override fun onResume() {
                // Keep later pages and scroll position when returning from a requester's profile.
                if (!returningFromProfile) onRefresh()
                returningFromProfile = false
            }
        })
    }

    override fun onSourceClick(notifications: Boolean) {
        if (notifications != model.value.notifications) store.accept(Intent.Load(notifications))
    }

    override fun onAccountClick(id: String) {
        if (model.value.items.any { it.id == id }) {
            returningFromProfile = true
            output(ComponentOutput.SingleStatus.AuthorRequested(id))
        }
    }

    override fun onDecision(id: String, accept: Boolean) = store.accept(Intent.Respond(id, accept))
    override fun onAccountBlocked(accountId: String) = store.accept(Intent.AccountBlocked(accountId))
    override fun onRefresh() = store.accept(Intent.Load(model.value.notifications))
    override fun onLoadMore() = store.accept(Intent.Load(model.value.notifications, append = true))
    override fun onRetry() = store.accept(Intent.Retry)
}
