package com.sedsoftware.tackle.inbox.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.backhandler.BackCallback
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.arkivanov.essenty.lifecycle.subscribe
import com.arkivanov.mvikotlin.core.instancekeeper.getStore
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.labelsChannel
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.api.ConversationsApi
import com.sedsoftware.tackle.domain.api.PostRequest
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.inbox.InboxComponent
import com.sedsoftware.tackle.inbox.InboxComponent.Model
import com.sedsoftware.tackle.inbox.canOpenThread
import com.sedsoftware.tackle.inbox.domain.InboxManager
import com.sedsoftware.tackle.inbox.store.InboxStore
import com.sedsoftware.tackle.inbox.store.InboxStore.Intent
import com.sedsoftware.tackle.inbox.store.InboxStoreProvider
import com.sedsoftware.tackle.utils.extension.asValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class InboxComponentDefault(
    componentContext: ComponentContext,
    storeFactory: StoreFactory,
    api: ConversationsApi,
    private val onBack: () -> Unit,
    private val openThread: (String) -> Unit,
    private val compose: () -> Unit,
    output: (ComponentOutput) -> Unit,
    dispatchers: TackleDispatchers,
    session: PostRequest? = null,
    sessionRevision: StateFlow<Long>? = null,
    private val blockedReaders: MutableSet<String> = mutableSetOf(),
    private val isCurrent: () -> Boolean = { true },
) : InboxComponent, ComponentContext by componentContext {

    private val store: InboxStore = instanceKeeper.getStore {
        val manager = InboxManager(api, session, sessionRevision, blockedReaders)
        InboxStoreProvider(storeFactory, manager, dispatchers.main, dispatchers.io).create(autoInit = false)
    }
    private var destroyed = false
    private val view = MutableValue(Model(loading = true))
    override val model: Value<Model> = view

    init {
        val scope = CoroutineScope(dispatchers.main)
        val labels = store.labelsChannel(scope)
        scope.launch {
            for (label in labels) {
                if (valid()) output(ComponentOutput.Common.ErrorCaught(label.exception))
            }
        }
        val cancelRemoval = BackCallback(isEnabled = false) { onRemoveDismiss() }
        backHandler.register(cancelRemoval)
        val subscription = store.asValue().subscribe { state ->
            view.value = if (store.isCurrent()) state.toModel() else Model(available = false)
            cancelRemoval.isEnabled = view.value.removing != null
        }
        lifecycle.subscribe(
            onResume = { valid() },
            onPause = {
                // Do not reactivate captured clicks when the same route is uncovered again.
                if (valid()) view.value = store.state.toModel()
            },
        )
        lifecycle.doOnDestroy {
            destroyed = true
            backHandler.unregister(cancelRemoval)
            subscription.cancel()
            view.value = Model(available = false)
            scope.cancel()
        }
        store.init()
        if (sessionRevision != null) scope.launch {
            sessionRevision.collect { valid() }
        }
    }

    private fun InboxStore.State.toModel() = Model(
        conversations = conversations,
        loading = loading,
        failed = failed,
        hasMore = nextMaxId != null,
        busyId = busyId,
        removing = conversations.firstOrNull { it.id == removingId },
        available = available,
        revision = view.value.revision + 1,
    )

    private fun valid(): Boolean {
        if (destroyed || !store.state.available) return false
        if (store.isCurrent()) return true
        store.accept(Intent.Expire)
        return false
    }

    private fun active(): Boolean = valid() && isCurrent()

    override fun ifCurrent(snapshot: Model, action: InboxComponent.() -> Unit) {
        if (active() && snapshot === model.value) action()
    }

    override fun onBackClick() {
        if (!destroyed && isCurrent()) onBack()
    }

    override fun onNewMessageClick() {
        if (active() && store.state.removingId == null) compose()
    }

    override fun onConversationClick(id: String) {
        if (!active() || store.state.removingId != null) return
        val row = store.state.conversations.firstOrNull { it.id == id } ?: return
        if (row.canOpenThread) row.lastStatus?.id?.let(openThread)
    }

    private fun submit(intent: Intent) {
        if (active()) store.accept(intent)
    }

    override fun onReadClick(id: String) = submit(Intent.Read(id))
    override fun onRemoveClick(id: String) = submit(Intent.Remove(id))
    override fun onRemoveConfirm() = submit(Intent.Confirm)
    override fun onRemoveDismiss() = submit(Intent.Dismiss)
    override fun onLoadMore() = submit(Intent.LoadMore)
    override fun onRetryClick() = submit(Intent.Retry)

    // Root also updates retained entries while a profile, editor or thread covers the inbox.
    private fun update(intent: Intent) {
        if (valid()) store.accept(intent)
    }

    override fun onAccountBlocked(accountId: String) {
        if (valid()) {
            blockedReaders.add(accountId)
            store.accept(Intent.BlocksChanged)
        }
    }

    override fun refresh() = update(Intent.Refresh())
    override fun refreshAfterSafetyChange() = update(Intent.Refresh(clear = true))
    override fun removeStatus(id: String) = update(Intent.StatusChanged(id, null))
    override fun updateStatus(status: Status) = update(Intent.StatusChanged(status.id, status))
}
