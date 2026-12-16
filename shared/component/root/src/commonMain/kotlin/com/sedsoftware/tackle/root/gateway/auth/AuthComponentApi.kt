package com.sedsoftware.tackle.root.gateway.auth

import com.sedsoftware.tackle.auth.AuthComponentGateways
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.OAuthApi
import com.sedsoftware.tackle.domain.api.UnauthorizedApi
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.AppClientData
import com.sedsoftware.tackle.domain.model.Application
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.OAuthRegistration

internal class AuthComponentApi(
    private val unauthorizedApi: UnauthorizedApi,
    private val authorizedApi: AuthorizedApi,
    private val oauthApi: OAuthApi,
) : AuthComponentGateways.Api {

    override suspend fun getServerInfo(url: String): Instance =
        unauthorizedApi.getServerInfo(url)

    override suspend fun createApp(data: AppClientData): Application =
        unauthorizedApi.createApp(data.name, data.uri, data.scopes, data.website)

    override suspend fun startAuthFlow(id: String, secret: String, uri: String, scopes: String, registration: OAuthRegistration?): String =
        oauthApi.startAuthFlow(id, secret, uri, scopes, registration)

    override suspend fun verifyCredentials(): Account =
        authorizedApi.verifyCredentials()
}
