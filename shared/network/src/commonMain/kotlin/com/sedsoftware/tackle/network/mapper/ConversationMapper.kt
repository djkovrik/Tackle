package com.sedsoftware.tackle.network.mapper

import com.sedsoftware.tackle.domain.model.Conversation
import com.sedsoftware.tackle.network.response.ConversationResponse

internal object ConversationMapper {
    fun map(from: ConversationResponse): Conversation =
        Conversation(
            id = from.id,
            unread = from.unread,
            accounts = from.accounts.map(AccountMapper::map),
            lastStatus = from.lastStatus?.let(StatusMapper::map),
        )
}
