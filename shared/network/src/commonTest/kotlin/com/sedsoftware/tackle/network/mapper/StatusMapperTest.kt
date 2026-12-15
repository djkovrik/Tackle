package com.sedsoftware.tackle.network.mapper

import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNotEmpty
import assertk.assertions.isNotEqualTo
import assertk.assertions.isNotNull
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.sedsoftware.tackle.domain.model.PreviewCard
import com.sedsoftware.tackle.domain.model.PreviewCardAuthor
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.type.ShortDateUnit
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.network.response.StatusResponse
import com.sedsoftware.tackle.utils.test.JsonBasedTest
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test

class StatusMapperTest : JsonBasedTest() {

    @Test
    fun `modern card should retain ordered authors without legacy fields`() {
        val card = mapCard(
            """{"authors":[
                {"name":"Ada","url":"https://example.org/ada","account":null},
                {"name":"Lin","url":"","account":null}
            ]}"""
        )

        assertThat(card.authorName).isEqualTo("Ada")
        assertThat(card.authors).isEqualTo(
            listOf(PreviewCardAuthor("Ada", "https://example.org/ada", null), PreviewCardAuthor("Lin", "", null))
        )
    }

    @Test
    fun `modern authors should override conflicting legacy attribution`() {
        val card = mapCard(
            """{"authors":[{"name":"Ada","url":"","account":null}],"author_name":"Lin","author_url":"https://example.org/lin"}"""
        )

        assertThat(card.authors.single()).isEqualTo(PreviewCardAuthor("Ada", "", null))
    }

    @Test
    fun `legacy card should provide a single author without an account`() {
        val card = mapCard("""{"author_name":"Lin","author_url":"https://example.org/lin"}""")

        assertThat(card.authorName).isEqualTo("Lin")
        assertThat(card.authors.single()).isEqualTo(PreviewCardAuthor("Lin", "https://example.org/lin", null))
    }

    @Test
    fun `empty authors should preserve partial legacy attribution without inventing an author`() {
        val card = mapCard("""{"authors":[]}""")
        assertThat(card.authors).isEmpty()
        assertThat(card.authorName).isEmpty()

        val legacy = mapCard("""{"authors":[],"author_url":"https://example.org/lin"}""")
        assertThat(legacy.authors.single()).isEqualTo(PreviewCardAuthor("", "https://example.org/lin", null))
    }

    private fun mapCard(attribution: String): PreviewCard {
        val status = responseFromFile<JsonObject>("src/commonTest/resources/responses/api_v1_statuses_normal.json")
        val card = status.getValue("reblog").jsonObject.getValue("card").jsonObject
        val fields = card - setOf("authors", "author_name", "author_url") + json.parseToJsonElement(attribution).jsonObject
        val response = json.decodeFromJsonElement<StatusResponse>(JsonObject(status + ("card" to JsonObject(fields))))
        return requireNotNull(StatusMapper.map(response).card)
    }

    @Test
    fun `StatusMapper should map status response to entity`() = runTest {
        // given
        val response: StatusResponse = responseFromFile("src/commonTest/resources/responses/api_v1_statuses_normal.json")
        // when
        val mapped: Status = StatusMapper.map(response)
        // then
        with(mapped) {
            assertThat(id).isNotEmpty()
            assertThat(createdAt).isNotNull()
            assertThat(createdAtShort).isNotEqualTo(ShortDateUnit.Now)
            assertThat(editedAt).isNull()
            assertThat(editedAtShort).isNull()
            assertThat(inReplyToId).isEmpty()
            assertThat(inReplyToAccountId).isEmpty()
            assertThat(sensitive).isTrue()
            assertThat(spoilerText).isNotEmpty()
            assertThat(visibility).isEqualTo(StatusVisibility.UNLISTED)
            assertThat(language).isEqualTo("en")
            assertThat(uri).isNotEmpty()
            assertThat(url).isNotEmpty()
            assertThat(repliesCount).isEqualTo(0)
            assertThat(reblogsCount).isEqualTo(0)
            assertThat(favouritesCount).isEqualTo(0)
            assertThat(favourited).isFalse()
            assertThat(reblogged).isFalse()
            assertThat(reblog).isNotNull()
            val linkedCard = requireNotNull(reblog?.card)
            assertThat(linkedCard.authorName).isEqualTo("Andy Piper")
            assertThat(linkedCard.authors.single().url).isEqualTo("https://macaw.social/@andypiper")
            assertThat(linkedCard.authors.single().account?.id).isEqualTo("109342110818443165")
            assertThat(muted).isFalse()
            assertThat(bookmarked).isFalse()
            assertThat(pinned).isFalse()
            assertThat(content).isEqualTo("\u003cp\u003eTest post\u003c/p\u003e")
            assertThat(contentAsPlainText).isEqualTo("Test post")
            assertThat(application!!.name).isNotEmpty()
            assertThat(account).isNotNull()
            assertThat(mediaAttachments).isNotEmpty()
            assertThat(mentions).isNotEmpty()
            assertThat(tags).isNotEmpty()
            assertThat(emojis).isNotEmpty()
            assertThat(poll).isNotNull()
        }
    }
}
