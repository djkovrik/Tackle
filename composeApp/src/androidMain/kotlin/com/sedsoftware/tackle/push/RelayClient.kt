package com.sedsoftware.tackle.push

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.delete
import io.ktor.client.request.header
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.IOException
import java.net.URI

internal class RelayClient(val origin: String, private val client: HttpClient = transport) {
    private val base = origin.removeSuffix("/")

    suspend fun put(id: String, secret: String, token: String, vapid: String, code: String? = null): String = sanitized {
        val payload = buildJsonObject {
            put("fcmToken", token)
            put("vapidPublicKey", vapid)
        }
        val response = client.put(installationUrl(id)) {
            bearerAuth(secret)
            if (code != null) header("X-Enroll-Code", code)
            setBody(TextContent(payload.toString(), ContentType.Application.Json))
        }
        check(response.status == HttpStatusCode.Created || response.status == HttpStatusCode.OK)
        val endpoint = Json.parseToJsonElement(response.bodyAsText()).jsonObject.getValue("endpoint").jsonPrimitive.content
        val prefix = "$base/v1/webpush/"
        check(endpoint.startsWith(prefix) && opaque.matches(endpoint.removePrefix(prefix)))
        endpoint
    }

    suspend fun delete(id: String, secret: String) = sanitized {
        val response = client.delete(installationUrl(id)) { bearerAuth(secret) }
        check(response.status == HttpStatusCode.NoContent)
    }

    private fun installationUrl(id: String): String {
        val uri = URI(base)
        require(uri.scheme == "https" && uri.host != null && uri.userInfo == null)
        require(uri.rawPath.isEmpty() && uri.rawQuery == null && uri.rawFragment == null)
        require(uri.port == -1 || uri.port in 1..65535)
        require(opaque.matches(id))
        return "$base/v1/installations/$id"
    }

    // Ktor exceptions may include installation URLs, and JSON errors can include the raw endpoint.
    private inline fun <T> sanitized(block: () -> T): T = try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        throw IOException("Push relay request failed")
    }

    private companion object {
        val opaque = Regex("[A-Za-z0-9_-]+")
        val transport by lazy {
            HttpClient {
                followRedirects = false
                install(HttpTimeout) {
                    requestTimeoutMillis = 15_000
                    connectTimeoutMillis = 8_000
                    socketTimeoutMillis = 10_000
                }
            }
        }
    }
}
