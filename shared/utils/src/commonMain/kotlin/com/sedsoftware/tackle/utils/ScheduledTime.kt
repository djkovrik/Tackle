package com.sedsoftware.tackle.utils

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.offsetAt
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes

object ScheduledTime {
    private const val LAST_HOUR = 23
    private const val LAST_MINUTE = 59
    private val minimumDelay = 5.minutes

    fun resolve(
        dateMillis: Long,
        hour: Int,
        minute: Int,
        now: Instant = Clock.System.now(),
        timeZone: TimeZone = TimeZone.currentSystemDefault(),
    ): String? {
        if (hour !in 0..LAST_HOUR || minute !in 0..LAST_MINUTE) return null
        val local = DateTimeUtils.getDateTimeFromPickers(dateMillis, hour, minute)
        return resolve(local, now, timeZone)?.toString()
    }

    fun earliest(now: Instant): Instant = now + minimumDelay

    fun resolve(local: LocalDateTime, now: Instant, timeZone: TimeZone): Instant? {
        if (local.second != 0 || local.nanosecond != 0) return null
        val instant = local.toInstant(timeZone)
        // The picker cannot distinguish the two occurrences of a repeated wall time.
        // Try the offset after the transition as well as the default (earlier) one.
        val alternate = local.toInstant(timeZone.offsetAt(instant + 1.days))
        val ambiguous = alternate != instant && alternate.toLocalDateTime(timeZone) == local
        val valid = instant.toLocalDateTime(timeZone) == local && !ambiguous
        return instant.takeIf { valid && it >= earliest(now) }
    }
}
