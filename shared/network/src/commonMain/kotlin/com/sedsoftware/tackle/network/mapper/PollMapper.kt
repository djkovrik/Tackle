package com.sedsoftware.tackle.network.mapper

import com.sedsoftware.tackle.domain.model.Poll
import com.sedsoftware.tackle.domain.model.PollOption
import com.sedsoftware.tackle.network.response.PollOptionResponse
import com.sedsoftware.tackle.network.response.PollResponse
import com.sedsoftware.tackle.utils.DateTimeUtils
import com.sedsoftware.tackle.utils.extension.toLocalDateTimeCustom
import kotlinx.datetime.Instant

internal object PollMapper {

    fun map(from: PollResponse): Poll =
        Poll(
            id = from.id,
            expiresAt = from.expiresAt.orEmpty().toLocalDateTimeCustom(),
            expiresAtStr = from.expiresAt?.let { DateTimeUtils.prettify(it.toLocalDateTimeCustom()) }.orEmpty(),
            expired = from.expired,
            multiple = from.multiple,
            votesCount = from.votesCount,
            votersCount = from.votersCount,
            options = from.options.map(PollMapper::mapPollOption),
            emojis = CustomEmojiMapper.map(from.emojis),
            voted = from.voted || from.ownVotes.isNotEmpty(),
            hideTotals = from.hideTotals,
            ownVotes = from.ownVotes,
            expiresAtEpochMillis = runCatching { Instant.parse(from.expiresAt.orEmpty()).toEpochMilliseconds() }.getOrNull(),
        )

    private fun mapPollOption(from: PollOptionResponse): PollOption =
        PollOption(from.title, from.votesCount)
}
