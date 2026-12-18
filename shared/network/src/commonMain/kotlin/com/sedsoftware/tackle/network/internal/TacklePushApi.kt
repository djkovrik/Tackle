package com.sedsoftware.tackle.network.internal

import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.PushApi
import com.sedsoftware.tackle.domain.model.PushSubscription
import com.sedsoftware.tackle.network.response.ApplicationResponse
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.forms.FormDataContent
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.Parameters
import io.ktor.http.ParametersBuilder
import io.ktor.http.isSuccess
import kotlinx.io.IOException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive

internal class TacklePushApi(private val domain: String, private val token: String) : PushApi {
    override suspend fun appVapidPublicKey(): String {
        val response = request(HttpMethod.Get, path = "apps/verify_credentials")
        // Some servers only accept app tokens here. This lookup cannot determine user session validity.
        if (response.status == HttpStatusCode.Unauthorized) return ""
        return response.decode<ApplicationResponse>().vapidPublicKey.orEmpty()
    }

    override suspend fun get(): PushSubscription? {
        val response = request(HttpMethod.Get)
        return if (response.status == HttpStatusCode.NotFound) null else response.subscription()
    }

    override suspend fun create(
        endpoint: String,
        p256dh: String,
        auth: String,
        standard: Boolean,
        alerts: Map<String, Boolean>,
        policy: String,
    ): PushSubscription {
        val fields = Parameters.build {
            append("subscription[endpoint]", endpoint)
            append("subscription[keys][p256dh]", p256dh)
            append("subscription[keys][auth]", auth)
            if (standard) append("subscription[standard]", "true")
            appendData(alerts, policy)
        }
        return request(HttpMethod.Post, fields).subscription()
    }

    override suspend fun update(alerts: Map<String, Boolean>, policy: String): PushSubscription =
        request(HttpMethod.Put, Parameters.build { appendData(alerts, policy) }).subscription()

    override suspend fun delete() {
        request(HttpMethod.Delete).checkStatus()
    }

    private fun ParametersBuilder.appendData(alerts: Map<String, Boolean>, policy: String) {
        // Mastodon's SubscriptionsController reads data.policy for both create and update.
        append("data[policy]", policy)
        alerts.forEach { (name, enabled) -> append("data[alerts][$name]", enabled.toString()) }
    }

    @Suppress("SwallowedException")
    private suspend fun request(
        verb: HttpMethod,
        fields: Parameters? = null,
        path: String = "push/subscription",
    ): HttpResponse = try {
        client.request("$domain/api/v1/$path") {
            method = verb
            bearerAuth(token)
            if (fields != null) setBody(FormDataContent(fields))
        }
    } catch (error: IOException) {
        throw TackleException.NetworkException(IOException("Push request failed"))
    }

    // Never propagate server text or parser diagnostics that may echo subscription secrets.
    private fun HttpResponse.checkStatus() {
        if (!status.isSuccess()) {
            throw TackleException.RemoteServerException(description = null, code = status.value, message = null)
        }
    }

    private suspend fun HttpResponse.subscription(): PushSubscription = decode<SubscriptionResponse>().toDomain()

    @Suppress("SwallowedException")
    private suspend inline fun <reified T> HttpResponse.decode(): T {
        checkStatus()
        return try {
            json.decodeFromString<T>(bodyAsText())
        } catch (error: SerializationException) {
            throw TackleException.SerializationException(SerializationException("Invalid push subscription"))
        }
    }

    @Serializable
    private class SubscriptionResponse(
        val id: JsonPrimitive,
        val endpoint: String,
        @SerialName("server_key") val serverKey: String,
        val standard: Boolean = false,
        val alerts: Map<String, Boolean>,
        val policy: String? = null,
    ) {
        fun toDomain() = PushSubscription(id.content, endpoint, serverKey, standard, alerts, policy)
    }

    private companion object {
        const val TIMEOUT_MS = 15_000L
        val json = Json { ignoreUnknownKeys = true }

        // Separate transport from BaseApi. Even same-origin redirects must not replay the subscription keys.
        val client by lazy {
            HttpClient {
                followRedirects = false
                install(HttpTimeout) { requestTimeoutMillis = TIMEOUT_MS }
            }
        }
    }
}
