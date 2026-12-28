package com.sedsoftware.tackle

import com.google.android.gms.tasks.TaskCompletionSource
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

class FirebaseDeletionTest {
    @Test
    fun cancellationLeavesOneSdkTaskAndRetryObservesItsResult() = runBlocking {
        val source = TaskCompletionSource<Void>()
        var calls = 0
        val deletion = DeletionTask { calls++; source.task }
        val first = launch(start = CoroutineStart.UNDISPATCHED) { deletion.await() }
        first.cancelAndJoin()
        val second = launch(start = CoroutineStart.UNDISPATCHED) { deletion.await() }
        assertFalse(second.isCompleted)
        source.setResult(null)
        second.join()
        assertEquals(1, calls)
    }

    @Test
    fun failureIsRedactedAndCanBeRetried() = runBlocking {
        val failed = TaskCompletionSource<Void>().apply { setException(Exception("private details")) }
        val success = TaskCompletionSource<Void>().apply { setResult(null) }
        val tasks = listOf(failed, success).iterator()
        val deletion = DeletionTask { tasks.next().task }
        val failure = assertFailsWith<IllegalStateException> { deletion.await() }
        assertEquals("Deletion unconfirmed", failure.message)
        deletion.await()
    }
}
