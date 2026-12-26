package com.sedsoftware.tackle.network.internal

import assertk.assertThat
import assertk.assertions.isEqualTo
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.PostRequest
import com.sedsoftware.tackle.domain.model.FeaturedTag
import com.sedsoftware.tackle.domain.model.SearchRequestBundle
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection.HTTP_ACCEPTED
import java.net.HttpURLConnection.HTTP_BAD_METHOD
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import java.net.HttpURLConnection.HTTP_OK
import java.net.HttpURLConnection.HTTP_PARTIAL
import java.net.HttpURLConnection.HTTP_UNAUTHORIZED
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.test.Test
import kotlin.test.assertFailsWith

class ProfileRecommendationsApiTest {
    private val enabled = HTTP_OK to """{"id":"003","endorsed":true}"""
    private val disabled = HTTP_OK to """{"id":"003","endorsed":false}"""

    @Test
    fun accountChangesPreferModernMethodsAndCheckTheResult() = runTest {
        val calls = requests(enabled, disabled, disabled) {
            setEndorsed("003", true)
            setEndorsed("003", false)
            assertFailsWith<TackleException.SerializationException> { setEndorsed("003", true) }
        }
        assertThat(calls).isEqualTo(
            listOf(
                "POST /api/v1/accounts/003/endorse Bearer token []",
                "POST /api/v1/accounts/003/unendorse Bearer token []",
                "POST /api/v1/accounts/003/endorse Bearer token []",
            )
        )
    }

    @Test
    fun olderServersUsePinAndUnpinOnlyWhenTheModernRouteIsUnavailable() = runTest {
        val calls = requests(HTTP_NOT_FOUND to "{}", enabled, HTTP_BAD_METHOD to "{}", disabled) {
            setEndorsed("003", true)
            setEndorsed("003", false)
        }
        assertThat(calls).isEqualTo(
            listOf(
                "POST /api/v1/accounts/003/endorse Bearer token []",
                "POST /api/v1/accounts/003/pin Bearer token []",
                "POST /api/v1/accounts/003/unendorse Bearer token []",
                "POST /api/v1/accounts/003/unpin Bearer token []",
            )
        )
    }

    @Test
    fun validationAndAuthorizationErrorsAreNotRetriedAsLegacyActions() = runTest {
        val calls = requests(UNPROCESSABLE to """{"error":"Not following"}""", HTTP_UNAUTHORIZED to "{}") {
            val invalid = assertFailsWith<TackleException.RemoteServerException> { setEndorsed("003", true) }
            assertThat(invalid.code).isEqualTo(UNPROCESSABLE)
            val expired = assertFailsWith<TackleException.RemoteServerException> { setEndorsed("003", false) }
            assertThat(expired.code).isEqualTo(HTTP_UNAUTHORIZED)
        }
        assertThat(calls.size).isEqualTo(2)
    }

    @Test
    fun accountFeaturedTagsUseLocalAccountIdAndPreserveFailures() = runTest {
        val tags = """[{"id":"009","name":"Café","url":"https://remote.example/@a/tagged/Café","last_status_at":null}]"""
        val calls = requests(HTTP_OK to tags, HTTP_OK to "[]", HTTP_NOT_FOUND to "{}", HTTP_UNAUTHORIZED to "{}") {
            assertThat(getAccountFeaturedTags("003")).isEqualTo(listOf(FeaturedTag("009", "Café")))
            assertThat(getAccountFeaturedTags("003")).isEqualTo(emptyList<FeaturedTag>())
            for (code in listOf(HTTP_NOT_FOUND, HTTP_UNAUTHORIZED)) {
                val failure = assertFailsWith<TackleException.RemoteServerException> { getAccountFeaturedTags("003") }
                assertThat(failure.code).isEqualTo(code)
            }
        }
        assertThat(calls).isEqualTo(List(calls.size) { "GET /api/v1/accounts/003/featured_tags Bearer token []" })
    }

    @Test
    fun featureByNameAndRemoveByFeaturedId() = runTest {
        val tag = """{"id":"87","name":"Café","last_status_at":null}"""
        val suggestions = """[{"id":"43","name":"Café","history":[]}]"""
        val calls = requests(HTTP_OK to suggestions, HTTP_OK to tag, HTTP_OK to "[$tag]", HTTP_OK to "", HTTP_OK to "[]") {
            val name = getFeaturedTagSuggestions().single()
            assertThat(name).isEqualTo("Café")
            val created = addFeaturedTag(name)
            assertThat(created).isEqualTo(FeaturedTag("87", name))
            assertThat(getFeaturedTags()).isEqualTo(listOf(created))
            removeFeaturedTag(created.id)
            assertThat(getFeaturedTags()).isEqualTo(emptyList<FeaturedTag>())
        }
        assertThat(calls).isEqualTo(
            listOf(
                "GET /api/v1/featured_tags/suggestions Bearer token []",
                "POST /api/v1/featured_tags Bearer token [name=Caf%C3%A9]",
                "GET /api/v1/featured_tags Bearer token []",
                "DELETE /api/v1/featured_tags/87 Bearer token []",
                "GET /api/v1/featured_tags Bearer token []",
            )
        )
    }

