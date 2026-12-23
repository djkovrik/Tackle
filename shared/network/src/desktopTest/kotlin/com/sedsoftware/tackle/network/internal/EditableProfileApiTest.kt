package com.sedsoftware.tackle.network.internal

import assertk.assertThat
import assertk.assertions.contains
import assertk.assertions.isEqualTo
import assertk.assertions.startsWith
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.EditableProfile
import com.sedsoftware.tackle.domain.model.PlatformFileWrapper
import com.sedsoftware.tackle.domain.model.ProfileField
import com.sedsoftware.tackle.domain.model.ProfileImage
import com.sedsoftware.tackle.domain.model.ProfileUpdate
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import java.net.HttpURLConnection.HTTP_OK
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.test.Test
import kotlin.test.assertFailsWith

class EditableProfileApiTest {
    @Test
    fun editPlainTextAndReopenOnBothContracts() = runTest {
        for (version in listOf(PROFILE_VERSION, null)) {
            val modern = version != null
            val get = if (modern) "profile" else "accounts/verify_credentials"
            val patch = if (modern) "profile" else "accounts/update_credentials"
            val fields = listOf(ProfileField("City", "Paris"), ProfileField("Site", "a+b & c"))
            val updated = ProfileUpdate("Alex", "Привет!", fields, false)
            val plain = """"note":"Привет!","fields":[{"name":"City","value":"Paris"},{"name":"Site","value":"a+b & c"}]"""
            val content = if (modern) plain else """"note":"<p>HTML</p>","fields":[],"source":{$plain}"""
            val static = if (modern) """"avatar_static":"static",""" else ""
            val saved = """{"display_name":"Alex","discoverable":false,"avatar":"a","header":"h",$static$content}"""
            val requests = replay(listOf(HTTP_OK to "{}", HTTP_OK to saved)) { api ->
                api.updateProfile(version, updated)
                val reopened = api.getEditableProfile(version)
                val expected = EditableProfile("Alex", "Привет!", fields, false, "a", "h", if (modern) "static" else "a")
                assertThat(reopened).isEqualTo(expected)
            }
            assertThat(requests.map { it.route }).isEqualTo(listOf("PATCH /api/v1/$patch", "GET /api/v1/$get"))
            assertThat(requests.first().form()).isEqualTo(
                mapOf(
                    "display_name" to "Alex", "note" to "Привет!", "discoverable" to "false",
                    "fields_attributes[0][name]" to "City", "fields_attributes[0][value]" to "Paris",
                    "fields_attributes[1][name]" to "Site", "fields_attributes[1][value]" to "a+b & c",
                )
            )
        }
    }

    @Test
    fun fourOrderedFieldsTransmitOnlyIndexedNamesAndValues() = runTest {
        val fields = listOf(
            ProfileField("Site", "https://example.org/новый/"), ProfileField("Bike", "Road"),
            ProfileField("Site", "West & East"), ProfileField("Route", "Hills"),
        )
        for (version in listOf(PROFILE_VERSION, null)) {
            val calls = replay(listOf(HTTP_OK to "{}")) { api ->
                api.updateProfile(version, ProfileUpdate(fields = fields))
            }
            val expected = buildMap {
                fields.forEachIndexed { index, field ->
                    put("fields_attributes[$index][name]", field.name)
                    put("fields_attributes[$index][value]", field.value)
                }
            }
            assertThat(calls.single().form()).isEqualTo(expected)
        }
    }

    @Test
    fun discoveryChangesOnlyTheRequestedFlagOnBothContracts() = runTest {
        for (version in listOf(PROFILE_VERSION, null)) {
            val calls = replay(listOf(HTTP_OK to "{}", HTTP_OK to "{}")) { api ->
                api.updateProfile(version, ProfileUpdate(discoverable = true))
                api.updateProfile(version, ProfileUpdate(discoverable = false))
            }
            val path = if (version == null) "accounts/update_credentials" else "profile"
            assertThat(calls.map { it.route }).isEqualTo(List(2) { "PATCH /api/v1/$path" })
            assertThat(calls.map { it.body }).isEqualTo(listOf("discoverable=true", "discoverable=false"))
        }
    }

    @Test
    fun bioOnlyPatchNeverReplaysThePreviousName() = runTest {
        for (version in listOf(PROFILE_VERSION, null)) {
            val calls = replay(listOf(HTTP_OK to "{}")) { api ->
                api.updateProfile(version, ProfileUpdate(note = "Only this changed"))
            }
            val path = if (version == null) "accounts/update_credentials" else "profile"
            assertThat(calls.single().route).isEqualTo("PATCH /api/v1/$path")
            assertThat(calls.single().form()).isEqualTo(mapOf("note" to "Only this changed"))
        }
    }

