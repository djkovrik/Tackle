package com.sedsoftware.tackle.main.domain

import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.PostRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

internal val REJECTED = setOf(400, 401, 403, 404, 422, 429)

interface StatusSessionOwner : PollSessionOwner {
    val statusSession: StatusSession
    override val pollSession: PollSession get() = statusSession.polls
}

// Shared by the account's main-thread executors across feeds, boosted copies and threads.
class StatusSession(
    private val matches: () -> Boolean = { true },
    private val host: String? = null,
    private val token: String? = null,
    internal val removed: (String) -> Unit = {},
) {
    private val generation = SupervisorJob()
    private val deleting = MutableValue(0)
    val pendingDeletes: Value<Int> get() = deleting
    internal val polls = PollSession()
    internal val deletions = MutableStateFlow<Map<String, Deletion>>(emptyMap())

    fun close() = generation.cancel()

    fun isCurrent(): Boolean = generation.isActive && matches()

    fun requestContext(id: String): CoroutineContext =
        if (host != null && token != null) PostRequest(id, host, token, ::isCurrent) else EmptyCoroutineContext

    internal fun submit(
        operation: DeletionRequest,
        main: CoroutineContext,
        io: CoroutineContext,
        completed: (Throwable?) -> Unit,
    ): Boolean {
        val id = operation.id
        val previous = deletions.value[id]
        if (!isCurrent() || previous?.busy == true) return false
        val request = requestContext(id)
        deleting.value++
        deletions.value += id to Deletion(operation.row, busy = true)
        // The row's store may disappear while the server is processing the request.
        CoroutineScope(main + generation).launch(start = CoroutineStart.UNDISPATCHED) {
            val outcome = withContext(io.minusKey(Job) + request) {
                operation.execute(previous?.uncertain == true)
            }
            deleting.value--
            if (!isCurrent()) return@launch
            deletions.value += id to Deletion(operation.row, busy = outcome.error == null, uncertain = outcome.uncertain)
            completed(outcome.error)
        }
        return true
    }
}

internal data class Deletion(val row: String, val busy: Boolean, val uncertain: Boolean = false)

internal class DeletionRequest(val id: String, val row: String, private val owner: String, private val manager: StatusManager) {
    class Outcome(val error: Throwable?, val uncertain: Boolean)

    suspend fun execute(reconcile: Boolean): Outcome {
        if (reconcile) {
            val failure = manager.reconcile(id, owner).exceptionOrNull()
            if (failure != null) {
                val absent = (failure as? TackleException.RemoteServerException)?.code in setOf(404, 410)
                return if (absent) Outcome(null, false) else Outcome(failure, true)
            }
        }
        val error = manager.delete(id, deleteMedia = true).exceptionOrNull()
        val code = (error as? TackleException.RemoteServerException)?.code
        return Outcome(error, error != null && code !in REJECTED)
    }
}
