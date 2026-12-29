@file:OptIn(kotlin.time.ExperimentalTime::class)

package com.sedsoftware.tackle.network

import com.sedsoftware.tackle.domain.api.PrivacyRegionApi
import com.sedsoftware.tackle.domain.model.PrivacyRegion
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.accept
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentLength
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class PrivacyRegionClient internal constructor(
    private val clientFactory: (HttpClientConfig<*>.() -> Unit) -> HttpClient,
    private val now: () -> Instant,
) : PrivacyRegionApi {

    constructor() : this({ config -> HttpClient(config) }, { Clock.System.now() })

    @Suppress("SwallowedException")
    override suspend fun fetch(): PrivacyRegion? {
        val client = clientFactory {
            followRedirects = false
            install(HttpTimeout) {
                connectTimeoutMillis = TIMEOUT_MS
                requestTimeoutMillis = TIMEOUT_MS
                socketTimeoutMillis = TIMEOUT_MS
            }
        }
        return try {
            client.prepareGet(ENDPOINT) {
                accept(ContentType.Application.Json)
            }.execute { response ->
                if (response.status.value in SERVER_ERRORS) null else response.readRegion()
            }
        } catch (error: IOException) {
            currentCoroutineContext().ensureActive()
            null
        } finally {
            client.close()
        }
    }

    private suspend fun HttpResponse.readRegion(): PrivacyRegion {
        require(status == HttpStatusCode.OK)
        require(headers.getAll(HttpHeaders.ContentType)?.singleOrNull()?.equals("application/json", ignoreCase = true) == true)
        require((contentLength() ?: 0L) in 0L..MAX_BYTES.toLong())
        val source = bodyAsChannel()
        val bytes = ByteArray(MAX_BYTES + 1)
        var size = 0
        while (size <= MAX_BYTES) {
            val count = source.readAvailable(bytes, size, bytes.size - size)
            source.closedCause?.let { throw it }
            if (count < 0) break
            size += count
        }
        require(size <= MAX_BYTES)
        // Invalid UTF-8 throws an IOException on JVM and must not be treated as an outage.
        val body = try {
            bytes.decodeToString(endIndex = size, throwOnInvalidSequence = true)
        } catch (error: CharacterCodingException) {
            throw IllegalArgumentException("Invalid region response encoding", error)
        }
        return parseRegion(body)
    }

    private fun parseRegion(body: String): PrivacyRegion {
        val fields = Json.parseToJsonElement(body).jsonObject
        require(fields.keys == FIELDS && fields["schemaVersion"] == JsonPrimitive(1))
        val consent = fields.getValue("consentRequired").jsonPrimitive.also { require(!it.isString) }
        val policy = fields.getValue("policyVersion").jsonPrimitive.also { require(it.isString && it.content.isNotBlank()) }
        val expiry = fields.getValue("expiresAt").jsonPrimitive.also { require(it.isString && it.content.endsWith('Z')) }
        val expiresAt = Instant.parse(expiry.content)
        val current = now()
        require(expiresAt > current && expiresAt <= current + MAX_AGE)
        return PrivacyRegion(consent.content.toBooleanStrict(), policy.content, expiresAt)
    }

    private companion object {
        const val ENDPOINT = "https://2.27.127.117:18443/v1/privacy/region"
        const val TIMEOUT_MS = 5_000L
        const val MAX_BYTES = 4 * 1024
        val MAX_AGE = 72.hours
        val SERVER_ERRORS = 500..599
        val FIELDS = setOf("schemaVersion", "consentRequired", "policyVersion", "expiresAt")
    }
}
