package com.sedsoftware.tackle.network.mapper

import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNotEmpty
import assertk.assertions.isTrue
import com.sedsoftware.tackle.network.response.StatusEditResponse
import com.sedsoftware.tackle.utils.test.JsonBasedTest
import kotlin.test.Test

class StatusEditMapperTest : JsonBasedTest() {

    @Test
    fun revisionsShouldKeepIndependentWarningsMediaAndPollTitles() {
        val response = responseFromFile<List<StatusEditResponse>>("src/commonTest/resources/responses/api_v1_statuses_history.json")
        val (first, second, current) = response.map(StatusEditMapper::map)

        assertThat(first.content).isEqualTo("<p>First</p>")
        assertThat(first.contentAsPlainText).isEqualTo("First")
        assertThat(first.createdAtPretty).isNotEmpty()
        assertThat(first.spoilerText).isEqualTo("Weather")
        assertThat(first.sensitive).isFalse()
        assertThat(first.pollOptions).isEmpty()
        assertThat(second.sensitive).isTrue()
        assertThat(second.spoilerText).isEmpty()
        assertThat(second.pollOptions).isEmpty()
        assertThat(second.mediaAttachments.single().description).isEqualTo("Rain")
        assertThat(current.emojis.single().shortcode).isEqualTo("sun")
        assertThat(current.pollOptions).isEqualTo(listOf("Yes", "No"))
    }
}
