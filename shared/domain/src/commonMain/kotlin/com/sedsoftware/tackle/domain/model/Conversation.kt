package com.sedsoftware.tackle.domain.model

data class Conversation(
    val id: String,
    val unread: Boolean,
    val accounts: List<Account>,
    val lastStatus: Status?,
)

data class ConversationPage(
    val conversations: List<Conversation>,
    val nextMaxId: String?,
)
