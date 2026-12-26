package com.sedsoftware.tackle.discover.discovery.integration

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.sedsoftware.tackle.discover.discovery.week
import com.sedsoftware.tackle.domain.model.HashTag
import com.sedsoftware.tackle.domain.model.HashTagHistory
import kotlin.test.Test

class TagWeekTest {
    private val days = List(7) { HashTagHistory((1_728_000_000L + it * 86_400L).toString(), it.toString(), "999") }
    private val tag = HashTag("test", "", days.reversed(), false, true, true, false)

    @Test
    fun newestFirstCountsPostsChronologicallyAndPreservesRealZero() {
        val week = checkNotNull(tag.week())
        assertThat(week.daily).isEqualTo((0L..6L).toList())
        assertThat(week.total).isEqualTo(21L)
        val zero = checkNotNull(tag.copy(history = days.map { it.copy(uses = "0") }).week())
        assertThat(zero.daily).isEqualTo(List(7) { 0L })
        assertThat(zero.total).isEqualTo(0L)
    }

    @Test
    fun malformedWeekDoesNotChangeItsNeighbors() {
        val invalid = listOf(
            days.drop(1), days + days.first(), days.drop(1) + days.last(),
            days.dropLast(1) + days.last().copy(day = "1728604800"),
            days.drop(1) + days.first().copy(day = "yesterday"),
        ) + listOf("", "3.5", "?", "-1", "+2", " 0", Long.MAX_VALUE.toString()).map { count ->
            days.drop(1) + days.first().copy(uses = count)
        }
        invalid.forEach { rows ->
            val broken = tag.copy(history = rows)
            assertThat(broken.week()).isNull()
            assertThat(listOf(tag, broken, tag).map { it.week()?.total }).isEqualTo(listOf(21L, null, 21L))
        }
    }
}
