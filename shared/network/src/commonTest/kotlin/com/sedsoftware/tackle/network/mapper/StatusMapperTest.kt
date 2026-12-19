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
import com.sedsoftware.tackle.domain.model.QuoteState
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.StatusQuote
import com.sedsoftware.tackle.domain.model.activeFilters
import com.sedsoftware.tackle.domain.model.isHiddenIn
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.domain.model.type.ShortDateUnit
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.network.response.StatusResponse
import com.sedsoftware.tackle.utils.test.JsonBasedTest
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test

class StatusMapperTest : JsonBasedTest() {

    @Test
    fun refreshedStatusUsesCurrentTimeForCreationAndEdit() {
        val original = responseFromFile<JsonObject>("src/commonTest/resources/responses/api_v1_statuses_normal.json")
        val row = JsonObject(
            original + mapOf(
                "created_at" to JsonPrimitive("2025-01-14T11:00:00Z"),
                "edited_at" to JsonPrimitive("2025-01-14T11:45:00Z"),
            )
        )
        val response = json.decodeFromJsonElement<StatusResponse>(row)
        val clock = object : Clock {
            var current = Instant.parse("2025-01-14T11:45:00Z")
            override fun now(): Instant = current
        }
        val initial = StatusMapper.mapWithClock(response, clock)
        assertThat(initial.createdAtShort).isEqualTo(ShortDateUnit.Minutes(45))
        assertThat(initial.editedAtShort).isEqualTo(ShortDateUnit.Now)

        clock.current = Instant.parse("2025-01-14T12:00:00Z")
        val refreshed = StatusMapper.mapWithClock(response, clock)
        assertThat(refreshed.createdAtShort).isEqualTo(ShortDateUnit.Hours(1))
        assertThat(refreshed.editedAtShort).isEqualTo(ShortDateUnit.Minutes(15))
    }

    @Test
    fun mastodon40NullableMatchesAnd44MediaActionSurviveBoostMapping() {
        val boost = responseFromFile<JsonObject>("src/commonTest/resources/responses/api_v1_statuses_normal.json")
        val post = boost.getValue("reblog").jsonObject
        val filters = json.parseToJsonElement(
            """[{"filter":{"filter_action":"warn","context":["notifications"],"keywords":[{"whole_word":true}]},
                 "keyword_matches":null,"status_matches":null},
                {"filter":{"filter_action":"hide","context":["public"]}},
                {"filter":{"filter_action":"blur","context":["account"]}}]"""
        )
        val nested = JsonObject(post + ("filtered" to filters))
        val row = JsonObject(boost - "filtered" + ("reblog" to nested))
        val mapped = StatusMapper.map(json.decodeFromJsonElement<StatusResponse>(row))

        val warning = mapped.activeFilters(FilterContext.NOTIFICATIONS).single()
        assertThat(warning.keywordMatches).isEmpty()
        assertThat(warning.statusMatches).isEmpty()
        assertThat(warning.filter.keywords.single().wholeWord).isTrue()
        assertThat(warning.filter.filterAction).isEqualTo(FilterAction.WARN)
        assertThat(mapped.isHiddenIn(FilterContext.PUBLIC)).isTrue()
        assertThat(mapped.activeFilters(FilterContext.ACCOUNT).single().filter.filterAction).isEqualTo(FilterAction.BLUR)
        assertThat(mapped.activeFilters(FilterContext.HOME)).isEmpty()
    }

    @Test
    fun `quote approval retains manual and automatic permissions and defaults to unknown`() {
        val post = responseFromFile<JsonObject>("src/commonTest/resources/responses/api_v1_statuses_normal.json")
        val old = StatusMapper.map(json.decodeFromJsonElement<StatusResponse>(post))
        assertThat(old.quoteApproval).isNull()
        assertThat(old.quotesCount).isEqualTo(0)
        val policy = json.parseToJsonElement("""{"automatic":["following"],"manual":["public"],"current_user":"manual"}""")
        val row = JsonObject(post + ("quote_approval" to policy) + ("quotes_count" to JsonPrimitive(3)))
        val mapped = StatusMapper.map(json.decodeFromJsonElement<StatusResponse>(row))
        val approval = requireNotNull(mapped.quoteApproval)
        assertThat(approval.automatic).isEqualTo(listOf("following"))
        assertThat(approval.manual).isEqualTo(listOf("public"))
        assertThat(approval.currentUser).isEqualTo("manual")
        assertThat(mapped.quotesCount).isEqualTo(3)
        val partial = JsonObject(post + ("quote_approval" to JsonObject(emptyMap())))
        assertThat(StatusMapper.map(json.decodeFromJsonElement<StatusResponse>(partial)).quoteApproval?.currentUser).isEqualTo("unknown")
    }

