package com.sedsoftware.tackle.utils

import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.offsetAt
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes

object ScheduledTime {
    private val minimumDelay = 5.minutes

    fun resolve(
        dateMillis: Long,
        hour: Int,
        minute: Int,
        now: Instant = Clock.System.now(),
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
    ): String? {
        val local = DateTimeUtils.getDateTimeFromPickers(dateMillis, hour, minute)
        val instant = local.toInstant(timeZone)
        // The picker cannot distinguish the two occurrences of a repeated wall time.
        // Try the offset after the transition as well as the default (earlier) one.
        val alternate = local.toInstant(timeZone.offsetAt(instant + 1.days))
        val ambiguous = alternate != instant && alternate.toLocalDateTime(timeZone) == local
        val valid = instant.toLocalDateTime(timeZone) == local && !ambiguous
        return instant.takeIf { valid && it - now >= minimumDelay }?.toString()
    }
}
