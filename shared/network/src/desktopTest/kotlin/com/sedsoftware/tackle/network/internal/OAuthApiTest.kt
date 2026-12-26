package com.sedsoftware.tackle.network.internal

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.OAuthRegistration
import com.sun.net.httpserver.HttpServer
import io.ktor.http.Url
import io.ktor.http.parseQueryString
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.publicvalue.multiplatform.oidc.OpenIdConnectClient
import org.publicvalue.multiplatform.oidc.OpenIdConnectException.AuthenticationFailure
import org.publicvalue.multiplatform.oidc.appsupport.CodeAuthFlowFactory
import org.publicvalue.multiplatform.oidc.flows.AuthCodeResponse
import org.publicvalue.multiplatform.oidc.flows.AuthCodeResult
import org.publicvalue.multiplatform.oidc.flows.CodeAuthFlow
import org.publicvalue.multiplatform.oidc.types.AuthCodeRequest
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import java.net.HttpURLConnection.HTTP_OK
import java.net.HttpURLConnection.HTTP_UNAVAILABLE
import java.net.InetSocketAddress
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.test.Test
import kotlin.test.assertFailsWith

class OAuthApiTest {

    @Test
    fun retryShouldDiscoverS256AndExchangeTheMatchingVerifier() = runTest {
        Fixture().use { fixture ->
            val error = assertFailsWith<TackleException.RemoteServerException> {
                fixture.login(HTTP_UNAVAILABLE, """{"error":"Unavailable"}""")
            }
            assertThat(error.code).isEqualTo(HTTP_UNAVAILABLE)
            assertThat(fixture.authorizations.size).isEqualTo(0)
            val metadata = """{"code_challenge_methods_supported":["plain","S256"],"token_endpoint":"ignored"}"""
            fixture.login(HTTP_OK, metadata)
            val url = fixture.authorizations.single()
            assertThat(url.parameters["force_login"]).isEqualTo("true")
            assertThat(url.toString().substringBefore('?')).isEqualTo("${fixture.domain}/oauth/authorize")
            assertThat(url.parameters["code_challenge_method"]).isEqualTo("S256")
            val verifier = requireNotNull(parseQueryString(fixture.tokenRequests.single())["code_verifier"])
            val digest = MessageDigest.getInstance("SHA-256").digest(verifier.encodeToByteArray())
            assertThat(url.parameters["code_challenge"]).isEqualTo(Base64.getUrlEncoder().withoutPadding().encodeToString(digest))
        }
    }

    @Test
    fun registrationShouldSendAnOptionalInviteOnlyDuringSignUp() = runTest {
        Fixture().use { fixture ->
            fixture.login(HTTP_OK, "{}", registration = OAuthRegistration("abc123"))
            fixture.login(HTTP_OK, "{}", registration = OAuthRegistration())
            fixture.login(HTTP_OK, "{}")
            val (invited, open, login) = fixture.authorizations
            assertThat(fixture.authorizations.map { it.parameters["state"] }.distinct().size).isEqualTo(fixture.authorizations.size)
            fixture.tokenRequests.forEach { assertThat(parseQueryString(it)["client_secret"]).isEqualTo("secret") }
            assertThat(invited.parameters["prompt"]).isEqualTo("create")
            assertThat(invited.parameters["invite_code"]).isEqualTo("abc123")
            assertThat(invited.parameters["force_login"]).isNull()
            assertThat(open.parameters["prompt"]).isEqualTo("create")
            assertThat(open.parameters["invite_code"]).isNull()
            assertThat(open.parameters["force_login"]).isNull()
            assertThat(login.parameters["prompt"]).isNull()
            assertThat(login.parameters["invite_code"]).isNull()
            assertThat(login.parameters["force_login"]).isEqualTo("true")
            assertThat(fixture.tokenRequests.size).isEqualTo(fixture.authorizations.size)
        }
    }

    @Test
    fun legacyOrUnsupportedServersShouldOmitPkce() = runTest {
        Fixture().use { fixture ->
            val responses = listOf(
                HTTP_NOT_FOUND to "Not found",
                HTTP_OK to "{}",
                HTTP_OK to """{"code_challenge_methods_supported":["plain"]}""",
            )
            responses.forEach { (status, body) -> fixture.login(status, body) }
            assertThat(fixture.authorizations.size).isEqualTo(responses.size)
            fixture.authorizations.forEach { url ->
                assertThat(url.parameters["force_login"]).isEqualTo("true")
                assertThat(url.parameters["code_challenge_method"]).isNull()
                assertThat(url.parameters["code_challenge"]).isNull()
            }
            assertThat(fixture.tokenRequests.size).isEqualTo(responses.size)
            fixture.tokenRequests.forEach { assertThat(parseQueryString(it)["code_verifier"]).isNull() }
        }
    }

