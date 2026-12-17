package com.sedsoftware.tackle.editor.domain

import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.StatusUpdate
import com.sedsoftware.tackle.editor.EditGateway
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

internal class EditManager(
    private val api: EditGateway,
    private val now: () -> Instant = { Clock.System.now() },
) {

    suspend fun load(id: String): Result<Draft> = runCatching {
        val status = api.getStatus(id)
        check(status.id == id && status.reblog == null && api.ownId.isNotBlank() && status.account.id == api.ownId)
        val source = api.getStatusSource(id)
        check(source.id == id)
        Draft(
            status,
            StatusUpdate(
                text = source.text,
                spoilerText = source.spoilerText,
                sensitive = status.sensitive,
                mediaIds = status.mediaAttachments.map { it.id },
                poll = status.poll,
                language = status.language,
            ),
            minPollSeconds = if (status.poll == null) 0L else api.minPollSeconds(),
        )
    }

    suspend fun save(draft: Draft): Result<Status> = runCatching {
        check(draft.status.account.id == api.ownId)
        api.updateStatus(draft.status.id, draft.update).also { check(it.id == draft.status.id) }
    }

    fun pollLocked(draft: Draft): Boolean {
        val poll = draft.update.poll ?: return false
        val deadline = poll.expiresAtEpochMillis?.let(Instant::fromEpochMilliseconds)
            ?: poll.expiresAt.toInstant(TimeZone.currentSystemDefault())
        val minimum = draft.minPollSeconds.takeIf { it > 0 } ?: DEFAULT_MINIMUM_SECONDS
        return poll.expired || (deadline - now()).inWholeSeconds < minimum
    }

    data class Draft(val status: Status, val update: StatusUpdate, val minPollSeconds: Long)

    private companion object {
        const val DEFAULT_MINIMUM_SECONDS = 300L
    }
}
