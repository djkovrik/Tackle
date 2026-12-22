package com.sedsoftware.tackle.main.domain

import com.sedsoftware.tackle.domain.model.Poll
import kotlinx.coroutines.flow.MutableStateFlow

interface PollSessionOwner {
    val pollSession: PollSession
}

// Confined to the account's main-thread executors. A draft never leaves its row.
class PollSession {
    private data class Version(val id: String, val multiple: Boolean, val titles: List<String>)
    private fun Poll.version() = Version(id, multiple, options.map { it.title })

    private val pending = mutableSetOf<Version>()
    private val uncertain = mutableSetOf<Version>()
    private val confirmed = mutableMapOf<Version, Poll>()
    internal val changes = MutableStateFlow(0L)

    internal fun resolve(poll: Poll): Poll {
        val key = poll.version()
        return when {
            poll.voted -> poll
            key in confirmed -> confirmed.getValue(key)
            key in uncertain -> poll.copy(requiresRefresh = true)
            else -> poll
        }
    }

    internal fun begin(poll: Poll): Boolean = pending.add(poll.version())

    internal fun confirm(poll: Poll) {
        if (poll.voted) {
            confirmed[poll.version()] = poll
            uncertain.remove(poll.version())
            changes.value++
        }
    }

    internal fun finish(poll: Poll, result: Poll?, ambiguous: Boolean) {
        val key = poll.version()
        pending.remove(key)
        if (ambiguous) uncertain.add(key)
        if (result != null) {
            uncertain.remove(key)
            confirm(result)
        }
        if (ambiguous) changes.value++
    }
}
