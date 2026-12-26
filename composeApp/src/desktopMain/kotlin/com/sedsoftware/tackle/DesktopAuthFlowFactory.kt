package com.sedsoftware.tackle

import com.sun.net.httpserver.HttpServer
import io.ktor.http.Url
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ensureActive
import org.publicvalue.multiplatform.oidc.OpenIdConnectClient
import org.publicvalue.multiplatform.oidc.appsupport.CodeAuthFlowFactory
import org.publicvalue.multiplatform.oidc.flows.AuthCodeResponse
import org.publicvalue.multiplatform.oidc.flows.CodeAuthFlow
import org.publicvalue.multiplatform.oidc.types.AuthCodeRequest
import java.awt.Desktop
import java.net.URI
import java.net.InetSocketAddress
import kotlin.coroutines.coroutineContext

// OIDC 0.12.1's JVM listener blocks until a redirect, even after cancellation.
internal class DesktopAuthFlowFactory(
    private val openBrowser: (Url) -> Unit = { Desktop.getDesktop().browse(URI.create(it.toString())) },
) : CodeAuthFlowFactory {
    override fun createAuthFlow(client: OpenIdConnectClient): CodeAuthFlow = object : CodeAuthFlow(client) {
        override suspend fun getAuthorizationCode(request: AuthCodeRequest): AuthCodeResponse {
            val redirect = Url(requireNotNull(request.config.redirectUri))
            require(redirect.host == "127.0.0.1")
            val response = CompletableDeferred<AuthCodeResponse>()
            val server = HttpServer.create(InetSocketAddress(redirect.host, redirect.port), 0)
            try {
                server.createContext(redirect.encodedPath) { exchange ->
                    exchange.use {
                        val host = it.requestHeaders.getFirst("Host")
                        val result = request.browserCallback("http://$host${it.requestURI}")
                        if (it.requestMethod != "GET" || result == null || response.isCompleted) {
                            it.sendResponseHeaders(400, -1)
                            return@use
                        }
                        val message = "You may close this page and return to Tackle.".encodeToByteArray()
                        try {
                            it.responseHeaders.set("Content-Type", "text/plain; charset=utf-8")
                            it.sendResponseHeaders(200, message.size.toLong())
                            it.responseBody.use { stream -> stream.write(message) }
                        } finally {
                            // Closing the tab cannot invalidate an already received callback.
                            response.complete(result)
                        }
                    }
                }
                server.start()
                coroutineContext.ensureActive()
                openBrowser(request.url)
                return response.await()
            } finally {
                server.stop(0)
            }
        }
    }
}