    @Test
    fun userDenialAndCustomTabDismissalShouldSkipTokenExchangeAndAllowRetry() = runTest {
        Fixture().use { fixture ->
            fixture.failure = AuthenticationFailure("access_denied")
            fixture.login(HTTP_OK, "{}", expected = "")
            fixture.failure = AuthenticationFailure("CustomTab result not ok (was 0) or no Uri in callback from browser (was null).")
            fixture.login(HTTP_OK, "{}", expected = "")
            fixture.failure = AuthenticationFailure("invalid_scope")
            assertFailsWith<AuthenticationFailure> { fixture.login(HTTP_OK, "{}") }
            fixture.failure = CancellationException("Stopped")
            assertFailsWith<CancellationException> { fixture.login(HTTP_OK, "{}") }
            assertThat(fixture.tokenRequests.size).isEqualTo(0)
            fixture.failure = null
            fixture.login(HTTP_OK, "{}")
            assertThat(fixture.tokenRequests.size).isEqualTo(1)
        }
    }

    @Test
    fun revocationShouldUseCapturedInstanceAndFormCredentialsWithoutBearer() = runTest {
        Fixture().use { fixture ->
            val api = TackleOAuthApi(fixture) { error("Session already cleared") }
            api.revokeToken(fixture.domain, "id+", "secret&", "token=")
            val request = fixture.revocations.single()
            assertThat(request.first).isEqualTo("POST /oauth/revoke null application/x-www-form-urlencoded")
            val params = parseQueryString(request.second)
            assertThat(params["client_id"]).isEqualTo("id+")
            assertThat(params["client_secret"]).isEqualTo("secret&")
            assertThat(params["token"]).isEqualTo("token=")
            val failure = assertFailsWith<TackleException.RemoteServerException> {
                api.revokeToken(fixture.domain, "id", "secret", "token")
            }
            assertThat(failure.code).isEqualTo(HTTP_UNAVAILABLE)
        }
    }

    private class Fixture : CodeAuthFlowFactory, AutoCloseable {
        private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val domain = "http://127.0.0.1:${server.address.port}"
        private val api = TackleOAuthApi(this) { domain }
        private val responses = ConcurrentLinkedQueue<Pair<Int, String>>()
        private val discoveryRequests = ConcurrentLinkedQueue<String>()
        val authorizations = mutableListOf<Url>()
        val tokenRequests = ConcurrentLinkedQueue<String>()
        val revocations = ConcurrentLinkedQueue<Pair<String, String>>()
        var failure: Exception? = null

        init {
            server.createContext("/oauth/revoke") { exchange ->
                val auth = exchange.requestHeaders.getFirst("Authorization")
                val type = exchange.requestHeaders.getFirst("Content-Type").substringBefore(';')
                val request = "${exchange.requestMethod} ${exchange.requestURI} $auth $type"
                revocations.add(request to exchange.requestBody.bufferedReader().use { it.readText() })
                exchange.sendResponseHeaders(if (revocations.size == 1) HTTP_OK else HTTP_UNAVAILABLE, -1)
                exchange.close()
            }
            server.createContext("/") { exchange ->
                val (status, body) = if (exchange.requestMethod == "POST" && exchange.requestURI.toString() == "/oauth/token") {
                    tokenRequests.add(exchange.requestBody.bufferedReader().use { it.readText() })
                    HTTP_OK to """{"access_token":"token","token_type":"Bearer"}"""
                } else {
                    val auth = exchange.requestHeaders.getFirst("Authorization")
                    discoveryRequests.add("${exchange.requestMethod} ${exchange.requestURI} $auth")
                    responses.remove()
                }
                val bytes = body.encodeToByteArray()
                exchange.responseHeaders.set("Content-Type", "application/json")
                exchange.sendResponseHeaders(status, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
            }
            server.start()
        }

        suspend fun login(status: Int, body: String, expected: String = "token", registration: OAuthRegistration? = null) {
            responses.add(status to body)
            try {
                assertThat(api.startAuthFlow("id", "secret", "tackle://callback", "read", registration)).isEqualTo(expected)
            } finally {
                assertThat(discoveryRequests.poll()).isEqualTo("GET /.well-known/oauth-authorization-server null")
            }
        }

        override fun createAuthFlow(client: OpenIdConnectClient): CodeAuthFlow = object : CodeAuthFlow(client) {
            override suspend fun getAuthorizationCode(request: AuthCodeRequest): AuthCodeResponse {
                assertThat(request.url.parameters["client_secret"]).isNull()
                assertThat(request.url.parameters["redirect_uri"]).isEqualTo("tackle://callback")
                assertThat(request.url.parameters["state"]).isEqualTo(request.state)
                authorizations.add(request.url)
                failure?.let { return Result.failure(it) }
                return Result.success(AuthCodeResult("code", request.state))
            }
        }

        override fun close() = server.stop(0)
    }
}