    @Test
    fun failedFeatureAndRemovalPreserveServerCodes() = runTest {
        requests(UNPROCESSABLE to "{}", HTTP_NOT_FOUND to "{}") {
            val invalid = assertFailsWith<TackleException.RemoteServerException> { addFeaturedTag("123") }
            assertThat(invalid.code).isEqualTo(UNPROCESSABLE)
            val missing = assertFailsWith<TackleException.RemoteServerException> { removeFeaturedTag("009") }
            assertThat(missing.code).isEqualTo(HTTP_NOT_FOUND)
        }
    }

    @Test
    fun accountResolutionAndPagingUseTheCapturedSession() = runTest {
        val calls = requests(HTTP_NOT_FOUND to "{}", HTTP_OK to "{}", HTTP_OK to "[]") {
            assertFailsWith<TackleException.RemoteServerException> { lookupAccount("tackle") }
            search(SearchRequestBundle(query = "tackle", type = "accounts", resolve = false))
            getEndorsements("007")
        }
        assertThat(calls).isEqualTo(
            listOf(
                "GET /api/v1/accounts/lookup?acct=tackle Bearer token []",
                "GET /api/v2/search?q=tackle&type=accounts&resolve=false Bearer token []",
                "GET /api/v1/endorsements?max_id=007 Bearer token []",
            )
        )
    }

    @Test
    fun mismatchedReceiptsAndPartialReadsAreNotProofOfSuccess() = runTest {
        requests(
            HTTP_OK to """{"id":"004","endorsed":true}""",
            HTTP_OK to """{"id":"87","name":"Other"}""",
            HTTP_ACCEPTED to enabled.second,
            HTTP_ACCEPTED to """{"id":"87","name":"Café"}""",
            HTTP_ACCEPTED to "{}",
            HTTP_OK to """[{"id":"","name":"Café"}]""",
            HTTP_PARTIAL to "[]",
            HTTP_PARTIAL to "[]",
        ) {
            assertFailsWith<TackleException.SerializationException> { setEndorsed("003", true) }
            assertFailsWith<TackleException.SerializationException> { addFeaturedTag("Café") }
            assertFailsWith<TackleException.SerializationException> { setEndorsed("003", true) }
            assertFailsWith<TackleException.SerializationException> { addFeaturedTag("Café") }
            assertFailsWith<TackleException.SerializationException> { removeFeaturedTag("87") }
            assertFailsWith<TackleException.SerializationException> { getFeaturedTags() }
            assertFailsWith<TackleException.SerializationException> { getFeaturedTags() }
            assertFailsWith<TackleException.SerializationException> { getEndorsements() }
        }
    }

    @Test
    fun invalidContinuationDoesNotConfirmAbsence() = runTest {
        requests(HTTP_OK to "[]", link = """<https://example.org/api/v1/endorsements?max_id=>; rel="next"""") {
            assertFailsWith<TackleException.SerializationException> { getEndorsements() }
        }
    }

    private suspend fun requests(
        vararg responses: Pair<Int, String>,
        link: String? = null,
        block: suspend TackleAuthorizedApi.() -> Unit,
    ): List<String> {
        val queue = ConcurrentLinkedQueue(responses.toList())
        val calls = ConcurrentLinkedQueue<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val auth = exchange.requestHeaders.getFirst("Authorization")
            val body = exchange.requestBody.use { it.readBytes().decodeToString() }
            calls.add("${exchange.requestMethod} ${exchange.requestURI} $auth [$body]")
            val (status, response) = queue.poll() ?: (HTTP_BAD_METHOD to "{}")
            val bytes = response.encodeToByteArray()
            link?.let { exchange.responseHeaders.set("Link", it) }
            exchange.responseHeaders.set("Content-Type", "application/json")
            exchange.sendResponseHeaders(status, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            val api = TackleAuthorizedApi({ error("Replacement origin") }, { error("Replacement token") })
            val host = "http://127.0.0.1:${server.address.port}"
            var current = true
            withContext(PostRequest("profile", host, "token") { current }) {
                api.block()
                current = false
                assertFailsWith<IllegalStateException> { api.removeFeaturedTag("87") }
                assertFailsWith<IllegalStateException> { api.setEndorsed("003", false) }
            }
            assertThat(calls.size).isEqualTo(responses.size)
            return calls.toList()
        } finally {
            server.stop(0)
        }
    }

    private companion object {
        const val UNPROCESSABLE = 422
    }
}
