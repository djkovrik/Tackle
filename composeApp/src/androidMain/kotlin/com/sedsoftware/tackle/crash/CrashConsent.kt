package com.sedsoftware.tackle.crash

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

internal interface CrashReports {
    fun check(onResult: (Boolean) -> Unit)
    fun send()
    fun delete()
}

// One check and one decision per process, including across Activity recreation.
// No persistent permission, and a send never opts in the next crash.
internal class CrashConsent(private val reports: CrashReports?) {
    private val checked = AtomicBoolean()
    private val awaitingDecision = MutableStateFlow(false)
    val pending = awaitingDecision.asStateFlow()

    init {
        reports?.check { available ->
            if (checked.compareAndSet(false, true)) awaitingDecision.value = available
        }
    }

    fun send() {
        if (awaitingDecision.compareAndSet(true, false)) reports?.send()
    }

    fun delete() {
        if (awaitingDecision.compareAndSet(true, false)) reports?.delete()
    }
}