    @Test
    fun `accepted quote in a boost should preserve the original and its shallow quote`() {
        val boost = responseFromFile<JsonObject>("src/commonTest/resources/responses/api_v1_statuses_normal.json")
        val post = boost.getValue("reblog").jsonObject
        val shallow = json.parseToJsonElement("""{"state":"accepted","quoted_status_id":"nested"}""")
        val quoted = JsonObject(post + ("id" to JsonPrimitive("original")) + ("quote" to shallow))
        val full = json.parseToJsonElement("""{"state":"accepted","quoted_status":$quoted}""")
        val row = JsonObject(boost + ("reblog" to JsonObject(post + ("quote" to full))))

        val mapped = StatusMapper.map(json.decodeFromJsonElement<StatusResponse>(row))

        assertThat(mapped.quote).isNull()
        val quote = requireNotNull(mapped.reblog?.quote)
        assertThat(quote.state).isEqualTo(QuoteState.ACCEPTED)
        val original = requireNotNull(quote.quotedStatus)
        assertThat(original.id).isEqualTo("original")
        assertThat(quote.quotedStatusId).isEqualTo(original.id)
        assertThat(original.quote).isEqualTo(StatusQuote(QuoteState.ACCEPTED, quotedStatusId = "nested"))
    }

    @Test
    fun `filtered quote should not expose a navigation target`() {
        val boost = responseFromFile<JsonObject>("src/commonTest/resources/responses/api_v1_statuses_normal.json")
        val post = boost.getValue("reblog").jsonObject
        val filtered = JsonObject(post + ("filtered" to boost.getValue("filtered")))
        val full = json.parseToJsonElement("""{"state":"accepted","quoted_status":$filtered}""")
        val response = json.decodeFromJsonElement<StatusResponse>(JsonObject(post + ("quote" to full)))
        val quote = requireNotNull(StatusMapper.map(response).quote)
        assertThat(quote.state).isEqualTo(QuoteState.ACCEPTED)
        assertThat(quote.openableId).isNull()
        val beforeExpiration = Instant.parse("2022-01-01T00:00:00Z")
        assertThat(quote.forContext(FilterContext.HOME, beforeExpiration).openableId).isNull()
        assertThat(quote.forContext(FilterContext.UNKNOWN, beforeExpiration).openableId).isNull()
        assertThat(quote.forContext(FilterContext.THREAD, beforeExpiration).openableId).isEqualTo(quote.quotedStatusId)
        val expiration = Instant.parse("2022-09-20T17:27:39.296Z")
        assertThat(quote.forContext(FilterContext.HOME, expiration).openableId).isEqualTo(quote.quotedStatusId)
    }

    @Test
    fun `unknown context and permanent filters should stay hidden`() {
        val post = responseFromFile<JsonObject>("src/commonTest/resources/responses/api_v1_statuses_normal.json").getValue("reblog")
        val filters = json.parseToJsonElement(
            """[{"filter":{"context":["future"],"expires_at":null,"keywords":[{"whole_word":true}]}},
                {"filter":{"context":["home"],"expires_at":"invalid"}}]"""
        )
        val row = JsonObject(post.jsonObject + ("filtered" to filters))
        val status = StatusMapper.map(json.decodeFromJsonElement<StatusResponse>(row))
        val quote = StatusQuote(QuoteState.ACCEPTED, quotedStatus = status)
        assertThat(quote.forContext(FilterContext.HOME).quotedStatus?.filtered?.size).isEqualTo(2)
        assertThat(quote.forContext(FilterContext.THREAD).openableId).isNull()
    }

    @Test
    fun `inline fallback should only be removed for structured quotes`() {
        val boost = responseFromFile<JsonObject>("src/commonTest/resources/responses/api_v1_statuses_normal.json")
        val html = """<p>Comment</p><p class="quote-inline">RE: <a href="https://example.org/post">Post</a></p>"""
        val post = boost.getValue("reblog").jsonObject + ("content" to JsonPrimitive(html))
        val quote = json.parseToJsonElement("""{"state":"deleted","quoted_status":null}""")
        val response = json.decodeFromJsonElement<StatusResponse>(JsonObject(post + ("quote" to quote)))
        val mapped = StatusMapper.map(response)
        assertThat(mapped.quote).isEqualTo(StatusQuote(QuoteState.DELETED))
        assertThat(mapped.content).isEqualTo("<p>Comment</p>")
        assertThat(mapped.contentAsPlainText.trim()).isEqualTo("Comment")

        val legacy = json.decodeFromJsonElement<StatusResponse>(JsonObject(post))
        assertThat(StatusMapper.map(legacy).content).isEqualTo(html)
    }

    @Test
    fun `unavailable quotes should discard supplied content and identifiers`() {
        val boost = responseFromFile<JsonObject>("src/commonTest/resources/responses/api_v1_statuses_normal.json")
        val post = boost.getValue("reblog").jsonObject
        mapOf(
            "revoked" to QuoteState.REVOKED,
            "blocked_account" to QuoteState.BLOCKED_ACCOUNT,
            "future_state" to QuoteState.UNAUTHORIZED,
        ).forEach { (state, expected) ->
            val quote = json.parseToJsonElement("""{"state":"$state","quoted_status":$post,"quoted_status_id":"private"}""")
            val response = json.decodeFromJsonElement<StatusResponse>(JsonObject(post + ("quote" to quote)))
            assertThat(StatusMapper.map(response).quote).isEqualTo(StatusQuote(expected))
        }
    }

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
