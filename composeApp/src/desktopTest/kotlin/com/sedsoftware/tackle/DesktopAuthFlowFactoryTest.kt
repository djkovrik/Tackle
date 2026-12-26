package com.sedsoftware.tackle

import io.ktor.http.Url
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.publicvalue.multiplatform.oidc.OpenIdConnectClient
import org.publicvalue.multiplatform.oidc.OpenIdConnectException.AuthenticationFailure
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.URI
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class DesktopAuthFlowFactoryTest {
    @Test
    fun cancellationReleasesLoopbackPortForNextAttempt() = runBlocking {
        val port = ServerSocket(0).use { it.localPort }
        val redirect = "http://127.0.0.1:$port/redirect"
        val client = OpenIdConnectClient {
            endpoints {
                authorizationEndpoint = "https://example.org/oauth/authorize"
                tokenEndpoint = "https://example.org/oauth/token"
            }
            clientId = "id"
            redirectUri = redirect
            scope = "read"
        }
        val request = client.createAuthorizationCodeRequest()
        val opened = CompletableDeferred<Unit>()
        val pending = launch {
            DesktopAuthFlowFactory { opened.complete(Unit) }.createAuthFlow(client).getAuthorizationCode(request)
        }
        opened.await()
        pending.cancelAndJoin()

        fun callback(query: String): Int {
            val connection = URI.create("$redirect?$query").toURL().openConnection() as HttpURLConnection
            return try {
                connection.responseCode
            } finally {
                connection.disconnect()
            }
        }

        val retry = client.createAuthorizationCodeRequest()
        assertNotEquals(request.state, retry.state)
        val denied = DesktopAuthFlowFactory { url: Url ->
            assertEquals(retry.url, url)
            assertEquals(400, callback("state=${request.state}&code=stale"))
            assertEquals(400, callback("state=${request.state}&error=access_denied"))
            assertEquals(400, callback("state=other&code=ignored"))
            assertEquals(200, callback("state=${url.parameters["state"]}&error=access_denied"))
        }.createAuthFlow(client).getAuthorizationCode(retry)
        assertEquals(AuthenticationFailure("access_denied"), denied.exceptionOrNull())

        val fresh = client.createAuthorizationCodeRequest()
        val accepted = DesktopAuthFlowFactory {
            assertEquals(fresh.url, it)
            assertEquals(200, callback("state=${fresh.state}&code=ok"))
            assertEquals(400, callback("state=${fresh.state}&code=duplicate"))
        }.createAuthFlow(client).getAuthorizationCode(fresh)
        assertEquals("ok", accepted.getOrThrow().code)
    }

    @Test
    fun mobileRedirectMustMatchTheWholeLocalRequestEvenForErrors() = runBlocking {
        val target = "tackle://sedsoftware.com"
        val client = OpenIdConnectClient {
            endpoints {
                authorizationEndpoint = "https://example.org/oauth/authorize"
                tokenEndpoint = "https://example.org/oauth/token"
            }
            clientId = "id"
            redirectUri = target
            scope = "read"
        }
        val request = client.createAuthorizationCodeRequest()
        val state = request.state
        val query = "state=$state&code=ok"
        for (wrong in listOf("other://sedsoftware.com", "$target:443", "$target/path", "tackle://user@sedsoftware.com")) {
            assertNull(request.browserCallback("$wrong?$query"))
            kotlin.test.assertTrue(request.singleBrowserResult("$wrong?$query").isFailure)
            kotlin.test.assertTrue(request.singleBrowserResult(null).isFailure)
            assertNull(request.browserCallback("$wrong?state=$state&error=access_denied"))
        }
        assertNull(request.browserCallback("$target?$query#fragment"))
        assertNull(request.browserCallback("$target?$query&state=stale"))
        assertNull(request.browserCallback("$target?$query&state"))
        assertNull(request.browserCallback("$target?STATE=$state&code=ignored"))
        assertNull(request.browserCallback("$target?$query&code=duplicate"))
        assertNull(request.browserCallback("$target?state=other&error=access_denied"))
        assertNull(request.browserCallback("$target?code=missing-state"))
        assertEquals("ok", request.browserCallback("$target?$query")?.getOrThrow()?.code)
        assertEquals("ok", request.singleBrowserResult("$target?$query").getOrThrow().code)
        val retry = client.createAuthorizationCodeRequest()
        kotlin.test.assertTrue(retry.singleBrowserResult("$target?$query").isFailure)
        val fresh = client.createAuthorizationCodeRequest()
        assertEquals("fresh", fresh.singleBrowserResult("$target?state=${fresh.state}&code=fresh").getOrThrow().code)
        val denial = request.browserCallback("$target?state=$state&error=access_denied")
        assertEquals(AuthenticationFailure("access_denied"), denial?.exceptionOrNull())
    }
}
