package com.sedsoftware.tackle.domain.api

import com.sedsoftware.tackle.domain.model.OAuthRegistration

interface OAuthApi {

    /**
     * Starts authorization flow using Kotlin Multiplatform OIDC library.
     * Enables PKCE S256 when advertised by GET /.well-known/oauth-authorization-server.
     * https://docs.joinmastodon.org/methods/oauth/#authorize
     *
     * @param id Client id obtained from  createApp call, see [UnauthorizedApi]
     * @param secret Client secret obtained from  createApp call, see [UnauthorizedApi]
     * @param uri Redirect uri
     * @param scopes OAuth scopes
     * @param registration Request sign-up when the server advertises registrations.oauth (Mastodon 5.0+).
     *
     * @return access token, or an empty string when the user declines or closes authorization.
     */
    suspend fun startAuthFlow(id: String, secret: String, uri: String, scopes: String, registration: OAuthRegistration? = null): String

    /**
     * POST /oauth/revoke on the normalized instance URL captured before local sign-out.
     * https://docs.joinmastodon.org/methods/oauth/#revoke
     */
    suspend fun revokeToken(domain: String, id: String, secret: String, token: String)
}
