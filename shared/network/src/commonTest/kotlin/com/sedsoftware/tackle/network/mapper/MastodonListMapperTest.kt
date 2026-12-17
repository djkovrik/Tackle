package com.sedsoftware.tackle.network.mapper

import assertk.assertThat
import assertk.assertions.isEqualTo
import com.sedsoftware.tackle.domain.model.MastodonList
import com.sedsoftware.tackle.domain.model.type.ListRepliesPolicy
import com.sedsoftware.tackle.network.response.MastodonListResponse
import com.sedsoftware.tackle.utils.test.JsonBasedTest
import kotlin.test.Test

class MastodonListMapperTest : JsonBasedTest() {
    @Test
    fun absentAndUnknownSettingsRemainUnavailable() {
        val lists = responseFromFile<List<MastodonListResponse>>("src/commonTest/resources/responses/api_v1_lists.json")
        assertThat(lists.map(MastodonListMapper::map)).isEqualTo(
            listOf(
                MastodonList("001", "Old", null, null),
                MastodonList("002", "Friends", ListRepliesPolicy.FOLLOWED, false),
                MastodonList("003", "New", null, true),
            )
        )
    }
}
