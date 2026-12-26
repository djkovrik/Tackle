package com.sedsoftware.tackle.network.internal

import assertk.assertThat
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isNull
import assertk.assertions.isTrue
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.PostRequest
import com.sedsoftware.tackle.domain.model.AnnouncementReaction
import com.sedsoftware.tackle.domain.model.InstanceDocument.EXTENDED_DESCRIPTION
import com.sedsoftware.tackle.domain.model.InstanceDocument.PRIVACY_POLICY
import com.sedsoftware.tackle.domain.model.InstanceDocument.TERMS_OF_SERVICE
import com.sedsoftware.tackle.domain.model.Rule
import com.sun.net.httpserver.HttpServer
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import java.net.HttpURLConnection.HTTP_GONE
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import java.net.HttpURLConnection.HTTP_OK
import java.net.HttpURLConnection.HTTP_UNAUTHORIZED
import java.net.HttpURLConnection.HTTP_UNAVAILABLE
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.test.Test
import kotlin.test.assertFailsWith

class InstanceApiTest {
    private val announcements = "/api/v1/announcements"
    private val instance = "/api/v1/instance"
    private val rateLimited = HttpStatusCode.TooManyRequests.value

    @Test
    fun olderServersHaveRulesWithoutHintsAndCanOmitTerms() = runTest {
        val legacy = """
            {
              "domain":"example.org","title":"Example","version":"4.0.0","source_url":"",
              "description":"Welcome", "rules":[{"id":"01","text":"Be kind"}]
            }
        """.trimIndent()
        val documents = mapOf(
            "GET /api/v2/instance" to Reply(legacy),
            "GET $instance/extended_description" to Reply("""{"content":"<p>More</p>"}"""),
            "GET $instance/privacy_policy" to Reply("""{"content":"<p>Privacy</p>"}"""),
            "GET $instance/terms_of_service" to Reply("Not found", HTTP_NOT_FOUND),
        )
        withServer({ route, _ -> documents.getValue(route) }) { url ->
            val api = client(url)
            val server = api.getServerInfo()
            assertThat(server.description).isEqualTo("Welcome")
            assertThat(server.rules).isEqualTo(listOf(Rule("01", "Be kind", "")))
            assertThat(server.config.termsOfServiceUrl).isEmpty()
            assertThat(api.getInstanceDocument(EXTENDED_DESCRIPTION)).isEqualTo("<p>More</p>")
            assertThat(api.getInstanceDocument(PRIVACY_POLICY)).isEqualTo("<p>Privacy</p>")
            assertThat(api.getInstanceDocument(TERMS_OF_SERVICE)).isNull()
        }
    }

    @Test
    fun onlyMissingDocumentsAreAbsentAndFailuresCanBeRetried() = runTest {
        val replies = ConcurrentLinkedQueue(
            listOf(
                Reply("{}", HTTP_GONE),
                Reply("""{"content":" "}"""),
                Reply("{}", HTTP_UNAUTHORIZED),
                Reply("{}", rateLimited),
                Reply("{}", HTTP_UNAVAILABLE),
                Reply("{}"),
                Reply("""{"content":"<p>Terms</p>","effective_date":"2026-10-01"}"""),
            ),
        )
        withServer({ route, _ -> if (route == "GET $instance/terms_of_service") replies.remove() else Reply("{}", HTTP_NOT_FOUND) }) { url ->
            val api = client(url)
            assertThat(api.getInstanceDocument(TERMS_OF_SERVICE)).isNull()
            assertThat(api.getInstanceDocument(TERMS_OF_SERVICE)).isNull()
            for (status in listOf(HTTP_UNAUTHORIZED, rateLimited, HTTP_UNAVAILABLE)) {
                val error = assertFailsWith<TackleException.RemoteServerException> { api.getInstanceDocument(TERMS_OF_SERVICE) }
                assertThat(error.code).isEqualTo(status)
                if (status == rateLimited) assertThat(error.retryAfter).isEqualTo("30")
            }
            assertFailsWith<TackleException.SerializationException> { api.getInstanceDocument(TERMS_OF_SERVICE) }
            assertThat(api.getInstanceDocument(TERMS_OF_SERVICE)).isEqualTo("<p>Terms</p>")
        }
    }

