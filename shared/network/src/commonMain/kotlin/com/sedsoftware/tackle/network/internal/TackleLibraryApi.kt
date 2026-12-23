package com.sedsoftware.tackle.network.internal

import com.sedsoftware.tackle.domain.model.Marker
import com.sedsoftware.tackle.domain.model.MarkerTimeline
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.domain.model.params.ParamsPagination
import com.sedsoftware.tackle.network.mapper.StatusListMapper
import com.sedsoftware.tackle.network.response.MarkerResponse
import com.sedsoftware.tackle.network.response.StatusResponse
import io.ktor.client.request.forms.FormDataContent
import io.ktor.client.request.setBody
import io.ktor.http.Headers
import io.ktor.http.HttpMethod
import io.ktor.http.parametersOf
import kotlinx.serialization.SerializationException

internal abstract class TackleLibraryApi(
    domainProvider: () -> String,
    tokenProvider: () -> String,
) : TackleSocialApi(domainProvider, tokenProvider) {

    override suspend fun favourites(pagination: ParamsPagination): StatusPage =
        savedStatuses("favourites", pagination)

    override suspend fun bookmarks(pagination: ParamsPagination): StatusPage =
        savedStatuses("bookmarks", pagination)

    private suspend fun savedStatuses(path: String, pagination: ParamsPagination): StatusPage =
        doRequestWithHeaders<List<StatusResponse>, StatusPage>(
            requestUrl = "$instanceUrl/api/v1/$path",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = ::mapStatusPage,
        ) {
            url {
                pagination.maxId?.let { parameters.append("max_id", it) }
                pagination.minId?.let { parameters.append("min_id", it) }
                pagination.sinceId?.let { parameters.append("since_id", it) }
                pagination.limit?.let { parameters.append("limit", it.toString()) }
            }
        }

    protected fun mapStatusPage(statuses: List<StatusResponse>, headers: Headers): StatusPage =
        StatusPage(
            items = StatusListMapper.map(statuses),
            nextMaxId = headers.nextMaxId(),
            prevMinId = headers.prevMinId(),
        )

    override suspend fun getMarker(timeline: MarkerTimeline): Marker? =
        doRequest<Map<String, MarkerResponse>, Marker?>(
            requestUrl = "${requestHost()}/api/v1/markers",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = { markers -> markers[timeline.name.lowercase()]?.toMarker() },
        ) {
            url { parameters.append("timeline[]", timeline.name.lowercase()) }
        }

    override suspend fun saveMarker(timeline: MarkerTimeline, lastReadId: String): Marker =
        doRequest<Map<String, MarkerResponse>, Marker>(
            requestUrl = "${requestHost()}/api/v1/markers",
            requestMethod = HttpMethod.Post,
            authenticated = true,
            responseMapper = { markers ->
                markers[timeline.name.lowercase()]?.toMarker() ?: throw SerializationException("Missing saved marker")
            },
        ) {
            setBody(FormDataContent(parametersOf("${timeline.name.lowercase()}[last_read_id]", lastReadId)))
        }

    private fun MarkerResponse.toMarker(): Marker {
        if (lastReadId.isBlank()) throw SerializationException("Missing last read ID")
        return Marker(lastReadId = lastReadId, version = version)
    }
}
