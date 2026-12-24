package com.sedsoftware.tackle.domain

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch

class TackleExceptionHandler(private val logoutAction: () -> Unit = {}) {

    val messaging: Flow<TackleException>
        get() = _messaging

    private val _messaging: MutableSharedFlow<TackleException> = MutableSharedFlow()

    fun consume(throwable: Throwable, scope: CoroutineScope, onLogout: () -> Unit = logoutAction) {
        val target: TackleException = throwable.wrap()
        scope.launch {
            when (target.action) {
                TackleException.Action.SHOW_MESSAGE -> _messaging.emit(target)
                TackleException.Action.LOGOUT -> onLogout()
                TackleException.Action.NONE -> Unit
            }
        }
    }

    // A revoke can finish between two Activity owners. Deliver once to the signed-out UI.
    suspend fun reportRevocationFailure(current: () -> Boolean) {
        _messaging.subscriptionCount.first { it > 0 }
        if (current()) _messaging.emit(TackleException.TokenRevocationFailed)
    }

    private fun Throwable.wrap(): TackleException =
        if (this !is TackleException) {
            TackleException.Unknown(this)
        } else {
            this
        }
}
