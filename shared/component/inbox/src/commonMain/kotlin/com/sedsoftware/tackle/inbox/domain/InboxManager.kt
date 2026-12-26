package com.sedsoftware.tackle.inbox.domain

import com.sedsoftware.tackle.domain.api.ConversationsApi
import com.sedsoftware.tackle.domain.api.PostRequest
import com.sedsoftware.tackle.domain.model.Conversation
import com.sedsoftware.tackle.domain.model.ConversationPage
import kotlinx.coroutines.flow.StateFlow
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext

internal class InboxManager(
    private val api: ConversationsApi,
    private val session: PostRequest? = null,
    private val revision: StateFlow<Long>? = null,
    private val blocked: Set<String> = emptySet(),
) {
    private val uncertainReads = mutableSetOf<String>()
    private val initialRevision = revision?.value
    val request: CoroutineContext = session ?: EmptyCoroutineContext

    fun isCurrent(): Boolean = revision?.value == initialRevision && session?.current?.invoke() != false

    fun visible(row: Conversation): Boolean =
        row.id.isNotBlank() && row.accounts.none { it.id in blocked || it.suspended } &&
            generateSequence(row.lastStatus) { it.reblog }.none { it.account.id in blocked || it.account.suspended }

    suspend fun load(cursor: String?): Result<ConversationPage> = runCatching {
        check(isCurrent())
        api.conversations(cursor)
    }

    suspend fun read(id: String, postId: String?): Result<Conversation> = runCatching {
        check(isCurrent())
        if (id in uncertainReads) {
            // A lost receipt can hide a committed read. Never mark a newer message by retrying.
            val row = lookup(id)
            if (!row.unread || row.lastStatus?.id != postId) {
                uncertainReads.remove(id)
                return@runCatching row
            }
        }
        check(isCurrent())
        uncertainReads.add(id)
        api.readConversation(id).also {
            check(it.id == id)
            uncertainReads.remove(id)
        }
    }

    private suspend fun lookup(id: String): Conversation {
        val visited = mutableSetOf<String>()
        var cursor: String? = null
        while (true) {
            check(isCurrent())
            val page = api.conversations(cursor)
            page.conversations.lastOrNull { it.id == id }?.let { return it }
            cursor = checkNotNull(page.nextMaxId)
            check(cursor.isNotBlank() && visited.add(cursor))
        }
    }

    suspend fun remove(id: String): Result<Unit> = runCatching {
        check(isCurrent())
        api.deleteConversation(id)
    }
}
