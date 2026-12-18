package com.sedsoftware.tackle.network

import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.CollectionsApi
import com.sedsoftware.tackle.domain.api.DiscoveryApi
import com.sedsoftware.tackle.domain.api.OAuthApi
import com.sedsoftware.tackle.domain.api.PushApi
import com.sedsoftware.tackle.domain.api.UnauthorizedApi
import com.sedsoftware.tackle.network.internal.TackleAuthorizedApi
import com.sedsoftware.tackle.network.internal.TackleCollectionsApi
import com.sedsoftware.tackle.network.internal.TackleDiscoveryApi
import com.sedsoftware.tackle.network.internal.TackleOAuthApi
import com.sedsoftware.tackle.network.internal.TacklePushApi
import com.sedsoftware.tackle.network.internal.TackleUnauthorizedApi
import org.publicvalue.multiplatform.oidc.appsupport.CodeAuthFlowFactory

interface NetworkModule {
    val unauthorized: UnauthorizedApi
    val authorized: AuthorizedApi
    val collections: CollectionsApi
    val discovery: DiscoveryApi
    val oauth: OAuthApi
}

interface NetworkModuleDependencies {
    val authFlowFactory: CodeAuthFlowFactory
    val domainProvider: () -> String
    val tokenProvider: () -> String
}

fun NetworkModule(dependencies: NetworkModuleDependencies): NetworkModule {
    return object : NetworkModule {
        override val unauthorized: UnauthorizedApi by lazy {
            TackleUnauthorizedApi(
                domainProvider = dependencies.domainProvider,
                tokenProvider = dependencies.tokenProvider,
            )
        }

        override val authorized: AuthorizedApi by lazy {
            TackleAuthorizedApi(
                domainProvider = dependencies.domainProvider,
                tokenProvider = dependencies.tokenProvider,
            )
        }

        override val collections: CollectionsApi by lazy {
            TackleCollectionsApi(
                domainProvider = dependencies.domainProvider,
                tokenProvider = dependencies.tokenProvider,
            )
        }

        override val discovery: DiscoveryApi by lazy {
            TackleDiscoveryApi(
                domainProvider = dependencies.domainProvider,
                tokenProvider = dependencies.tokenProvider,
            )
        }

        override val oauth: OAuthApi by lazy {
            TackleOAuthApi(
                authFlowFactory = dependencies.authFlowFactory,
                domainProvider = dependencies.domainProvider,
            )
        }
    }
}

/** Capture both values together so deferred cleanup cannot switch to a newer login. */
fun pushApi(domain: String, token: String): PushApi {
    require(domain.startsWith("https://") && token.isNotBlank())
    return TacklePushApi(domain.trimEnd('/'), token)
}
