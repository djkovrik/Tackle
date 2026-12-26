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

    suspend fun info(): Result<Instance> = request { getServerInfo() }

    suspend fun document(document: InstanceDocument): Result<String?> = request {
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

    fun reaction(row: Announcement, name: String): Change.Reaction? {
        if (!row.reactionsAllowed || name.isBlank()) return null
        val existing = row.reactions.firstOrNull { it.name == name }
        if (existing == null && name !in Announcement.quickReactions && name !in row.confirmedAdditions) return null
        return Change.Reaction(row.id, name, add = existing?.me != true && name !in row.confirmedAdditions)
    }

    suspend fun write(change: Change): Result<Unit> = request {
        when (change) {
            is Change.Read -> dismissAnnouncement(change.id)
            is Change.Reaction -> if (change.add) {
                addAnnouncementReaction(change.id, change.name)
            } else {
                removeAnnouncementReaction(change.id, change.name)
            }
        }
    }

    private suspend fun <T> request(operation: suspend InstanceApi.() -> T): Result<T> =
        withContext(session ?: EmptyCoroutineContext) {
            runCatching {
                check(isCurrent())
                api.operation()
            }
        }
}
