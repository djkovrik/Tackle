package com.sedsoftware.tackle.network.internal

import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.OAuthApi
import com.sedsoftware.tackle.domain.model.OAuthRegistration
import io.ktor.client.request.forms.FormDataContent
import io.ktor.client.request.setBody
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.parameters
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.publicvalue.multiplatform.oidc.OpenIdConnectClient
import org.publicvalue.multiplatform.oidc.OpenIdConnectException
import org.publicvalue.multiplatform.oidc.appsupport.CodeAuthFlowFactory
import org.publicvalue.multiplatform.oidc.flows.CodeAuthFlow
import org.publicvalue.multiplatform.oidc.types.CodeChallengeMethod

internal class TackleOAuthApi(
    private val authFlowFactory: CodeAuthFlowFactory,
    domainProvider: () -> String,
) : BaseApi(domainProvider, tokenProvider = { "" }), OAuthApi {

    @Suppress("SwallowedException") // Explicit browser cancellation is a normal result.
    override suspend fun startAuthFlow(id: String, secret: String, uri: String, scopes: String, registration: OAuthRegistration?): String {
        val client: OpenIdConnectClient = buildOAuthClient(id, secret, uri, scopes)
        val flow: CodeAuthFlow = authFlowFactory.createAuthFlow(client)
        return try {
            flow.getAccessToken(configureAuthUrl = {
                // OIDC 0.12.1 also appends the token-exchange secret to the browser query.
                parameters.remove("client_secret")
                if (registration == null) {
                    parameters.append("force_login", "true")
                } else {
                    parameters.append("prompt", "create")
                    registration.inviteCode?.takeIf { it.isNotBlank() }?.let { parameters.append("invite_code", it) }
                }
            }).access_token
        } catch (exception: OpenIdConnectException.AuthenticationFailure) {
            // OIDC 0.12.1 wraps both coroutine cancellation and platform callback failures.
            val cause = exception.cause
            if (cause is CancellationException) throw cause
            if (!exception.isUserCancellation()) throw exception
            ""
        } catch (exception: OpenIdConnectException) {
            throw (exception.cause as? CancellationException ?: exception)
        }
    }

    private fun OpenIdConnectException.AuthenticationFailure.isUserCancellation(): Boolean {
        val failure = cause as? OpenIdConnectException.AuthenticationFailure ?: this
        return failure.message == "access_denied" ||
            failure.message == "CustomTab result not ok (was 0) or no Uri in callback from browser (was null)."
    }

    override suspend fun revokeToken(domain: String, id: String, secret: String, token: String) {
        executeRequest(
            requestUrl = "$domain/oauth/revoke",
            requestMethod = HttpMethod.Post,
            authenticated = false,
            responseMapper = { Unit },
        ) {
            setBody(
                FormDataContent(
                    parameters {
                        append("client_id", id)
                        append("client_secret", secret)
                        append("token", token)
                    }
                )
            )
        }
    }

    private suspend fun buildOAuthClient(id: String, secret: String, uri: String, scopes: String): OpenIdConnectClient {
        val domain = instanceUrl
        val method = discoverChallengeMethod(domain)
        return OpenIdConnectClient {
            endpoints {
                authorizationEndpoint = "$domain/oauth/authorize"
                tokenEndpoint = "$domain/oauth/token"
            }

            clientId = id
            clientSecret = secret
            scope = scopes
            redirectUri = uri
            codeChallengeMethod = method
        }
    }

    private suspend fun discoverChallengeMethod(domain: String): CodeChallengeMethod = try {
        doRequest<OAuthMetadata, CodeChallengeMethod>(
            requestUrl = "$domain/.well-known/oauth-authorization-server",
            requestMethod = HttpMethod.Get,
            authenticated = false,
            responseMapper = { metadata ->
                if ("S256" in metadata.methods) CodeChallengeMethod.S256 else CodeChallengeMethod.off
            },
        )
    } catch (exception: TackleException.RemoteServerException) {
        // Mastodon before 4.3 has no metadata endpoint.
        if (exception.code != HttpStatusCode.NotFound.value) throw exception
        CodeChallengeMethod.off
    }

    @Serializable
    private data class OAuthMetadata(
        @SerialName("code_challenge_methods_supported") val methods: List<String> = emptyList(),
    )
}
