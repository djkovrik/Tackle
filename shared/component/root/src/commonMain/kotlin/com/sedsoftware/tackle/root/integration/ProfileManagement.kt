package com.sedsoftware.tackle.root.integration

import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.value.Value
import com.arkivanov.essenty.backhandler.BackCallback
import com.arkivanov.essenty.lifecycle.Lifecycle
import com.arkivanov.essenty.lifecycle.doOnDestroy
import com.sedsoftware.tackle.domain.api.PostRequest
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.coroutineContext

internal class ProfileManagement(
    private val request: PostRequest? = null,
    private val revisions: StateFlow<Long>? = null,
    val localDomain: String = "",
    val owner: String = "",
    // A paginated first page cannot rule out an earlier endorsement after reopening.
    val uncertainAccounts: MutableSet<String> = mutableSetOf(),
) {
    fun current() = request?.current?.invoke() != false

    fun <T : Any> bind(
        context: ComponentContext,
        scope: CoroutineScope,
        state: Value<T>,
        intercept: (T) -> Boolean,
        back: () -> Unit,
        expire: () -> Unit,
    ) {
        val callback = BackCallback { back() }
        val subscription = state.subscribe { callback.isEnabled = intercept(it) }
        context.backHandler.register(callback)
        context.lifecycle.doOnDestroy {
            subscription.cancel()
            context.backHandler.unregister(callback)
            scope.cancel()
        }
        if (revisions != null) scope.launch {
            revisions.collect {
                if (!current()) {
                    expire()
                    scope.cancel()
                }
            }
        }
    }

    fun active(context: ComponentContext) = context.lifecycle.state == Lifecycle.State.RESUMED && current()

    suspend fun <T> run(dispatchers: TackleDispatchers, block: suspend () -> T): Result<T> {
        val result = withContext(dispatchers.io + (request ?: EmptyCoroutineContext)) {
            checkCurrent()
            runCatching { block() }.onFailure { if (it is CancellationException) throw it }
        }
        checkCurrent()
        return result
    }

    suspend fun checkCurrent() {
        coroutineContext.ensureActive()
        if (!current()) throw CancellationException("Profile session changed")
    }
}
