package com.sedsoftware.tackle.network.internal

import assertk.assertThat
import assertk.assertions.isEqualTo
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.PostRequest
import com.sedsoftware.tackle.domain.model.AccountReport
import com.sedsoftware.tackle.domain.model.DomainPage
import com.sedsoftware.tackle.domain.model.FilterKeyword
import com.sedsoftware.tackle.domain.model.FilterStatus
import com.sedsoftware.tackle.domain.model.FilterUpdate
import com.sedsoftware.tackle.domain.model.Rule
import com.sedsoftware.tackle.domain.model.SafetyRelationship
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.net.HttpURLConnection.HTTP_ACCEPTED
import java.net.HttpURLConnection.HTTP_BAD_METHOD
import java.net.HttpURLConnection.HTTP_OK
import java.net.HttpURLConnection.HTTP_UNAUTHORIZED
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.test.Test
import kotlin.test.assertFailsWith

class SafetyApiTest {

    @Test
    fun filterReadsAndRemovalUseTheCapturedOriginAndToken() = runTest {
        val group = """{"id":"007","title":"Match","context":["home"],"filter_action":"warn","expires_at":null}"""
        val calls = requests(Reply("[$group]"), Reply(group), Reply(""), scoped = true) {
            val item = getFilters().single()
            assertThat(getFilter(item.id)).isEqualTo(item)
            deleteFilterStatus("003")
        }
        assertThat(calls).isEqualTo(
            listOf(
                "GET /api/v2/filters Bearer captured []",
                "GET /api/v2/filters/007 Bearer captured []",
                "DELETE /api/v2/filters/statuses/003 Bearer captured []",
            )
        )
    }

    @Test
    fun filterGroupPreservesOrClearsExpiryAndSendsRepeatedContexts() = runTest {
        val filter = """{"id":"007","title":"Café","context":["home","public"],"filter_action":"blur","expires_at":null}"""
        val changes = FilterUpdate("Café", listOf(FilterContext.HOME, FilterContext.PUBLIC), FilterAction.BLUR)
        val calls = requests(Reply("[$filter]"), Reply(filter), Reply(filter), Reply(filter), Reply(filter), Reply("")) {
            val item = getFilters().single()
            assertThat(item.context).isEqualTo(changes.context)
            assertThat(item.filterAction).isEqualTo(FilterAction.BLUR)
            assertThat(getFilter(item.id)).isEqualTo(item)
            assertThat(createFilter(changes.copy(expiresIn = HOUR))).isEqualTo(item)
            updateFilter(item.id, changes)
            updateFilter(item.id, changes.copy(expiresIn = 0))
            deleteFilter(item.id)
        }
        val form = "title=Café&context[]=home&context[]=public&filter_action=blur"
        assertThat(calls).isEqualTo(
            listOf(
                "GET /api/v2/filters Bearer token []",
                "GET /api/v2/filters/007 Bearer token []",
                "POST /api/v2/filters Bearer token [$form&expires_in=3600]",
                "PUT /api/v2/filters/007 Bearer token [$form]",
                "PUT /api/v2/filters/007 Bearer token [$form&expires_in=]",
                "DELETE /api/v2/filters/007 Bearer token []",
            )
        )
    }

    @Test
    fun keywordAndPostRemovalUseRuleIdsInsteadOfGroupOrPostIds() = runTest {
        val keyword = """{"id":"22","keyword":"cat","whole_word":true}"""
        val status = """{"id":"33","status_id":"99"}"""
        val filter = """{"id":"11","keywords":[$keyword],"statuses":[$status]}"""
        val calls = requests(Reply(keyword), Reply(keyword), Reply(status), Reply(filter), Reply(""), Reply("{}")) {
            val word = addFilterKeyword("11", "cat", true)
            assertThat(word).isEqualTo(FilterKeyword("22", "cat", true))
            updateFilterKeyword(word.id, "cats", false)
            val added = addFilterStatus("11", "99")
            assertThat(added).isEqualTo(FilterStatus("33", "99"))
            val loaded = getFilter("11")
            assertThat(loaded.statuses.single()).isEqualTo(added)
            assertThat(loaded.keywords.single()).isEqualTo(word)
            deleteFilterKeyword(word.id)
            deleteFilterStatus(added.id)
        }
        assertThat(calls).isEqualTo(
            listOf(
                "POST /api/v2/filters/11/keywords Bearer token [keyword=cat&whole_word=true]",
                "PUT /api/v2/filters/keywords/22 Bearer token [keyword=cats&whole_word=false]",
                "POST /api/v2/filters/11/statuses Bearer token [status_id=99]",
                "GET /api/v2/filters/11 Bearer token []",
                "DELETE /api/v2/filters/keywords/22 Bearer token []",
                "DELETE /api/v2/filters/statuses/33 Bearer token []",
            )
        )
    }

