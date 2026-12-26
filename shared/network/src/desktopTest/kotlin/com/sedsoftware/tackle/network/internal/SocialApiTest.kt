package com.sedsoftware.tackle.network.internal

import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.FollowOptions
import com.sedsoftware.tackle.domain.model.Relationship
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import java.io.File
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import java.net.HttpURLConnection.HTTP_OK
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.test.Test
import kotlin.test.assertFailsWith

class SocialApiTest {
    private val account = File("src/commonTest/resources/responses/api_v1_accounts_verify_credentials.json").readText()
    private val pending = """{"id":"003","following":false,"requested":true,"followed_by":false,"blocking":false,"languages":null}"""
    private val idle = """{"id":"003","following":false,"requested":false,"followed_by":false,"blocking":false}"""
    private val confirmed = """{"id":"003","following":true,"requested":false,"followed_by":true,"requested_by":false,
        "blocking":false,"showing_reblogs":false,"notifying":true,"languages":["ru","en"],"note":"private"}"""

    @Test
    fun relationshipsKeepOutgoingRequestsSeparateFromFollows() = runTest {
        val list = """[$pending,${confirmed.replace("003", "004")}]"""
        val familiar = """[{"id":"004","accounts":[]},{"id":"003","accounts":[$account]}]"""
        requests(
            Reply("GET accounts/relationships?id[]=003&id[]=004", list),
            Reply("GET accounts/familiar_followers?id[]=003", familiar),
        ) {
            val (first, second) = getRelationships(listOf("003", "004"))
            assertThat(first).isEqualTo(Relationship("003", requested = true, noteProvided = false))
            assertThat(second).isEqualTo(
                Relationship("004", following = true, followedBy = true, requestedBy = false, note = "private",
                    options = FollowOptions(reblogs = false, notify = true, languages = listOf("ru", "en")))
            )
            assertThat(getFamiliarFollowers("003").single().username).isEqualTo("tackle")
        }
    }

    @Test
    fun relationshipsDistinguishBlockingFromBeingBlocked() = runTest {
        val blocked = """{"id":"003","following":false,"requested":false,"followed_by":false,"blocking":true}"""
        val other = """{"id":"004","following":false,"requested":false,"followed_by":false,"blocking":false,"blocked_by":true}"""
        requests(Reply("GET accounts/relationships?id[]=003&id[]=004", "[$blocked,$other]")) {
            val (first, second) = getRelationships(listOf("003", "004"))
            assertThat(first.blocking).isEqualTo(true)
            assertThat(second.blocking).isEqualTo(false)
        }
    }

    @Test
    fun relationshipsRejectMissingBlockingState() = runTest {
        val missing = """{"id":"003","following":false,"requested":false,"followed_by":false}"""
        requests(Reply("GET accounts/relationships?id[]=003", "[$missing]")) {
            assertFailsWith<TackleException.SerializationException> { getRelationships(listOf("003")) }
        }
    }

    @Test
    fun publicLinksUseTheCapturedSessionAndExactLocalAccountId() = runTest {
        requests(
            Reply("GET accounts/familiar_followers?id[]=003", """[{"id":"3","accounts":[$account]}]"""),
            Reply("GET accounts/003/featured_tags", """[{"id":"007","name":"Café","last_status_at":null}]"""),
            scoped = true,
        ) {
            assertThat(getFamiliarFollowers("003")).isEmpty()
            val tag = getAccountFeaturedTags("003").single()
            assertThat(tag.id).isEqualTo("007")
            assertThat(tag.name).isEqualTo("Café")
        }
    }

    @Test
    fun followAndEditAllOptionsIncludingResettingLanguageFilter() = runTest {
        val post = "POST accounts/003/follow"
        requests(
            Reply(post, pending),
            Reply(post, confirmed, body = """{"reblogs":false,"notify":true,"languages":["ru","en"]}"""),
            Reply(post, confirmed.replace("""["ru","en"]""", "null"), body = """{"reblogs":true,"notify":false,"languages":[]}"""),
            Reply("POST accounts/003/unfollow", idle),
        ) {
            assertThat(follow("003").requested).isEqualTo(true)
            val options = FollowOptions(reblogs = false, notify = true, languages = listOf("ru", "en"))
            assertThat(follow("003", options).options).isEqualTo(options)
            assertThat(follow("003", FollowOptions()).options.languages).isEmpty()
            assertThat(unfollow("003")).isEqualTo(Relationship("003", noteProvided = false))
        }
    }

    @Test
    fun clearingUnknownLanguageSendsEmptyArrayAndBothCurrentSwitches() = runTest {
        val original = confirmed.replace("""["ru","en"]""", """["ru","zz"]""")
        val cleared = original.replace("""["ru","zz"]""", "[]").replace("""notifying":true""", """notifying":false""")
        requests(
            Reply("GET accounts/relationships?id[]=003", "[$original]"),
            Reply("POST accounts/003/follow", cleared, body = """{"reblogs":false,"notify":false,"languages":[]}"""),
            scoped = true,
        ) {
            val options = getRelationships(listOf("003")).single().options
            assertThat(options.languages).isEqualTo(listOf("ru", "zz"))
            val reset = options.copy(notify = false, languages = emptyList())
            assertThat(follow("003", reset).options).isEqualTo(reset)
        }
    }