    @Test
    fun freshClientsSeeServerReadAndOwnReactionsOnly() = runTest {
        val readers = mutableSetOf<String>()
        val reactors = mutableSetOf<String>()
        val reactionPath = "$announcements/0042/reactions/%F0%9F%91%8D"
        fun respond(route: String, user: String): Reply {
            if (route == "GET $announcements") {
                val reactions = if (reactors.isEmpty()) "[]" else """[{"name":"👍","count":${reactors.size},"me":${user in reactors}}]"""
                return Reply("""[{"id":"0042","content":"<p>News</p>","read":${user in readers},"reactions":$reactions}]""")
            }
            val applyWrite: (String) -> Boolean = when (route) {
                "POST $announcements/0042/dismiss" -> readers::add
                "PUT $reactionPath" -> reactors::add
                "DELETE $reactionPath" -> reactors::remove
                else -> return Reply("{}", HTTP_NOT_FOUND)
            }
            return if (user == "B") {
                Reply("""{"error":"Denied"}""", HTTP_FORBIDDEN)
            } else {
                applyWrite(user)
                Reply("{}")
            }
        }
        withServer(::respond) { url ->
            val initial = client(url).getAnnouncements().single()
            assertThat(initial.read).isFalse()
            assertThat(initial.content).isEqualTo("<p>News</p>")
            assertThat(initial.reactionsAllowed).isTrue()
            client(url).dismissAnnouncement(initial.id)
            val reloaded = client(url).getAnnouncements().single()
            assertThat(reloaded).isEqualTo(initial.copy(read = true))
            client(url).addAnnouncementReaction(initial.id, "👍")
            val reacted = client(url).getAnnouncements().single()
            assertThat(reacted.reactions.single()).isEqualTo(AnnouncementReaction("👍", 1, true))

            val other = client(url, "B")
            val before = other.getAnnouncements().single()
            assertThat(before.read).isFalse()
            assertThat(before.reactions.single()).isEqualTo(AnnouncementReaction("👍", 1, false))
            val denied = assertFailsWith<TackleException.RemoteServerException> { other.dismissAnnouncement(initial.id) }
            assertThat(denied.code).isEqualTo(HTTP_FORBIDDEN)
            val addFailure = assertFailsWith<TackleException.RemoteServerException> { other.addAnnouncementReaction(initial.id, "👍") }
            val removeFailure = assertFailsWith<TackleException.RemoteServerException> { other.removeAnnouncementReaction(initial.id, "👍") }
            assertThat(addFailure.code).isEqualTo(HTTP_FORBIDDEN)
            assertThat(removeFailure.code).isEqualTo(HTTP_FORBIDDEN)
            assertThat(client(url, "B").getAnnouncements().single()).isEqualTo(before)
            assertThat(client(url).getAnnouncements().single()).isEqualTo(reacted)

            client(url).removeAnnouncementReaction(initial.id, "👍")
            assertThat(client(url).getAnnouncements().single()).isEqualTo(reloaded)
            assertThat(client(url, "B").getAnnouncements().single()).isEqualTo(initial)
        }
    }

    @Test
    fun opaqueSegmentsAndReactionAvailabilitySurviveMapping() = runTest {
        val routes = ConcurrentLinkedQueue<String>()
        withServer({ route, _ ->
            routes.add(route)
            if (route.startsWith("GET")) Reply("""[{"id":"a/b","content":"News","reactions_allowed":false}]""") else Reply("{}")
        }) { url ->
            val api = client(url)
            val row = api.getAnnouncements().single()
            assertThat(row.reactionsAllowed).isFalse()
            api.addAnnouncementReaction("a/b", "custom_emoji")
            api.removeAnnouncementReaction("a/b", "x/y")
            assertThat(routes.toList()).isEqualTo(
                listOf(
                    "GET $announcements",
                    "PUT $announcements/a%2Fb/reactions/custom_emoji",
                    "DELETE $announcements/a%2Fb/reactions/x%2Fy",
                ),
            )
        }
    }

    @Test
    fun overviewUsesTheCapturedOriginAndTokenTogether() = runTest {
        val requests = ConcurrentLinkedQueue<String>()
        withServer({ route, account ->
            requests.add("$account $route")
            Reply("""{"content":"Policy"}""")
        }) { url ->
            val api = client("$url/replacement", "B")
            withContext(PostRequest("profile", url, "A") { true }) {
                assertThat(api.getInstanceDocument(PRIVACY_POLICY)).isEqualTo("Policy")
            }
            assertThat(requests.toList()).isEqualTo(listOf("A GET $instance/privacy_policy"))
        }
    }

    @Test
    fun announcementReadsAndWritesStayOnTheCapturedOriginWithOpaqueSegments() = runTest {
        val requests = ConcurrentLinkedQueue<String>()
        withServer({ route, account ->
            requests.add("$account $route")
            Reply(if (route.startsWith("GET")) "[]" else "{}")
        }) { url ->
            val api = client("$url/replacement", "B")
            withContext(PostRequest("profile", url, "A") { true }) {
                api.getAnnouncements()
                api.addAnnouncementReaction("00/7", "sea_star")
                api.removeAnnouncementReaction("00/7", "❤️")
                api.dismissAnnouncement("00/7")
            }
            assertThat(requests.toList()).isEqualTo(
                listOf(
                    "A GET $announcements",
                    "A PUT $announcements/00%2F7/reactions/sea_star",
                    "A DELETE $announcements/00%2F7/reactions/%E2%9D%A4%EF%B8%8F",
                    "A POST $announcements/00%2F7/dismiss",
                ),
            )
        }
    }

    private data class Reply(val body: String, val code: Int = HTTP_OK)

    private fun client(url: String, account: String = "A") = TackleAuthorizedApi({ url }, { account })

    private suspend fun withServer(reply: (String, String) -> Reply, block: suspend (String) -> Unit) {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val token = exchange.requestHeaders.getFirst("Authorization")
            val result = when (token) {
                "Bearer A", "Bearer B" -> reply("${exchange.requestMethod} ${exchange.requestURI}", token.removePrefix("Bearer "))
                else -> Reply("{}", HTTP_UNAUTHORIZED)
            }
            if (result.code == rateLimited) exchange.responseHeaders.set("Retry-After", "30")
            exchange.responseHeaders.set("Content-Type", "application/json")
            val bytes = result.body.encodeToByteArray()
            exchange.sendResponseHeaders(result.code, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            block("http://127.0.0.1:${server.address.port}")
        } finally {
            server.stop(0)
        }
    }
}