    @Test
    fun moderationUsesRelationshipForRequestedAccountAndCanChangeNotificationChoice() = runTest {
        val off = """{"id":"8","blocking":false,"muting":false,"muting_notifications":false,"domain_blocking":false}"""
        val muted = off.replace("muting\":false", "muting\":true")
        val silent = muted.replace("notifications\":false", "notifications\":true")
        val blocked = off.replace("\"blocking\":false", "\"blocking\":true")
        val calls = requests(
            Reply("[$off]"), Reply(muted), Reply(silent), Reply(off), Reply(blocked), Reply(off), Reply("[$off]"),
        ) {
            val initial = getSafetyRelationship("8")
            assertThat(initial).isEqualTo(SafetyRelationship("8", false, false, false, false))
            assertThat(muteAccount("8", false)).isEqualTo(initial.copy(muting = true))
            assertThat(muteAccount("8", true)).isEqualTo(initial.copy(muting = true, mutingNotifications = true))
            assertThat(unmuteAccount("8")).isEqualTo(initial)
            assertThat(setAccountBlocked("8", true)).isEqualTo(initial.copy(blocking = true))
            assertThat(setAccountBlocked("8", false)).isEqualTo(initial)
            assertFailsWith<TackleException.SerializationException> { getSafetyRelationship("9") }
        }
        assertThat(calls).isEqualTo(
            listOf(
                "GET /api/v1/accounts/relationships?id[]=8 Bearer token []",
                "POST /api/v1/accounts/8/mute Bearer token [notifications=false]",
                "POST /api/v1/accounts/8/mute Bearer token [notifications=true]",
                "POST /api/v1/accounts/8/unmute Bearer token []",
                "POST /api/v1/accounts/8/block Bearer token []",
                "POST /api/v1/accounts/8/unblock Bearer token []",
                "GET /api/v1/accounts/relationships?id[]=9 Bearer token []",
            )
        )
    }

    @Test
    fun incompleteFlagsAndWrongAccountReceiptsNeverImplyAnUnmutedAccount() = runTest {
        val incomplete = """{"id":"008","blocking":false,"muting":true,"domain_blocking":false}"""
        val other = """{"id":"8","blocking":false,"muting":false,"muting_notifications":false,"domain_blocking":false}"""
        val calls = requests(Reply("[]"), Reply("[$incomplete]"), Reply(incomplete), Reply(other)) {
            assertFailsWith<TackleException.SerializationException> { getSafetyRelationship("008") }
            assertFailsWith<TackleException.SerializationException> { getSafetyRelationship("008") }
            assertFailsWith<TackleException.SerializationException> { muteAccount("008", false) }
            assertFailsWith<TackleException.SerializationException> { unmuteAccount("008") }
        }
        assertThat(calls).isEqualTo(
            listOf(
                "GET /api/v1/accounts/relationships?id[]=008 Bearer token []",
                "GET /api/v1/accounts/relationships?id[]=008 Bearer token []",
                "POST /api/v1/accounts/008/mute Bearer token [notifications=false]",
                "POST /api/v1/accounts/008/unmute Bearer token []",
            )
        )
    }