    @Test
    fun absentDiscoveryAndPlaceholderImagesAndExplicitClears() = runTest {
        val modern = """{"display_name":"","note":"","fields":[],"avatar":null,"header":null,
            "avatar_static":"https://example.org/avatars/original/missing.png?123"}"""
        val legacy = """{"display_name":"","source":{"note":"","fields":[]},"discoverable":null,
            "avatar":"https://example.org/avatars/original/missing.png","header":"https://example.org/headers/original/missing.png"}"""
        val requests = replay(listOf(modern, legacy, "{}", "{}").map { HTTP_OK to it }) { api ->
            assertThat(api.getEditableProfile(PROFILE_VERSION)).isEqualTo(EditableProfile())
            assertThat(api.getEditableProfile(null)).isEqualTo(EditableProfile())
            api.updateProfile(PROFILE_VERSION, ProfileUpdate(discoverable = true))
            api.updateProfile(null, ProfileUpdate(note = "", fields = emptyList()))
        }
        assertThat(requests[2].body).isEqualTo("discoverable=true")
        assertThat(requests.last().form()).isEqualTo(
            mapOf("note" to "", "fields_attributes[0][name]" to "", "fields_attributes[0][value]" to "")
        )
    }

    @Test
    fun uploadAndDeleteBothImages() = runTest {
        val bytes = "PNG\u0000ÿ".toByteArray(Charsets.ISO_8859_1)
        val file = PlatformFileWrapper("photo.png", "png", "", "image/png", bytes.size.toLong(), "") { bytes }
        for (version in listOf(PROFILE_VERSION, null)) {
            val endpoint = if (version == null) "accounts/update_credentials" else "profile"
            for (image in ProfileImage.entries) {
                val name = image.name.lowercase()
                val requests = replay(listOf(HTTP_OK to "{}", HTTP_OK to "{}")) { api ->
                    api.uploadProfileImage(version, image, file)
                    api.deleteProfileImage(image)
                }
                val upload = requests.first()
                assertThat(upload.route).isEqualTo("PATCH /api/v1/$endpoint")
                assertThat(upload.type).startsWith("multipart/form-data")
                assertThat(upload.body.replace("\"", "")).contains("name=$name")
                assertThat(upload.body).contains("filename=\"photo.png\"")
                assertThat(upload.body).contains("image/png")
                assertThat(upload.body).contains("\r\n\r\nPNG\u0000ÿ\r\n")
                assertThat(requests.last().route).isEqualTo("DELETE /api/v1/profile/$name")
            }
        }
    }

    @Test
    fun rejectMissingPlainTextAndPropagateWriteFailure() = runTest {
        val html = """{"display_name":"Alex","note":"<p>HTML</p>","fields":[]}"""
        val denied = HTTP_FORBIDDEN to """{"error":"Denied"}"""
        replay(listOf(HTTP_OK to html, HTTP_OK to "{}", denied, denied)) { api ->
            assertFailsWith<TackleException.SerializationException> { api.getEditableProfile(null) }
            assertFailsWith<TackleException.SerializationException> { api.getEditableProfile(PROFILE_VERSION) }
            val failure = assertFailsWith<TackleException.RemoteServerException> {
                api.updateProfile(null, ProfileUpdate(note = "hello"))
            }
            assertThat(failure.code).isEqualTo(HTTP_FORBIDDEN)
            assertFailsWith<TackleException.RemoteServerException> { api.deleteProfileImage(ProfileImage.HEADER) }
        }
    }

    private suspend fun replay(
        responses: List<Pair<Int, String>>,
        block: suspend (TackleAuthorizedApi) -> Unit,
    ): List<Request> {
        val queue = ConcurrentLinkedQueue(responses)
        val requests = ConcurrentLinkedQueue<Request>()
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/") { exchange ->
            val headers = exchange.requestHeaders
            val body = exchange.requestBody.use { it.readBytes().toString(Charsets.ISO_8859_1) }
            val route = "${exchange.requestMethod} ${exchange.requestURI}"
            requests.add(Request(route, headers.getFirst("Content-Type").orEmpty(), body, headers.getFirst("Authorization")))
            val (status, response) = queue.remove()
            val bytes = response.encodeToByteArray()
            exchange.responseHeaders.set("Content-Type", "application/json")
            exchange.sendResponseHeaders(status, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            block(TackleAuthorizedApi({ "http://127.0.0.1:${server.address.port}" }, { "token" }))
            requests.forEach { assertThat(it.auth).isEqualTo("Bearer token") }
            return requests.toList()
        } finally {
            server.stop(0)
        }
    }

    private data class Request(val route: String, val type: String, val body: String, val auth: String?) {
        fun form(): Map<String, String> = body.split('&').associate {
            URLDecoder.decode(it.substringBefore('='), "UTF-8") to URLDecoder.decode(it.substringAfter('='), "UTF-8")
        }
    }

    private companion object {
        const val PROFILE_VERSION = 8
    }
}
