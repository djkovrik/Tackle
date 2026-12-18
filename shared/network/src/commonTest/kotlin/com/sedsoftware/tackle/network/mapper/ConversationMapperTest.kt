package com.sedsoftware.tackle.network.mapper

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.network.response.ConversationResponse
import com.sedsoftware.tackle.utils.test.JsonBasedTest
import kotlin.test.Test

class ConversationMapperTest : JsonBasedTest() {

    @Test
    fun keepsDistinctParticipantsAndConversationsWithoutALastPost() {
        val rows = responseFromFile<List<ConversationResponse>>("src/commonTest/resources/responses/api_v1_conversations.json")
        val (first, second) = rows.map(ConversationMapper::map)
        assertThat(first.id).isEqualTo("0042")
        assertThat(first.unread).isTrue()
        assertThat(first.accounts.map { it.acct }).isEqualTo(listOf("alice@social.example", "alice"))
        assertThat(first.lastStatus?.id).isEqualTo("309")
        assertThat(first.lastStatus?.visibility).isEqualTo(StatusVisibility.DIRECT)
        assertThat(second.id).isEqualTo("0041")
        assertThat(second.unread).isFalse()
        assertThat(second.lastStatus).isNull()
    }
}
