package com.sedsoftware.tackle.network.internal

import com.sedsoftware.tackle.domain.api.PostRequest
import kotlin.coroutines.coroutineContext
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.network.response.RemoteErrorResponse
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.ServerResponseException
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.headers
import io.ktor.client.request.request
import io.ktor.client.statement.HttpResponse
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

internal abstract class BaseApi(
    private val domainProvider: () -> String,
    private val tokenProvider: () -> String,
) {

    protected suspend fun postUrl(id: String): String {
        val post = coroutineContext[PostRequest]
        if (post != null) check(post.postId == id && post.current())
        return "${post?.host ?: instanceUrl}/api/v1/statuses"
    }

    // Processing polls and cleanup must never use a replacement account's origin.
    protected suspend fun mediaHost(): String = requestHost()

    // Resolve the origin and Authorization header from the same immutable request context.
    protected suspend fun requestHost(): String {
        val request = coroutineContext[PostRequest] ?: return instanceUrl
        check(request.current())
        return request.host
    }

    protected val appToken: String
        get() = tokenProvider.invoke()

    protected val instanceUrl: String
        get() = domainProvider.invoke()

    protected val json: Json = Json {
        coerceInputValues = true
        ignoreUnknownKeys = true
        useAlternativeNames = false
    }

    protected val httpClient: HttpClient = HttpClient {
        install(ContentNegotiation) { json(json) }
        install(HttpTimeout)
    }

    @Throws(Exception::class)
    protected suspend inline fun <reified From, To> BaseApi.doRequest(
        requestUrl: String,
        requestMethod: HttpMethod,
        authenticated: Boolean,
        responseMapper: (From) -> To,
        additionalConfig: HttpRequestBuilder.() -> Unit = {},
    ): To = doRequestWithHeaders<From, To>(
        requestUrl = requestUrl,
        requestMethod = requestMethod,
        authenticated = authenticated,
        responseMapper = { body, _ -> responseMapper(body) },
        additionalConfig = additionalConfig,
    )

    @Throws(Exception::class)
    protected suspend inline fun <reified From, To> BaseApi.doRequestWithHeaders(
        requestUrl: String,
        requestMethod: HttpMethod,
        authenticated: Boolean,
        responseMapper: (From, Headers) -> To,
        additionalConfig: HttpRequestBuilder.() -> Unit = {},
    ): To = executeRequest(
        requestUrl = requestUrl,
        requestMethod = requestMethod,
        authenticated = authenticated,
        responseMapper = { response -> responseMapper(json.decodeFromString<From>(response.body()), response.headers) },
        additionalConfig = additionalConfig,
    )

    @Throws(Exception::class)
    @Suppress("ThrowsCount", "SwallowedException")
    protected suspend inline fun <To> executeRequest(
        requestUrl: String,
        requestMethod: HttpMethod,
        authenticated: Boolean,
        responseMapper: (HttpResponse) -> To,
        additionalConfig: HttpRequestBuilder.() -> Unit = {},
    ): To {
        try {

            val post = coroutineContext[PostRequest]
            val response: HttpResponse = httpClient.request(requestUrl) {
                if (post != null) check(post.current())

                method = requestMethod

                headers {
                    append(HttpHeaders.Accept, "*/*")
                    append(HttpHeaders.UserAgent, Constants.USER_AGENT)

                    if (authenticated) {
                        append(HttpHeaders.Authorization, "${Constants.BEARER} ${post?.token ?: appToken}")
                    }
                }

                additionalConfig.invoke(this)
                // Preparing a multipart attachment may suspend while reading the local file.
                if (post != null) check(post.current())
            }

            response.ensureSuccess()
            return responseMapper(response)
        } catch (exception: SerializationException) {
            throw TackleException.SerializationException(exception)
        } catch (exception: IOException) {
            throw TackleException.NetworkException(exception)
        } catch (exception: ServerResponseException) {
            throw TackleException.NetworkException(exception)
        } catch (exception: ClientRequestException) {
            throw TackleException.NetworkException(exception)
        }
    }

    @Suppress("SwallowedException")
    protected suspend fun HttpResponse.ensureSuccess() {
        if (status.isSuccess()) return

        val details = try {
            json.decodeFromString<RemoteErrorResponse>(body())
        } catch (e: SerializationException) {
            null
        }
        val rateHeaders = headers.takeIf { status == HttpStatusCode.TooManyRequests }
        throw TackleException.RemoteServerException(
            description = details?.errorDescription,
            code = status.value,
            message = details?.error,
            retryAfter = rateHeaders?.get(HttpHeaders.RetryAfter)?.takeIf { it.isNotBlank() },
            rateLimitReset = rateHeaders?.get("X-RateLimit-Reset")?.takeIf { it.isNotBlank() },
        )
    }

    internal object Constants {
        const val USER_AGENT = "Tackle"
        const val BEARER = "Bearer"
        const val GRANT_TYPE = "authorization_code"
    }
}
