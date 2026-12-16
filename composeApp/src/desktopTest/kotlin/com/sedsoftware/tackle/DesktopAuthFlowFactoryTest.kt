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

        val denied = DesktopAuthFlowFactory { url: Url ->
            assertEquals(400, callback("state=other&code=ignored"))
            assertEquals(200, callback("state=${url.parameters["state"]}&error=access_denied"))
        }.createAuthFlow(client).getAuthorizationCode(request)
        assertEquals(AuthenticationFailure("access_denied"), denied.exceptionOrNull())

        val accepted = DesktopAuthFlowFactory {
            assertEquals(200, callback("state=${request.state}&code=ok"))
        }.createAuthFlow(client).getAuthorizationCode(request)
        assertEquals("ok", accepted.getOrThrow().code)
    }
}
