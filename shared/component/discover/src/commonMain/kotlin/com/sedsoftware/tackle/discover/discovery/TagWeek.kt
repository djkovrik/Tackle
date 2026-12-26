package com.sedsoftware.tackle.discover.discovery

import com.sedsoftware.tackle.domain.model.HashTag

private const val DAYS = 7
private const val DAY_SECONDS = 86_400L

/** A complete Mastodon week, in reading order. Missing or invalid observations are never zeroes. */
class TagWeek internal constructor(val daily: List<Long>, val total: Long)

fun HashTag.week(): TagWeek? {
    if (history.size != DAYS) return null
    val days = history.mapNotNull { row ->
        val day = row.day.unsignedLong() ?: return@mapNotNull null
        val posts = row.uses.unsignedLong() ?: return@mapNotNull null
        day to posts
    }.sortedBy { it.first }
    if (days.size != DAYS || days.zipWithNext().any { (a, b) -> b.first - a.first != DAY_SECONDS }) return null
    val daily = days.map { it.second }
    return daily.checkedSum()?.let { TagWeek(daily, it) }
}

private fun List<Long>.checkedSum(): Long? = fold(0L) { sum, posts ->
    if (posts > Long.MAX_VALUE - sum) return null
    sum + posts
}

private fun String.unsignedLong() = takeIf { value -> value.all { it in '0'..'9' } }?.toLongOrNull()