    @Test
    fun moderationUsesCapturedSessionForReadsAndWritesAndRejectsStaleChanges() = runTest {
        val off = """{"id":"008","blocking":false,"muting":false,"muting_notifications":false,"domain_blocking":false}"""
        val silent = """{"id":"008","blocking":false,"muting":true,"muting_notifications":true,"domain_blocking":false}"""
        var current = true
        val calls = requests(
            Reply("[$off]"), Reply(silent), Reply("{}"), Reply("[]"), Reply("[]"), Reply("""["public.example"]"""),
            scoped = true,
            current = { current },
        ) {
            val id = getSafetyRelationship("008").id
            assertThat(muteAccount(id, true)).isEqualTo(SafetyRelationship("008", false, true, true, false))
            setDomainBlocked("public.example", true)
            getMutes(null)
            getBlocks(null)
            assertThat(getDomainBlocks(null).items.single()).isEqualTo("public.example")
            current = false
            assertFailsWith<IllegalStateException> { setAccountBlocked(id, true) }
            assertFailsWith<IllegalStateException> { setDomainBlocked("public.example", false) }
            assertFailsWith<IllegalStateException> { getSafetyRelationship(id) }
        }
        assertThat(calls).isEqualTo(
            listOf(
                "GET /api/v1/accounts/relationships?id[]=008 Bearer captured []",
                "POST /api/v1/accounts/008/mute Bearer captured [notifications=true]",
                "POST /api/v1/domain_blocks Bearer captured [domain=public.example]",
                "GET /api/v1/mutes Bearer captured []",
                "GET /api/v1/blocks Bearer captured []",
                "GET /api/v1/domain_blocks Bearer captured []",
            )
        )
    }

    @Test
    fun incompleteOrAmbiguousModerationPagesNeverProveAbsence() = runTest {
        val blank = Reply("[]", next = "")
        val duplicate = Reply("[]", next = "123&max_id=456")
        val partial = Reply("[]", code = 206)
        val invalid = listOf(blank, duplicate, partial)
        requests(blank, duplicate, partial, blank, duplicate, partial) {
            invalid.forEach { assertFailsWith<TackleException.SerializationException> { getBlocks(null) } }
            invalid.forEach { assertFailsWith<TackleException.SerializationException> { getDomainBlocks(null) } }
        }
    }

    @Test
    fun listsUseLinkCursorsAndDomainReversalCarriesTheSameDomain() = runTest {
        val account = File("src/commonTest/resources/responses/api_v1_accounts_verify_credentials.json").readText()
        val first = Reply("[$account]", next = "009")
        val calls = requests(
            first, Reply("[]"), first, Reply("[]"), Reply("""["remote.test"]""", next = "010"), Reply("[]"), Reply("{}"), Reply(""),
        ) {
            val mutes = getMutes(null)
            assertThat(mutes.items.single().id).isEqualTo("111111111111111")
            getMutes(mutes.nextMaxId)
            val blocks = getBlocks(null)
            assertThat(blocks.items.single().id).isEqualTo(mutes.items.single().id)
            getBlocks(blocks.nextMaxId)
            val domains = getDomainBlocks(null)
            assertThat(domains).isEqualTo(DomainPage(listOf("remote.test"), "010"))
            assertThat(getDomainBlocks(domains.nextMaxId)).isEqualTo(DomainPage(emptyList(), null))
            setDomainBlocked("remote.test", true)
            setDomainBlocked("remote.test", false)
        }
        assertThat(calls).isEqualTo(
            listOf(
                "GET /api/v1/mutes Bearer token []",
                "GET /api/v1/mutes?max_id=009 Bearer token []",
                "GET /api/v1/blocks Bearer token []",
                "GET /api/v1/blocks?max_id=009 Bearer token []",
                "GET /api/v1/domain_blocks Bearer token []",
                "GET /api/v1/domain_blocks?max_id=010 Bearer token []",
                "POST /api/v1/domain_blocks Bearer token [domain=remote.test]",
                "DELETE /api/v1/domain_blocks Bearer token [domain=remote.test]",
            )
        )
    }

