package com.sedsoftware.tackle.instance.domain

import com.sedsoftware.tackle.domain.api.InstanceApi
import com.sedsoftware.tackle.domain.api.PostRequest
import com.sedsoftware.tackle.domain.model.Announcement
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.InstanceDocument
import kotlinx.coroutines.withContext
import kotlin.coroutines.EmptyCoroutineContext

internal class InstanceManager(
    private val api: InstanceApi,
    private val initial: suspend () -> Instance?,
    private val sessionActive: () -> Boolean,
    private val session: PostRequest? = null,
) {
    fun isCurrent(): Boolean = sessionActive()

    suspend fun cached(): Instance? = request { initial() }.getOrNull()

    suspend fun info(): Result<Instance> = overview { getServerInfo() }

    suspend fun document(document: InstanceDocument): Result<String?> = overview {
        getInstanceDocument(document)?.takeIf(String::isNotBlank)
    }

    suspend fun announcements(): Result<List<Announcement>> = request {
        getAnnouncements().distinctBy { it.id }
    }

    sealed interface Change {
        val id: String

        data class Read(override val id: String) : Change
        data class Reaction(override val id: String, val name: String, val add: Boolean) : Change
    }

    fun reaction(row: Announcement, name: String): Change.Reaction? =
        if (row.reactionsAllowed && name.isNotBlank()) Change.Reaction(row.id, name, !row.reacted(name)) else null

    suspend fun write(change: Change, retry: Boolean): Result<Unit> = request {
        // A lost response may already have applied the write. Reconcile the original target, never toggle on retry.
        if (retry) {
            val current = getAnnouncements().firstOrNull { it.id == change.id } ?: return@request
            if (!current.needs(change)) return@request
            check(isCurrent())
        }
        when (change) {
            is Change.Read -> dismissAnnouncement(change.id)
            is Change.Reaction -> if (change.add) {
                addAnnouncementReaction(change.id, change.name)
            } else {
                removeAnnouncementReaction(change.id, change.name)
            }
        }
    }

    private fun Announcement.needs(change: Change): Boolean = when (change) {
        is Change.Read -> !read
        is Change.Reaction -> reactionsAllowed && reacted(change.name) != change.add
    }

    private fun Announcement.reacted(name: String): Boolean = reactions.any { it.name == name && it.me }

    private suspend fun <T> overview(operation: suspend InstanceApi.() -> T): Result<T> =
        withContext(session ?: EmptyCoroutineContext) { request(operation) }

    private suspend fun <T> request(operation: suspend InstanceApi.() -> T): Result<T> = runCatching {
        check(isCurrent())
        api.operation()
    }
}
