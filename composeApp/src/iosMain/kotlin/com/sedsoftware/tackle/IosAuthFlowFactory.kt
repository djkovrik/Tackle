package com.sedsoftware.tackle

import io.ktor.http.Url
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.publicvalue.multiplatform.oidc.OpenIdConnectClient
import org.publicvalue.multiplatform.oidc.OpenIdConnectException.AuthenticationFailure
import org.publicvalue.multiplatform.oidc.appsupport.CodeAuthFlowFactory
import org.publicvalue.multiplatform.oidc.flows.AuthCodeResponse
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
                            if (!continuation.isActive) return
                            val result = if (p1 == null) {
                                val reason = if (p2?.code == CANCELED_LOGIN) "access_denied" else "Browser session failed"
                                Result.failure(AuthenticationFailure(reason))
                            } else {
                                request.singleBrowserResult(p1.absoluteString)
                            }
                            continuation.resume(result)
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

    private const val CANCELED_LOGIN = 1L // ASWebAuthenticationSessionError.Code.canceledLogin
}

private class PresentationContext : NSObject(), ASWebAuthenticationPresentationContextProvidingProtocol {
    override fun presentationAnchorForWebAuthenticationSession(session: ASWebAuthenticationSession): ASPresentationAnchor =
        UIApplication.sharedApplication.keyWindow ?: ASPresentationAnchor()
}
