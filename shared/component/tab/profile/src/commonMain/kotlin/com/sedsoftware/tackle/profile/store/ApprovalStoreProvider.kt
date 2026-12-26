package com.sedsoftware.tackle.profile.store

import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineBootstrapper
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineExecutorFactory
import com.sedsoftware.tackle.domain.StoreCreate
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.profile.ProfileTabComponent.Approval
import com.sedsoftware.tackle.profile.domain.ProfileManager
import com.sedsoftware.tackle.profile.store.ApprovalStore.Intent
import com.sedsoftware.tackle.utils.extension.unwrap
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class ApprovalStoreProvider(
    private val storeFactory: StoreFactory,
    private val manager: ProfileManager,
    private val dispatchers: TackleDispatchers,
    private val currentSession: () -> Boolean,
) {
    @StoreCreate
    fun create(): ApprovalStore =
        object : ApprovalStore, Store<Intent, Approval, Throwable> by storeFactory.create<Intent, Request, Msg, Approval, Throwable>(
            name = "ApprovalStore",
            initialState = Approval(),
            autoInit = false,
            bootstrapper = coroutineBootstrapper(dispatchers.main) { dispatch(Request(null)) },
            executorFactory = coroutineExecutorFactory(dispatchers.main) {
                onAction<Request> { request ->
                    dispatch(Msg.Started)
                    launch {
                        val result = withContext(dispatchers.io) { manager.approval(request.change) }
                        if (!currentSession()) return@launch
                        unwrap(
                            result = result,
                            onSuccess = { dispatch(Msg.Confirmed(it)) },
                            onError = {
                                dispatch(Msg.Failed)
                                publish(it)
                            },
                        )
                    }
                }
                onIntent<Intent.Change> { intent ->
                    val current = state()
                    if (!current.busy && current.locked != null && current.locked != intent.locked) {
                        forward(Request(intent.locked))
                    }
                }
                onIntent<Intent.Retry> {
                    val current = state()
                    // A failed load has no value. A failed toggle always targets the opposite value.
                    if (current.failed) forward(Request(current.locked?.not()))
                }
            },
            reducer = { msg ->
                when (msg) {
                    Msg.Started -> copy(busy = true, failed = false)
                    Msg.Failed -> copy(busy = false, failed = true)
                    is Msg.Confirmed -> Approval(locked = msg.locked)
                }
            },
        ) {}

    private data class Request(val change: Boolean?)

    private sealed interface Msg {
        data object Started : Msg
        data object Failed : Msg
        data class Confirmed(val locked: Boolean) : Msg
    }
}
