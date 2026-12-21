package com.sedsoftware.tackle

import io.ktor.http.Url
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.publicvalue.multiplatform.oidc.OpenIdConnectClient
import org.publicvalue.multiplatform.oidc.OpenIdConnectException.AuthenticationFailure
import org.publicvalue.multiplatform.oidc.appsupport.CodeAuthFlowFactory
import org.publicvalue.multiplatform.oidc.flows.AuthCodeResponse
import org.publicvalue.multiplatform.oidc.flows.AuthCodeResult
import org.publicvalue.multiplatform.oidc.flows.CodeAuthFlow
import org.publicvalue.multiplatform.oidc.types.AuthCodeRequest
import platform.AuthenticationServices.ASPresentationAnchor
import platform.AuthenticationServices.ASWebAuthenticationPresentationContextProvidingProtocol
import platform.AuthenticationServices.ASWebAuthenticationSession
import platform.AuthenticationServices.ASWebAuthenticationSessionCompletionHandler
import platform.Foundation.NSError
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import kotlin.coroutines.resume

// OIDC 0.12.1 drops the redirect's error parameter and only forwards a localized NSError message.
internal object IosAuthFlowFactory : CodeAuthFlowFactory {
    private val presentationContext = PresentationContext()

    override fun createAuthFlow(client: OpenIdConnectClient): CodeAuthFlow = object : CodeAuthFlow(client) {
        override suspend fun getAuthorizationCode(request: AuthCodeRequest): AuthCodeResponse = withContext(Dispatchers.Main) {
            val redirect = Url(requireNotNull(request.config.redirectUri))
            val url = requireNotNull(NSURL.URLWithString(request.url.toString()))
            suspendCancellableCoroutine { continuation ->
                val session = ASWebAuthenticationSession(
                    uRL = url,
                    callbackURLScheme = redirect.protocol.name,
                    completionHandler = object : ASWebAuthenticationSessionCompletionHandler {
                        override fun invoke(p1: NSURL?, p2: NSError?) {
                            if (continuation.isActive) continuation.resume(parseCallback(p1, p2, redirect, request.state))
                        }
                    }
                )
                session.presentationContextProvider = presentationContext
                continuation.invokeOnCancellation { dispatch_async(dispatch_get_main_queue()) { session.cancel() } }
                if (!session.start() && continuation.isActive) {
                    continuation.resume(Result.failure(AuthenticationFailure("Cannot start browser session")))
                }
            }
        }
    }

    private fun parseCallback(url: NSURL?, error: NSError?, redirect: Url, state: String): AuthCodeResponse {
        if (url == null) {
            val reason = if (error?.code == CANCELED_LOGIN) "access_denied" else "Browser session failed"
            return Result.failure(AuthenticationFailure(reason))
        }
        val callback = Url(url.toString())
        val params = callback.parameters
        if (callback.host != redirect.host || params["state"] != state) {
            return Result.failure(AuthenticationFailure("Invalid redirect"))
        }
        params["error"]?.let { return Result.failure(AuthenticationFailure(it)) }
        return Result.success(AuthCodeResult(params["code"], state))
    }

    private const val CANCELED_LOGIN = 1L // ASWebAuthenticationSessionError.Code.canceledLogin
}

private class PresentationContext : NSObject(), ASWebAuthenticationPresentationContextProvidingProtocol {
    override fun presentationAnchorForWebAuthenticationSession(session: ASWebAuthenticationSession): ASPresentationAnchor =
        UIApplication.sharedApplication.keyWindow ?: ASPresentationAnchor()
}
