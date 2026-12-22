@file:Suppress("MagicNumber")

package com.sedsoftware.tackle.compose.ui.status

import assertk.assertThat
import assertk.assertions.isEqualTo
import kotlin.test.Test

class CountFormatTest {
    private val en = CountFormat(".", "K", "M")
    private val ru = CountFormat(",", "К", "М")

    @Test
    fun roundsHalfUpWithoutDisplayingAThousandThousands() {
        mapOf(
            Long.MIN_VALUE to "",
            -1L to "",
            0L to "",
            999L to "999",
            1_000L to "1K",
            1_049L to "1K",
            1_050L to "1.1K",
            999_949L to "999.9K",
            999_950L to "1M",
            999_999L to "1M",
            1_000_000L to "1M",
            1_050_000L to "1.1M",
            Long.MAX_VALUE to "9223372036854.8M",
        ).forEach { (value, expected) -> assertThat(en.compact(value)).isEqualTo(expected) }
    }

    @Test
    fun russianCountsHaveCyrillicUnitsAndADecimalComma() {
        assertThat(ru.compact(12_600)).isEqualTo("12,6К")
        assertThat(ru.compact(999_950)).isEqualTo("1М")
        assertThat(ru.compact(1_250_000)).isEqualTo("1,3М")
    }
}