    @Test
    fun noteAndRemoveFollowerUseTheTargetAccount() = runTest {
        requests(
            Reply("POST accounts/003/note", confirmed, body = "comment=private"),
            Reply("POST accounts/003/note", confirmed.replace("private", " a&+\\nb "), body = "comment=+a%26%2B%0Ab+"),
            Reply("POST accounts/003/note", idle, body = "comment="),
            Reply("GET accounts/relationships?id[]=003", "[$idle]"),
            Reply("POST accounts/003/note", confirmed.replace("private", ""), body = "comment="),
            Reply("POST accounts/003/remove_from_followers", idle),
            Reply("POST accounts/003/unfollow", idle.replace("003", "004")),
            scoped = true,
        ) {
            assertThat(setAccountNote("003", "private").note).isEqualTo("private")
            assertThat(setAccountNote("003", " a&+\nb ").note).isEqualTo(" a&+\nb ")
            assertThat(setAccountNote("003", "").noteProvided).isEqualTo(false)
            assertThat(getRelationships(listOf("003")).single().noteProvided).isEqualTo(false)
            val cleared = setAccountNote("003", "")
            assertThat(cleared.noteProvided).isEqualTo(true)
            assertThat(cleared.note).isEqualTo("")
            assertThat(removeFollower("003").followedBy).isEqualTo(false)
            assertFailsWith<TackleException.SerializationException> { unfollow("003") }
        }
    }

    @Test
    fun requestsAndFilteredNotificationsUseIndependentLinkCursors() = runTest {
        val notifications = "GET notifications?types[]=follow_request"
        val mixed = """[{"type":"mention","account":$account},{"type":"follow_request","account":$account}]"""
        requests(
            Reply("GET follow_requests", "[$account]", cursor = "007"),
            Reply("GET follow_requests?max_id=007", "[]"),
            Reply(notifications, mixed, cursor = "009"),
            Reply("$notifications&max_id=009", "[]"),
        ) {
            val requests = getFollowRequests()
            assertThat(requests.items.single().username).isEqualTo("tackle")
            assertThat(getFollowRequests(requests.nextMaxId).nextMaxId).isNull()
            val alerts = getFollowRequestNotifications()
            assertThat(alerts.items.single().username).isEqualTo("tackle")
            assertThat(getFollowRequestNotifications(alerts.nextMaxId).items).isEmpty()
        }
    }

    @Test
    fun decisionsUseAccountIdAndSurfaceExpiredRequests() = runTest {
        requests(
            Reply("POST follow_requests/003/authorize", confirmed),
            Reply("POST follow_requests/003/reject", idle),
            Reply("POST follow_requests/003/reject", "{}", code = HTTP_NOT_FOUND),
        ) {
            assertThat(respondToFollowRequest("003", accept = true).followedBy).isEqualTo(true)
            assertThat(respondToFollowRequest("003", accept = false).followedBy).isEqualTo(false)
            val error = assertFailsWith<TackleException.RemoteServerException> { respondToFollowRequest("003", false) }
            assertThat(error.code).isEqualTo(HTTP_NOT_FOUND)
        }
    }

    private data class Reply(
        val route: String,
        val response: String,
        val body: String = "",
        val cursor: String? = null,
        val code: Int = HTTP_OK,
    )

    private suspend fun requests(vararg replies: Reply, scoped: Boolean = false, block: suspend TackleAuthorizedApi.() -> Unit) {
        val queue = ConcurrentLinkedQueue(replies.toList())
        val calls = ConcurrentLinkedQueue<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val uri = exchange.requestURI
            val path = uri.path.removePrefix("/api/v1/") + uri.query?.let { "?$it" }.orEmpty()
            val auth = exchange.requestHeaders.getFirst("Authorization")
            val body = exchange.requestBody.use { it.readBytes().decodeToString() }
            calls.add("${exchange.requestMethod} $path $auth [$body]")
            val reply = queue.remove()
            reply.cursor?.let { exchange.responseHeaders.set("Link", """<https://example.org/page?max_id=$it>; rel="next"""") }
            exchange.responseHeaders.set("Content-Type", "application/json")
            val bytes = reply.response.encodeToByteArray()
            exchange.sendResponseHeaders(reply.code, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            val host = "http://127.0.0.1:${server.address.port}"
            if (scoped) {
                val api = TackleAuthorizedApi({ error("Mutable host") }, { error("Mutable token") })
                kotlinx.coroutines.withContext(com.sedsoftware.tackle.domain.api.PostRequest("profile", host, "token") { true }) {
                    api.block()
                }
            } else {
                TackleAuthorizedApi({ host }, { "token" }).block()
            }
            assertThat(calls.toList()).isEqualTo(replies.map { "${it.route} Bearer token [${it.body}]" })
        } finally {
            server.stop(0)
        }
    }
}
