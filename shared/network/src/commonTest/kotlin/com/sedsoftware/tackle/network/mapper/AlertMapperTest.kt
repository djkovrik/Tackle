package com.sedsoftware.tackle.network.mapper

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import com.sedsoftware.tackle.domain.model.AlertPolicy
import com.sedsoftware.tackle.domain.model.AlertRule
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.network.response.AlertPolicyResponse
import com.sedsoftware.tackle.network.response.AlertRequestResponse
import com.sedsoftware.tackle.network.response.AlertResponse
import com.sedsoftware.tackle.network.response.GroupedAlertsResponse
import com.sedsoftware.tackle.utils.test.JsonBasedTest
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlin.test.Test
import kotlin.test.assertFailsWith

class AlertMapperTest : JsonBasedTest() {
    @Test
    fun joinsByExactIdsAndKeepsNotificationFiltersAndUnknownEvents() {
        val response = responseFromFile<GroupedAlertsResponse>("src/commonTest/resources/responses/api_v2_notifications.json")
        val (quote, future) = AlertMapper.groups(response)
        assertThat(quote.key).isEqualTo("opaque/group")
        assertThat(quote.notificationId).isEqualTo("124000000000000049")
        assertThat(quote.count).isEqualTo(3)
        assertThat(quote.accounts.single().id).isEqualTo("124000000000000021")
        assertThat(quote.status?.id).isEqualTo("124000000000000031")
        val filter = requireNotNull(quote.status).filtered.single().filter
        assertThat(filter.context).isEqualTo(listOf(FilterContext.NOTIFICATIONS))
        assertThat(filter.filterAction).isEqualTo(FilterAction.WARN)
        assertThat(future.type).isEqualTo("unknown_future_type")
        assertThat(future.notificationId).isEqualTo("0124000000000000048")
        assertThat(future.accounts.single().id).isEqualTo("124000000000000021")
        assertThat(future.status).isNull()
    }

    @Test
    fun individualAndRequestKeepDistinctIdsAndFilteredStatuses() {
        val fixture = responseFromFile<JsonObject>("src/commonTest/resources/responses/api_v2_notifications.json")
        val actor = fixture.getValue("accounts").jsonArray.single()
        val post = fixture.getValue("statuses").jsonArray.single()
        val item = """{"id":124000000000000049,"type":"mention","account":$actor,"status":$post}"""
        val notice = AlertMapper.individual(json.decodeFromString<AlertResponse>(item))
        assertThat(notice.key).isEqualTo("124000000000000049")
        assertThat(notice.notificationId).isEqualTo(notice.key)
        assertThat(notice.grouped).isFalse()
        assertThat(notice.accounts.single().id).isEqualTo("124000000000000021")
        assertThat(notice.status?.filtered?.size).isEqualTo(1)

        val row = """{"id":"001","notifications_count":"3","account":$actor,"last_status":$post}"""
        val request = AlertMapper.request(json.decodeFromString<AlertRequestResponse>(row))
        assertThat(request.id).isEqualTo("001")
        assertThat(request.count).isEqualTo(3)
        assertThat(request.account.id).isEqualTo("124000000000000021")
        assertThat(request.lastStatus?.id).isEqualTo("124000000000000031")
        assertThat(request.lastStatus?.filtered?.size).isEqualTo(1)
    }

    @Test
    fun unknownRuleDoesNotSilentlyChangeThePolicy() {
        val payload = """{"for_not_following":"accept","for_not_followers":"filter","for_new_accounts":"drop",
                         "for_private_mentions":"accept","for_limited_accounts":"filter"}"""
        val expected = AlertPolicy(AlertRule.ACCEPT, AlertRule.FILTER, AlertRule.DROP, AlertRule.ACCEPT, AlertRule.FILTER)
        assertThat(AlertMapper.policy(json.decodeFromString<AlertPolicyResponse>(payload))).isEqualTo(expected)
        assertFailsWith<SerializationException> {
            AlertMapper.policy(json.decodeFromString<AlertPolicyResponse>(payload.replace("drop", "other")))
        }
    }
}
