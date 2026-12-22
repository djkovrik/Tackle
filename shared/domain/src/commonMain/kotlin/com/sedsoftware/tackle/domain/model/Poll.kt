package com.sedsoftware.tackle.domain.model

import kotlinx.datetime.Clock
import kotlinx.datetime.LocalDateTime

data class Poll(
    val id: String,
    val expiresAt: LocalDateTime,
    val expiresAtStr: String,
    val expired: Boolean,
    val multiple: Boolean,
    val votesCount: Long?,
    val votersCount: Long?,
    val options: List<PollOption>,
    val emojis: List<CustomEmoji>,
    val voted: Boolean,
    val hideTotals: Boolean,
    val ownVotes: List<Int>,
    val expiresAtEpochMillis: Long? = null,
    val requiresRefresh: Boolean = false,
) {
    val isClosed: Boolean
        get() = expired || (expiresAtEpochMillis != null && expiresAtEpochMillis <= Clock.System.now().toEpochMilliseconds())

    val canSelect: Boolean
        get() = !voted && !isClosed && !requiresRefresh && id.isNotBlank() &&
            options.size >= 2 && options.all { it.title.isNotBlank() }

    val canSubmit: Boolean
        get() = canSelect && ownVotes.isNotEmpty() && (multiple || ownVotes.size == 1) &&
            ownVotes.distinct().size == ownVotes.size && ownVotes.all { it in options.indices }

    val resultsHidden: Boolean
        get() = hideTotals || options.any { it.votesCount == null }

    // Multiple selections can add several votes per account. Never infer participants from the sum.
    fun share(option: PollOption): Float? {
        val participants = if (multiple) votersCount else votesCount
        val count = option.votesCount
        return when {
            resultsHidden || (!voted && !isClosed) -> null
            participants == null || count == null || count !in 0L..participants -> null
            participants == 0L -> 0f
            else -> count.toFloat() / participants
        }
    }
}

data class PollOption(
    val title: String,
    val votesCount: Long?,
)
