package com.sedsoftware.tackle.network.internal

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.CollectionDraft
import com.sedsoftware.tackle.domain.model.CollectionItem
import com.sedsoftware.tackle.domain.model.FeatureApproval
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import java.io.File
import java.net.HttpURLConnection.HTTP_BAD_METHOD
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import java.net.HttpURLConnection.HTTP_OK
import java.net.HttpURLConnection.HTTP_UNAUTHORIZED
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.test.Test
import kotlin.test.assertFailsWith

class CollectionsApiTest {
    private val collection = """{"id":"007","account_id":"003","name":"Artists","discoverable":true,"sensitive":false,"items":[]}"""
    private val wrapped = """{"collection":$collection}"""
    private val page = """{"collections":[$collection]}"""

    @Test
    fun pageUsesOnlyIncreasingOffsetFromNextLinkOnConfiguredServer() = runTest {
        val links = """<https://elsewhere.invalid/?offset=0>; rel="prev", <https://elsewhere.invalid/?offset=71>; rel="next""""
        val calls = requests(Reply(page, links), Reply(page, links), Reply(page)) {
            val first = getCollections("003")
            assertThat(first.collections.single().id).isEqualTo("007")
            val second = getCollections("003", requireNotNull(first.nextOffset))
            assertThat(second.nextOffset).isNull()
            assertThat(getInCollections("008").nextOffset).isNull()
        }
        assertThat(calls).isEqualTo(
            listOf(
                "GET /api/v1/accounts/003/collections?offset=0 Bearer token []",
                "GET /api/v1/accounts/003/collections?offset=71 Bearer token []",
                "GET /api/v1/accounts/008/in_collections?offset=0 Bearer token []",
            )
        )
    }

    @Test
    fun readsAccountApprovalAndRejectsDifferentCollectionId() = runTest {
        val detail = File("src/commonTest/resources/responses/api_v1_collection.json").readText()
        val calls = requests(Reply(detail), Reply(detail)) {
            val result = getCollection("007")
            assertThat(result.accounts.last().featureApproval).isEqualTo(FeatureApproval.MANUAL)
            assertFailsWith<TackleException.SerializationException> { getCollection("008") }
        }
        assertThat(calls.first()).isEqualTo("GET /api/v1/collections/007 Bearer token []")
    }

    @Test
    fun byLinkAndSensitiveProfileCarryExactUnicodeMetadata() = runTest {
        val calls = requests(Reply(wrapped), Reply(wrapped)) {
            val draft = CollectionDraft("🚲", "Новое")
            val created = createCollection(draft)
            updateCollection(created.id, draft.copy(discoverable = true, sensitive = true))
        }
        val create = """{"name":"🚲","description":"Новое","discoverable":false,"sensitive":false}"""
        val edit = """{"name":"🚲","description":"Новое","discoverable":true,"sensitive":true}"""
        assertThat(calls).isEqualTo(
            listOf("POST /api/v1/collections Bearer token [$create]", "PATCH /api/v1/collections/007 Bearer token [$edit]")
        )
    }

    @Test
    fun writesOnlyMetadataAndAcceptsEmptyDeleteResponse() = runTest {
        val calls = requests(Reply(wrapped), Reply(wrapped), Reply()) {
            val draft = CollectionDraft("Artists", discoverable = true)
            val created = createCollection(draft)
            assertThat(created.id).isEqualTo("007")
            val updated = updateCollection(created.id, draft.copy(description = "Art", sensitive = true))
            deleteCollection(updated.id)
        }
        val create = """{"name":"Artists","description":"","discoverable":true,"sensitive":false}"""
        val edit = """{"name":"Artists","description":"Art","discoverable":true,"sensitive":true}"""
        assertThat(calls).isEqualTo(
            listOf(
                "POST /api/v1/collections Bearer token [$create]",
                "PATCH /api/v1/collections/007 Bearer token [$edit]",
                "DELETE /api/v1/collections/007 Bearer token []",
            )
        )
    }

    @Test
    fun sendsAccountIdForAddAndItemIdForRemovalOrRevocation() = runTest {
        val item = """{"collection_item":{"id":"014","account_id":"008","state":"pending"}}"""
        val calls = requests(Reply(item), Reply(), Reply()) {
            val added = addCollectionItem("007", "008")
            assertThat(added).isEqualTo(CollectionItem("014", "008", "pending"))
            removeCollectionItem("007", added.id)
            revokeCollectionItem("009", "017")
        }
        assertThat(calls).isEqualTo(
            listOf(
                """POST /api/v1/collections/007/items Bearer token [{"account_id":"008"}]""",
                "DELETE /api/v1/collections/007/items/014 Bearer token []",
                "POST /api/v1/collections/009/items/017/revoke Bearer token []",
            )
        )
    }

    @Test
    fun preservesRemoteErrorsWithoutReplayingMutations() = runTest {
        val forbidden = Reply("""{"error":"Forbidden"}""", status = HTTP_FORBIDDEN)
        requests(forbidden, Reply(status = UNPROCESSABLE), Reply(status = HTTP_UNAUTHORIZED)) {
            val denied = assertFailsWith<TackleException.RemoteServerException> { revokeCollectionItem("009", "017") }
            assertThat(denied.code).isEqualTo(HTTP_FORBIDDEN)
            val invalid = assertFailsWith<TackleException.RemoteServerException> { addCollectionItem("007", "008") }
            assertThat(invalid.code).isEqualTo(UNPROCESSABLE)
            val expired = assertFailsWith<TackleException.RemoteServerException> { getInCollections("008") }
            assertThat(expired.code).isEqualTo(HTTP_UNAUTHORIZED)
        }
    }

    private class Reply(val body: String = "", val link: String? = null, val status: Int = HTTP_OK)

    private suspend fun requests(
        vararg responses: Reply,
        block: suspend TackleCollectionsApi.() -> Unit,
    ): List<String> {
        val queue = ConcurrentLinkedQueue(responses.toList())
        val calls = ConcurrentLinkedQueue<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val auth = exchange.requestHeaders.getFirst("Authorization")
            val body = exchange.requestBody.use { it.readBytes().decodeToString() }
            calls.add("${exchange.requestMethod} ${exchange.requestURI} $auth [$body]")
            val reply = queue.poll() ?: Reply(status = HTTP_BAD_METHOD)
            val bytes = reply.body.encodeToByteArray()
            exchange.responseHeaders.set("Content-Type", "application/json")
            reply.link?.let { exchange.responseHeaders.set("Link", it) }
            exchange.sendResponseHeaders(reply.status, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            TackleCollectionsApi({ "http://127.0.0.1:${server.address.port}" }, { "token" }).block()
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
