package com.sedsoftware.tackle.inbox.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import com.arkivanov.decompose.value.operator.map
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.arkivanov.mvikotlin.core.instancekeeper.getStore
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.labelsChannel
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.api.ConversationsApi
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.inbox.InboxComponent
import com.sedsoftware.tackle.inbox.InboxComponent.Model
import com.sedsoftware.tackle.inbox.domain.InboxManager
import com.sedsoftware.tackle.inbox.store.InboxStore
import com.sedsoftware.tackle.inbox.store.InboxStore.Intent
import com.sedsoftware.tackle.inbox.store.InboxStoreProvider
import com.sedsoftware.tackle.utils.extension.asValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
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
) : InboxComponent, ComponentContext by componentContext {

    private val store: InboxStore = instanceKeeper.getStore {
        InboxStoreProvider(storeFactory, InboxManager(api), dispatchers.main, dispatchers.io).create(autoInit = false)
    }

    init {
        val scope = CoroutineScope(dispatchers.main)
        val labels = store.labelsChannel(scope)
        scope.launch {
            for (label in labels) {
                output(ComponentOutput.Common.ErrorCaught(label.exception))
            }
        }
        lifecycle.doOnDestroy { scope.cancel() }
        store.init()
    }

    override val model: Value<Model> = store.asValue().map { state ->
        Model(
            conversations = state.conversations,
            loading = state.loading,
            failed = state.failed,
            hasMore = state.nextMaxId != null,
            busyId = state.busyId,
            removing = state.conversations.firstOrNull { it.id == state.removingId },
        )
    }

    override fun onBackClick() = onBack()
    override fun onNewMessageClick() = compose()

    override fun onConversationClick(id: String) {
        model.value.conversations.firstOrNull { it.id == id }?.lastStatus?.id?.takeIf { it.isNotBlank() }?.let(openThread)
    }

    override fun onReadClick(id: String) = store.accept(Intent.Read(id))
    override fun onRemoveClick(id: String) = store.accept(Intent.Remove(id))
    override fun onRemoveConfirm() = store.accept(Intent.Confirm)
    override fun onRemoveDismiss() = store.accept(Intent.Dismiss)
    override fun onLoadMore() = store.accept(Intent.LoadMore)
    override fun onRetryClick() = store.accept(Intent.Retry)
    override fun refresh() = store.accept(Intent.Refresh())
    override fun refreshAfterSafetyChange() = store.accept(Intent.Refresh(clear = true))
    override fun removeStatus(id: String) = store.accept(Intent.StatusChanged(id, null))
    override fun updateStatus(status: Status) = store.accept(Intent.StatusChanged(status.id, status))
}
