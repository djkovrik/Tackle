package com.sedsoftware.tackle

import io.ktor.http.decodeURLQueryComponent
import org.publicvalue.multiplatform.oidc.OpenIdConnectException.AuthenticationFailure
import org.publicvalue.multiplatform.oidc.flows.AuthCodeResponse
import org.publicvalue.multiplatform.oidc.flows.AuthCodeResult
import org.publicvalue.multiplatform.oidc.types.AuthCodeRequest

// ActivityResult and ASWebAuthenticationSession have no second callback after a bad redirect.
internal fun AuthCodeRequest.singleBrowserResult(uri: String?): AuthCodeResponse =
    uri?.let(::browserCallback) ?: Result.failure(AuthenticationFailure("Invalid browser response"))

// All registered redirects have a fixed target without a query or fragment.
// Check the original target and state before interpreting even an access denial.
internal fun AuthCodeRequest.browserCallback(uri: String): AuthCodeResponse? {
    if ('#' in uri || uri.substringBefore('?') != config.redirectUri || state.isBlank()) return null
    val query = uri.substringAfter('?', "")
    val params = runCatching {
        query.split('&').groupBy(
            keySelector = { it.substringBefore('=').decodeURLQueryComponent() },
            valueTransform = { it.substringAfter('=', "").decodeURLQueryComponent(plusIsSpace = true) },
        )
    }.getOrNull() ?: return null
    if (params["state"]?.singleOrNull() != state) return null
    val errors = params["error"]
    val codes = params["code"]
    return when {
        codes == null && errors == listOf("access_denied") -> Result.failure(AuthenticationFailure("access_denied"))
        errors != null -> Result.failure(AuthenticationFailure("Authorization failed"))
        else -> {
            val code = codes?.singleOrNull()?.takeIf { it.isNotBlank() } ?: return null
            Result.success(AuthCodeResult(code, state))
        }
    }
}
