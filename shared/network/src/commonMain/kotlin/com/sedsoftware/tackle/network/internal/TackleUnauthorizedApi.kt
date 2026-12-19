package com.sedsoftware.tackle.network.internal

import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.UnauthorizedApi
import com.sedsoftware.tackle.domain.model.Application
import com.sedsoftware.tackle.domain.model.CustomEmoji
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.Token
import com.sedsoftware.tackle.network.mapper.ApplicationMapper
import com.sedsoftware.tackle.network.mapper.CustomEmojiMapper
import com.sedsoftware.tackle.network.mapper.InstanceMapper
import com.sedsoftware.tackle.network.mapper.TokenMapper
import com.sedsoftware.tackle.network.request.ApplicationRequest
import com.sedsoftware.tackle.network.request.TokenRequest
import com.sedsoftware.tackle.network.response.ApplicationResponse
import com.sedsoftware.tackle.network.response.CustomEmojiResponse
import com.sedsoftware.tackle.network.response.InstanceResponse
import com.sedsoftware.tackle.network.response.TokenResponse
import com.sedsoftware.tackle.utils.extension.roundToDecimals
import io.ktor.client.call.body
import io.ktor.client.plugins.onDownload
import io.ktor.client.plugins.timeout
import io.ktor.client.request.prepareGet
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.contentType
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flow
import kotlinx.io.IOException
import kotlin.time.Duration.Companion.minutes

internal class TackleUnauthorizedApi(
    domainProvider: () -> String,
    tokenProvider: () -> String,
) : BaseApi(domainProvider = domainProvider, tokenProvider = tokenProvider), UnauthorizedApi {

    override suspend fun getServerInfo(url: String): Instance =
        executeRequest(
            requestUrl = "$url/api/v2/instance",
            requestMethod = HttpMethod.Get,
            authenticated = false,
            responseMapper = { response ->
                val requested = Url(url)
                val actual = response.call.request.url
                val sameOrigin = requested.protocol == actual.protocol &&
                    requested.host.equals(actual.host, ignoreCase = true) && requested.port == actual.port
                if (!sameOrigin) throw TackleException.NetworkException(IOException("Instance origin changed"))
                val info = json.decodeFromString<InstanceResponse>(response.body())
                InstanceMapper.map(info).copy(apiOrigin = url)
            },
        )

    override suspend fun createApp(client: String, uri: String, scopes: String, website: String): Application =
        doRequest<ApplicationResponse, Application>(
            requestUrl = "$instanceUrl/api/v1/apps",
            requestMethod = HttpMethod.Post,
            authenticated = false,
            responseMapper = ApplicationMapper::map,
        ) {
            contentType(ContentType.Application.Json)
            setBody(
                ApplicationRequest(
                    clientName = client,
                    redirectUris = uri,
                    scopes = scopes,
                    website = website
                )
            )
        }


    override suspend fun obtainToken(id: String, secret: String, code: String, uri: String, scopes: String): Token =
        doRequest<TokenResponse, Token>(
            requestUrl = "$instanceUrl/oauth/token",
            requestMethod = HttpMethod.Post,
            authenticated = false,
            responseMapper = TokenMapper::map,
        ) {
            contentType(ContentType.Application.Json)
            setBody(
                TokenRequest(
                    clientId = id,
                    clientSecret = secret,
                    code = code,
                    redirectUri = uri,
                    grantType = Constants.GRANT_TYPE,
                    scopes = scopes,
                )
            )
        }

    override suspend fun getServerEmojis(): List<CustomEmoji> =
        doRequest<List<CustomEmojiResponse>, List<CustomEmoji>>(
            requestUrl = "$instanceUrl/api/v1/custom_emojis",
            requestMethod = HttpMethod.Get,
            authenticated = false,
            responseMapper = CustomEmojiMapper::map,
        )

    override suspend fun downloadFile(url: String, write: suspend (Flow<ByteArray>) -> Unit): Flow<Float> =
        channelFlow {
            httpClient.prepareGet(url) {
                val timeout = 10.minutes.inWholeMilliseconds
                timeout {
                    requestTimeoutMillis = timeout
                    connectTimeoutMillis = timeout
                    socketTimeoutMillis = timeout
                }
                onDownload { received, length ->
                    if (length != null && length > 0L) {
                        val progress = (received.toFloat() / length).roundToDecimals(2)
                        if (progress < 1f) trySend(progress)
                    }
                }
            }.execute { response ->
                // The file host did not receive our bearer token and cannot invalidate it.
                if (response.status == HttpStatusCode.Unauthorized) throw TackleException.FileNotAvailable
                response.ensureSuccess()
                val source = response.bodyAsChannel()
                val first = source.nextChunk() ?: throw TackleException.DownloadableFileEmpty
                write(flow {
                    emit(first)
                    while (true) emit(source.nextChunk() ?: break)
                })
                send(1f)
            }
        }

    private suspend fun ByteReadChannel.nextChunk(): ByteArray? {
        val bytes = ByteArray(CHUNK_SIZE)
        val count = readAvailable(bytes)
        closedCause?.let { throw it }
        return when {
            count < 0 -> null
            count == bytes.size -> bytes
            else -> bytes.copyOf(count)
        }
    }

    private companion object {
        const val CHUNK_SIZE = 64 * 1024
    }
}
