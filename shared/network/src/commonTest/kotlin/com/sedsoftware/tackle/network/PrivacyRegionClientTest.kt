@file:OptIn(kotlin.time.ExperimentalTime::class)

package com.sedsoftware.tackle.network

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.sedsoftware.tackle.domain.model.PrivacyRegion
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondRedirect
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.time.Instant

class PrivacyRegionClientTest {
    private val valid = """{"schemaVersion":1,"consentRequired":true,"policyVersion":"v1","expiresAt":"2026-01-04T00:00:00Z"}"""
    private val headers = headersOf(HttpHeaders.ContentType, "application/json")

    private fun client(handler: MockRequestHandler) = PrivacyRegionClient(
        clientFactory = { config ->
            HttpClient(MockEngine) {
                config()
                engine { addHandler(handler) }
            }
        },
        now = { Instant.parse("2026-01-01T00:00:00Z") },
    )

    @Test
    fun anonymousGetAcceptsBothRegionsWithinLimit() = runTest {
        for (required in listOf(true, false)) {
            val result = client { request ->
                assertThat(request.method).isEqualTo(HttpMethod.Get)
                assertThat(request.url.toString()).isEqualTo("https://2.27.127.117:18443/v1/privacy/region")
                assertThat(request.headers[HttpHeaders.Accept]).isEqualTo("application/json")
                assertThat(request.headers[HttpHeaders.Authorization]).isNull()
                assertThat(request.headers[HttpHeaders.Cookie]).isNull()
                respond(valid.replace("true", required.toString()).padEnd(4096), headers = headers)
            }.fetch()
            assertThat(result).isEqualTo(PrivacyRegion(required, "v1", Instant.parse("2026-01-04T00:00:00Z")))
        }
    }

    @Test
    fun onlyAvailabilityFailuresReturnNull() = runTest {
        assertThat(client { throw IOException("offline") }.fetch()).isNull()
        assertThat(client { respond("", HttpStatusCode.ServiceUnavailable) }.fetch()).isNull()
        assertFailsWith<CancellationException> { client { throw CancellationException() }.fetch() }
        assertFailsWith<IllegalArgumentException> { client { respondRedirect("https://example.org") }.fetch() }
        assertFailsWith<IllegalArgumentException> { client { respond("", HttpStatusCode.TooManyRequests) }.fetch() }
        assertFailsWith<IllegalArgumentException> { client { respond(valid) }.fetch() }
    }

    @Test
    fun rejectsUntrustedPayloads() = runTest {
        val invalid = listOf(
            "<html>",
            valid.replace(":1,", ":2,"),
            valid.replace("true", "\"false\""),
            valid.replace("v1", " "),
            valid.replace("01-04", "01-01"),
            valid.replace("01-04", "01-05"),
            valid.replace("{", """{"country":"US","""),
            valid.padEnd(4097),
        )
        invalid.forEach { body ->
            assertFailsWith<IllegalArgumentException> { client { respond(body, headers = headers) }.fetch() }
        }
        val badUtf8 = valid.encodeToByteArray().apply { this[valid.indexOf("v1")] = 0xff.toByte() }
        assertFailsWith<IllegalArgumentException> { client { respond(badUtf8, headers = headers) }.fetch() }
    }
}
