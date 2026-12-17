package com.sedsoftware.tackle.network.internal

import assertk.assertThat
import assertk.assertions.isEqualTo
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.SearchRequestBundle
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.net.InetSocketAddress
import java.net.HttpURLConnection.HTTP_OK
import java.net.HttpURLConnection.HTTP_UNAUTHORIZED
import java.net.URLDecoder
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.test.Test
import kotlin.test.assertFailsWith

class SearchApiTest {

    @Test
    fun searchShouldOmitTypeForAllResultsAndPageOneCategoryAtATime() = runTest {
        val url = "https://remote.example/@jo/123?x=a+b&y=2#post"
        val collectionUrl = "https://remote.example/collections/123"
        val detail = File("src/commonTest/resources/responses/api_v1_collection.json").readText()
        val collection = Json.parseToJsonElement(detail).jsonObject.getValue("collection")
        val requests = ConcurrentLinkedQueue<Map<String, String>>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/api/v2/search") { exchange ->
            val params = exchange.requestURI.rawQuery.split('&').associate {
                it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), "UTF-8")
            }
            requests.add(params)
            val body = if (params["q"] == collectionUrl) {
                """{"accounts":[],"statuses":[],"hashtags":[],"collections":[$collection]}""".encodeToByteArray()
            } else {
                File("src/commonTest/resources/responses/api_v2_search_statuses.json").readBytes()
            }
            exchange.responseHeaders.set("Content-Type", "application/json")
            exchange.sendResponseHeaders(HTTP_OK, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }
        server.start()
        try {
            val api = TackleAuthorizedApi({ "http://127.0.0.1:${server.address.port}" }, { "token" })
            val result = api.search(SearchRequestBundle(query = url, resolve = true))
            assertThat(result.statuses.isNotEmpty()).isEqualTo(true)
            assertThat(result.collections.isEmpty()).isEqualTo(true)
            val resolved = api.search(SearchRequestBundle(query = collectionUrl, resolve = true))
            assertThat(resolved.collections.single().id).isEqualTo("007")
            assertThat(resolved.collections.single().name).isEqualTo("Artists")
            api.search(SearchRequestBundle(query = "cats", type = "statuses", limit = 20, offset = 20))
            assertThat(requests.toList()).isEqualTo(
                listOf(
                    mapOf("q" to url, "resolve" to "true"),
                    mapOf("q" to collectionUrl, "resolve" to "true"),
                    mapOf("q" to "cats", "type" to "statuses", "limit" to "20", "offset" to "20"),
                )
            )
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun searchShouldSendAccountCursorsAndPreserveTheRequestedPageOnRetry() = runTest {
        val fixture = File("src/commonTest/resources/responses/api_v2_search_accounts.json").readText()
        val accounts = Json.parseToJsonElement(fixture).jsonObject.getValue("accounts").jsonArray
        fun page(index: Int) = """{"accounts":[${accounts[index]}],"statuses":[],"hashtags":[]}"""

        val responses = ConcurrentLinkedQueue(
            listOf(
                HTTP_OK to page(1),
                HTTP_UNAUTHORIZED to """{"error":"Unauthorized"}""",
                HTTP_OK to page(0),
                HTTP_OK to page(1),
                HTTP_OK to page(0),
            )
        )
        val requests = ConcurrentLinkedQueue<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val auth = exchange.requestHeaders.getFirst("Authorization")
            requests.add("${exchange.requestMethod} ${exchange.requestURI.path} $auth ${exchange.requestURI.query.split('&').sorted()}")
            val (status, body) = responses.remove()
            val bytes = body.encodeToByteArray()
            exchange.responseHeaders.set("Content-Type", "application/json")
            exchange.sendResponseHeaders(status, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            val api = TackleAuthorizedApi({ "http://127.0.0.1:${server.address.port}" }, { "token" })
            val query = SearchRequestBundle(query = "test", type = "accounts", limit = 1)
            val first = api.search(query).accounts.single()
            val next = query.copy(maxId = first.id)
            val error = assertFailsWith<TackleException.RemoteServerException> { api.search(next) }
            assertThat(error.code).isEqualTo(HTTP_UNAUTHORIZED)
            val second = api.search(next).accounts.single()
            val newer = api.search(query.copy(minId = second.id)).accounts.single()

            val remote = api.search(SearchRequestBundle(query = "jo@remote.example", type = "accounts", resolve = true))
            assertThat(remote.accounts.single().id).isEqualTo(second.id)
            assertThat(first.id).isEqualTo("109740005384377857")
            assertThat(second.id).isEqualTo("109360379831758566")
            assertThat(newer.id).isEqualTo(first.id)
            val prefix = "GET /api/v2/search Bearer token"
            assertThat(requests.toList()).isEqualTo(
                listOf(
                    "$prefix [limit=1, q=test, type=accounts]",
                    "$prefix [limit=1, max_id=${first.id}, q=test, type=accounts]",
                    "$prefix [limit=1, max_id=${first.id}, q=test, type=accounts]",
                    "$prefix [limit=1, min_id=${second.id}, q=test, type=accounts]",
                    "$prefix [q=jo@remote.example, resolve=true, type=accounts]",
                )
            )
        } finally {
            server.stop(0)
        }
    }
}
