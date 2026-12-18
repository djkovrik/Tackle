package com.sedsoftware.tackle.domain.api

import com.sedsoftware.tackle.domain.model.Conversation
import com.sedsoftware.tackle.domain.model.ConversationPage

/** Direct conversations, available since Mastodon 2.6. */
interface ConversationsApi {
    /** [List conversations](https://docs.joinmastodon.org/methods/conversations/#get), read:statuses. Use the Link cursor for older items. */
    suspend fun conversations(maxId: String? = null): ConversationPage

    /** [Mark as read](https://docs.joinmastodon.org/methods/conversations/#read), write:conversations. */
    suspend fun readConversation(id: String): Conversation

    /** [Remove from the inbox](https://docs.joinmastodon.org/methods/conversations/#delete), write:conversations. Keeps the statuses. */
    suspend fun deleteConversation(id: String)
}
