package com.sedsoftware.tackle.notifications.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.decompose.value.operator.map
import com.arkivanov.essenty.backhandler.BackCallback
import com.arkivanov.essenty.lifecycle.Lifecycle
import com.arkivanov.essenty.lifecycle.subscribe
import com.arkivanov.mvikotlin.core.instancekeeper.getStore
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.labelsChannel
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.main.domain.StatusSession
import com.sedsoftware.tackle.notifications.FollowAction
import com.sedsoftware.tackle.notifications.NotificationsApi
import com.sedsoftware.tackle.notifications.NotificationsTabComponent.Model
import com.sedsoftware.tackle.notifications.ProfileFollowRequestsComponent
import com.sedsoftware.tackle.notifications.domain.RequestsManager
import com.sedsoftware.tackle.notifications.store.RequestsStore
import com.sedsoftware.tackle.notifications.store.RequestsStore.Intent
import com.sedsoftware.tackle.notifications.store.RequestsStore.Label
import com.sedsoftware.tackle.notifications.store.RequestsStoreProvider
import com.sedsoftware.tackle.utils.extension.asValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

// Main retains a single decision lock and receipt history. Each entry owns its own Back and visibility.
class FollowRequestsComponentDefault(
    componentContext: ComponentContext,
    queueContext: ComponentContext,
    storeFactory: StoreFactory,
    api: NotificationsApi,
    owner: StatusSession?,
    session: () -> String,
    dispatchers: TackleDispatchers,
    private val output: (ComponentOutput) -> Unit,
    revisions: kotlinx.coroutines.flow.StateFlow<Long>? = null,
    private val onClose: () -> Unit = {},
) : ProfileFollowRequestsComponent, ComponentContext by componentContext {
    private val store: RequestsStore = queueContext.instanceKeeper.getStore {
        RequestsStoreProvider(storeFactory, RequestsManager(api, owner, session), dispatchers).create()
    }
    override val model: Value<Model> = store.asValue().map { it.model }
    private val opened = MutableValue(false)
    override val open: Value<Boolean> = opened
    private var returning = false
    private val back = BackCallback(isEnabled = false) { onFollow(model.value.revision, FollowAction.Back) }

    init {
        val scope = CoroutineScope(dispatchers.main)
        if (revisions != null) scope.launch {
            revisions.collect {
                if (!store.isCurrent()) {
                    store.accept(Intent.Expire)
                    if (opened.value) {
                        opened.value = false
                        back.isEnabled = false
                        onClose()
                    }
                }
            }
        }
        val labels = store.labelsChannel(scope)
        scope.launch {
            for (label in labels) {
                if (label is Label.Error && visible() && label.revision == model.value.revision) {
                    output(ComponentOutput.Common.ErrorCaught(label.cause))
                }
            }
        }
        backHandler.register(back)
        lifecycle.subscribe(
            onPause = { if (opened.value) store.accept(Intent.Leave) },
            onResume = {
                val needsLoad = model.value.items.isEmpty() && !model.value.failed
                if (opened.value && !returning && needsLoad) load()
                returning = false
            },
            onDestroy = {
                scope.cancel()
                backHandler.unregister(back)
            },
        )
    }

    private fun visible() = opened.value && lifecycle.state == Lifecycle.State.RESUMED && store.isCurrent()

    override fun onOpen() {
        if (opened.value || lifecycle.state != Lifecycle.State.RESUMED || !store.isCurrent()) return
        opened.value = true
        back.isEnabled = true
        load()
    }

    private fun load() {
        if (visible() && model.value.uncertainId == null) store.accept(Intent.Load(model.value.notifications))
    }

    internal fun leave() {
        if (!opened.value) return
        if (lifecycle.state == Lifecycle.State.RESUMED) store.accept(Intent.Leave)
        opened.value = false
        back.isEnabled = false
    }

    override fun onAccountBlocked(id: String) {
        if (store.isCurrent()) store.accept(Intent.AccountBlocked(id))
    }

    override fun onFollow(revision: Long, action: FollowAction) {
        val current = model.value
        if (!visible() || revision != current.revision) return
        when (action) {
            FollowAction.Back -> {
                val prompt = current.confirmation
                if (prompt != null) store.accept(Intent.Cancel(prompt)) else {
                    leave()
                    onClose()
                }
            }
            is FollowAction.Profile -> if (current.confirmation == null && current.items.any { it.id == action.id }) {
                returning = true
                output(ComponentOutput.SingleStatus.AuthorRequested(action.id))
            }
            is FollowAction.Source -> if (current.notifications != action.notifications) store.accept(Intent.Load(action.notifications))
            is FollowAction.Decide -> store.accept(Intent.Respond(action.id, action.accept))
            is FollowAction.Confirm -> store.accept(Intent.Confirm(action.prompt))
            is FollowAction.Cancel -> store.accept(Intent.Cancel(action.prompt))
            FollowAction.Refresh -> load()
            FollowAction.More -> store.accept(Intent.Load(current.notifications, append = true))
            FollowAction.Retry -> store.accept(Intent.Retry)
        }
    }
}
