package com.sedsoftware.tackle.inbox.domain

import com.sedsoftware.tackle.domain.api.ConversationsApi
import com.sedsoftware.tackle.domain.model.Conversation
import com.sedsoftware.tackle.domain.model.ConversationPage

internal class InboxManager(private val api: ConversationsApi) {
    suspend fun load(cursor: String?): Result<ConversationPage> = runCatching { api.conversations(cursor) }

    suspend fun read(id: String): Result<Conversation> = runCatching { api.readConversation(id) }

    suspend fun remove(id: String): Result<Unit> = runCatching { api.deleteConversation(id) }
}
