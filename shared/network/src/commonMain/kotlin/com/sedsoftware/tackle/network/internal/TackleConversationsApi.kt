package com.sedsoftware.tackle.network.internal

import com.sedsoftware.tackle.domain.model.Conversation
import com.sedsoftware.tackle.domain.model.ConversationPage
import com.sedsoftware.tackle.network.mapper.ConversationMapper
import com.sedsoftware.tackle.network.response.ConversationResponse
import io.ktor.http.HttpMethod
import io.ktor.http.appendPathSegments

internal abstract class TackleConversationsApi(
    domainProvider: () -> String,
    tokenProvider: () -> String,
) : TackleListsApi(domainProvider, tokenProvider) {

    override suspend fun conversations(maxId: String?): ConversationPage =
        doRequestWithHeaders<List<ConversationResponse>, ConversationPage>(
            requestUrl = "${requestHost()}/api/v1/conversations",
            requestMethod = HttpMethod.Get,
            authenticated = true,
            responseMapper = { items, headers ->
                ConversationPage(items.map(ConversationMapper::map), headers.nextMaxId())
            },
        ) {
            url { maxId?.let { parameters.append("max_id", it) } }
        }

    override suspend fun readConversation(id: String): Conversation =
        doRequest<ConversationResponse, Conversation>(
            requestUrl = "${requestHost()}/api/v1/conversations",
            requestMethod = HttpMethod.Post,
            authenticated = true,
            responseMapper = ConversationMapper::map,
        ) {
            url { appendPathSegments(id, "read", encodeSlash = true) }
        }

    override suspend fun deleteConversation(id: String) =
        executeRequest(
            requestUrl = "${requestHost()}/api/v1/conversations",
            requestMethod = HttpMethod.Delete,
            authenticated = true,
            responseMapper = { Unit },
        ) {
            url { appendPathSegments(id, encodeSlash = true) }
        }
}
