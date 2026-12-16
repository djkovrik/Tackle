package com.sedsoftware.tackle

import com.sun.net.httpserver.HttpServer
import io.ktor.http.Url
import io.ktor.http.parseQueryString
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ensureActive
import org.publicvalue.multiplatform.oidc.OpenIdConnectClient
import org.publicvalue.multiplatform.oidc.OpenIdConnectException.AuthenticationFailure
import org.publicvalue.multiplatform.oidc.appsupport.CodeAuthFlowFactory
import org.publicvalue.multiplatform.oidc.appsupport.openInBrowser
import org.publicvalue.multiplatform.oidc.flows.AuthCodeResponse
import org.publicvalue.multiplatform.oidc.flows.AuthCodeResult
import org.publicvalue.multiplatform.oidc.flows.CodeAuthFlow
import org.publicvalue.multiplatform.oidc.types.AuthCodeRequest
import java.net.InetSocketAddress
import kotlin.coroutines.coroutineContext

// OIDC 0.12.1's JVM listener blocks until a redirect, even after cancellation.
internal class DesktopAuthFlowFactory(
    private val openBrowser: (Url) -> Unit = { it.openInBrowser() },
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
                        val params = parseQueryString(it.requestURI.rawQuery.orEmpty())
                        if (it.requestMethod != "GET" || it.requestURI.path != redirect.encodedPath || params["state"] != request.state) {
                            it.sendResponseHeaders(400, -1)
                            return@use
                        }
                        val error = params["error"]
                        val result = if (error != null) {
                            Result.failure(AuthenticationFailure(error))
                        } else {
                            Result.success(AuthCodeResult(params["code"], request.state))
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
