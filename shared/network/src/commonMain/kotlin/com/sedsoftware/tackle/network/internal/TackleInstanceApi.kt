package com.sedsoftware.tackle.network.internal

import com.sedsoftware.tackle.domain.TackleException.RemoteServerException
import com.sedsoftware.tackle.domain.model.Announcement
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.InstanceDocument
import com.sedsoftware.tackle.domain.model.PublicFeedAccess
import com.sedsoftware.tackle.network.mapper.AnnouncementMapper
import com.sedsoftware.tackle.network.mapper.InstanceMapper
import com.sedsoftware.tackle.network.mapper.PublicFeedAccessMapper
import com.sedsoftware.tackle.network.response.AnnouncementResponse
import com.sedsoftware.tackle.network.response.InstanceDocumentResponse
import com.sedsoftware.tackle.network.response.InstanceResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.appendPathSegments
import kotlinx.serialization.json.JsonElement

internal abstract class TackleInstanceApi(
    domainProvider: () -> String,
    tokenProvider: () -> String,
) : TackleAlertsApi(domainProvider, tokenProvider) {

    override suspend fun getServerInfo(): Instance =
        doRequest<InstanceResponse, Instance>(
            requestUrl = "${requestHost()}/api/v2/instance",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = InstanceMapper::map,
        )

    override suspend fun publicFeedAccess(): PublicFeedAccess? {
        val instance = try {
            doRequest<JsonElement, JsonElement>(
                requestUrl = "${requestHost()}/api/v2/instance",
                requestMethod = HttpMethod.Get,
                authenticated = false,
                responseMapper = { it },
            )
        } catch (_: RemoteServerException) {
            // This optional, unauthenticated endpoint cannot invalidate the signed-in session.
            return null
        }
        return PublicFeedAccessMapper.map(instance) {
            doRequest<JsonElement, JsonElement>(
                requestUrl = "${requestHost()}/api/v1/accounts/verify_credentials",
                requestMethod = HttpMethod.Get,
                authenticated = true,
                responseMapper = { it },
            )
        }
    }

    override suspend fun getInstanceDocument(document: InstanceDocument): String? {
        val path = when (document) {
            InstanceDocument.EXTENDED_DESCRIPTION -> "extended_description"
            InstanceDocument.PRIVACY_POLICY -> "privacy_policy"
            InstanceDocument.TERMS_OF_SERVICE -> "terms_of_service"
        }
        return try {
            executeRequest(
                requestUrl = "${requestHost()}/api/v1/instance/$path",
                requestMethod = HttpMethod.Get,
                authenticated = true,
                responseMapper = { response ->
                    response.bodyAsText().takeIf { it.isNotBlank() }
                        ?.let { json.decodeFromString<InstanceDocumentResponse>(it).content }
                        ?.takeIf { it.isNotBlank() }
                },
            )
        } catch (error: RemoteServerException) {
            when (error.code) {
                HttpStatusCode.NotFound.value, HttpStatusCode.Gone.value,
                HttpStatusCode.MethodNotAllowed.value, HttpStatusCode.NotImplemented.value -> null
                else -> throw error
            }
        }
    }

    override suspend fun getAnnouncements(): List<Announcement> =
        doRequest<List<AnnouncementResponse>, List<Announcement>>(
            requestUrl = "${requestHost()}/api/v1/announcements",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = { it.map(AnnouncementMapper::map) },
        )

    override suspend fun dismissAnnouncement(id: String) =
        updateAnnouncement(HttpMethod.Post, id, "dismiss")

    override suspend fun addAnnouncementReaction(id: String, name: String) =
        updateAnnouncement(HttpMethod.Put, id, "reactions", name)

    override suspend fun removeAnnouncementReaction(id: String, name: String) =
        updateAnnouncement(HttpMethod.Delete, id, "reactions", name)

    private suspend fun updateAnnouncement(method: HttpMethod, vararg segments: String) {
        require(segments.none { it.isBlank() || it == "." || it == ".." })
        executeRequest(
            requestUrl = "${requestHost()}/api/v1/announcements",
            requestMethod = method,
            authenticated = true,
            responseMapper = { Unit },
        ) {
            url { appendPathSegments(segments.toList(), encodeSlash = true) }
        }
    }
}