    @Test
    fun reportIncludesRulesAndChosenPostsAndDoesNotRetryAuthorizationErrors() = runTest {
        val post = File("src/commonTest/resources/responses/api_v1_statuses_normal.json").readText()
        val row = Json.parseToJsonElement(post).jsonObject.getValue("reblog")
        val id = "110752047556790864"
        val rules = Reply("""[{"id":"42","text":"No spam"}]""")
        val unauthorized = Reply("{}", code = HTTP_UNAUTHORIZED)
        val calls = requests(rules, Reply("[$row]", next = "11"), Reply("""{"id":"7"}"""), unauthorized, unauthorized) {
            val rule = getRules().single()
            assertThat(rule).isEqualTo(Rule("42", "No spam", ""))
            val page = reportStatuses(id, "12")
            assertThat(page.nextMaxId).isEqualTo("11")
            val item = page.items.single()
            assertThat(item.account.id).isEqualTo(id)
            val report = AccountReport(id, "violation", "why", listOf(rule.id, "43"), listOf(item.id, "888"))
            reportAccount(report)
            val error = assertFailsWith<TackleException.RemoteServerException> { reportAccount(report) }
            assertThat(error.code).isEqualTo(HTTP_UNAUTHORIZED)
            assertFailsWith<TackleException.RemoteServerException> { deleteFilter("1") }
        }
        val form = "account_id=$id&category=violation&comment=why&rule_ids[]=42&rule_ids[]=43&status_ids[]=114661290814454127&status_ids[]=888"
        assertThat(calls).isEqualTo(
            listOf(
                "GET /api/v1/instance/rules null []",
                "GET /api/v1/accounts/$id/statuses?exclude_reblogs=true&max_id=12 Bearer token []",
                "POST /api/v1/reports Bearer token [$form]",
                "POST /api/v1/reports Bearer token [$form]",
                "DELETE /api/v2/filters/1 Bearer token []",
            )
        )
    }

    @Test
    fun reportUsesCapturedServerAndOnlySendsSelectedOriginalIdsWithoutForwarding() = runTest {
        val calls = requests(Reply("""{"id":"19"}"""), scoped = true) {
            reportAccount(AccountReport("007", "spam", "", emptyList(), listOf("0040", "40")))
        }
        val body = "account_id=007&category=spam&comment=&status_ids[]=0040&status_ids[]=40"
        assertThat(calls).isEqualTo(listOf("POST /api/v1/reports Bearer captured [$body]"))
    }

    @Test
    fun reportNeedsACompletedResponseAndAnOpaqueId() = runTest {
        val report = AccountReport("007", "spam", "", emptyList(), emptyList())
        requests(
            Reply(""), Reply("{}"), Reply("{"), Reply("""{"id":" "}"""),
            Reply("""{"id":"007"}""", code = HTTP_ACCEPTED),
            Reply("""{"id":"A-007","action_taken":false}"""),
        ) {
            repeat(UNCONFIRMED_RESPONSES) {
                assertFailsWith<TackleException.SerializationException> { reportAccount(report) }
            }
            reportAccount(report)
        }
    }

    private data class Reply(val body: String, val next: String? = null, val code: Int = HTTP_OK)

    private suspend fun requests(
        vararg replies: Reply,
        scoped: Boolean = false,
        current: () -> Boolean = { true },
        block: suspend TackleAuthorizedApi.() -> Unit,
    ): List<String> {
        val queue = ConcurrentLinkedQueue(replies.toList())
        val calls = ConcurrentLinkedQueue<String>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val auth = exchange.requestHeaders.getFirst("Authorization")
            val body = exchange.requestBody.use { it.readBytes().decodeToString() }
            val request = URLDecoder.decode("${exchange.requestURI}", "UTF-8")
            calls.add("${exchange.requestMethod} $request $auth [${URLDecoder.decode(body, "UTF-8")}]")
            val reply = queue.poll() ?: Reply("{}", code = HTTP_BAD_METHOD)
            val bytes = reply.body.encodeToByteArray()
            exchange.responseHeaders.set("Content-Type", "application/json")
            reply.next?.let { exchange.responseHeaders.set("Link", """<https://example.org/?max_id=$it>; rel="next"""") }
            exchange.sendResponseHeaders(reply.code, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            val host = "http://127.0.0.1:${server.address.port}"
            if (scoped) {
                withContext(PostRequest("safety", host, "captured", current)) {
                    TackleAuthorizedApi({ error("Late host lookup") }, { error("Late token lookup") }).block()
                }
            } else {
                TackleAuthorizedApi({ host }, { "token" }).block()
            }
            assertThat(calls.size).isEqualTo(replies.size)
            return calls.toList()
        } finally {
            server.stop(0)
        }
    }

    private companion object {
        const val UNCONFIRMED_RESPONSES = 5
        const val HOUR = 3600
    }
}
