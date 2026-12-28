package com.sedsoftware.tackle.crash

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal interface CrashReports {
    fun check(onResult: (Boolean) -> Unit)
    fun send()
    fun delete()
}

// One check and one decision per process, including across Activity recreation.
// No persistent permission, and a send never opts in the next crash.
internal class CrashConsent(private val reports: CrashReports?) {
    private var checked = false
    private val awaitingDecision = MutableStateFlow(false)
    val pending = awaitingDecision.asStateFlow()

    init {
        reports?.check { available ->
            synchronized(this) {
                if (!checked) awaitingDecision.value = available
                checked = true
            }
        }
    }

    @Synchronized
    fun send() {
        if (awaitingDecision.compareAndSet(true, false)) reports?.send()
    }

    @Synchronized
    fun delete() {
        if (awaitingDecision.compareAndSet(true, false)) reports?.delete()
    }

    // The check may still be running. A late positive result must never offer these reports for sending.
    @Synchronized
    fun suppressForDeletion() {
        checked = true
        awaitingDecision.value = false
    }

    @Synchronized
    fun discardForDeletion() {
        suppressForDeletion()
        reports?.delete()
    }
}
