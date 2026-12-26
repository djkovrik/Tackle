package com.sedsoftware.tackle.network.mapper

import assertk.assertThat
import assertk.assertions.isEqualTo
import com.sedsoftware.tackle.domain.model.ScheduledStatus
import com.sedsoftware.tackle.domain.model.ScheduledStatusPoll
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.network.response.ScheduledStatusResponse
import com.sedsoftware.tackle.utils.test.JsonBasedTest
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test

class ScheduledStatusMapperTest : JsonBasedTest() {

    @Test
    fun `scheduled status should preserve publication details with or without deprecated parameters`() {
        val original = responseFromFile<JsonObject>("src/commonTest/resources/responses/api_v1_statuses_scheduled.json")
        val currentParams = original.getValue("params").jsonObject - setOf("application_id", "with_rate_limit")
        val current = JsonObject(original + ("params" to JsonObject(currentParams)))

        val mapped = mapStatus(current)

        assertThat(mapped).isEqualTo(mapStatus(original))
        with(mapped) {
            assertThat(id).isEqualTo("149954")
            assertThat(scheduledAt).isEqualTo(Instant.parse("2024-08-28T13:19:00Z").toLocalDateTime(TimeZone.currentSystemDefault()))
            assertThat(scheduledInstant).isEqualTo(Instant.parse("2024-08-28T13:19:00Z"))
            assertThat(params.text).isEqualTo("Poll scheduled")
            assertThat(params.language).isEqualTo("en")
            assertThat(params.visibility).isEqualTo(StatusVisibility.PUBLIC)
            assertThat(params.poll).isEqualTo(
                ScheduledStatusPoll(multiple = true, hideTotals = true, expiresIn = 86400L, options = listOf("aaa", "bbb", "ccc"))
            )
            assertThat(mediaAttachments.single().id).isEqualTo("113034063417455318")
        }
    }

    private fun mapStatus(response: JsonObject): ScheduledStatus =
        ScheduledStatusMapper.map(json.decodeFromJsonElement<ScheduledStatusResponse>(response))
}
