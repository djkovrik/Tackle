package com.sedsoftware.tackle.editor.domain

import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.Poll
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.StatusSource
import com.sedsoftware.tackle.domain.model.StatusUpdate
import com.sedsoftware.tackle.editor.EditGateway
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

internal class EditManager(
    private val api: EditGateway,
    private val now: () -> Instant = { Clock.System.now() },
) {
    private val owner = api.ownId
    private val invalidated = MutableStateFlow(false)
    private val closedPoll = MutableStateFlow(false)

    fun closePoll() {
        closedPoll.value = true
    }

    val current: Boolean get() = !invalidated.value && api.sessionValid && owner.isNotBlank() && owner == api.ownId

    fun invalidate() {
        invalidated.value = true
        api.invalidateSource()
    }

    suspend fun load(id: String): Result<Draft> = runCatching {
        val status = ownedPost(id)
        val source = source(id)
        val limits = api.limits()
        requireSource(current)
        Draft(
            status = status,
            source = source,
            update = StatusUpdate(
                text = source.text,
                spoilerText = source.spoilerText,
                sensitive = status.sensitive,
                mediaIds = status.mediaAttachments.map { it.id },
                poll = status.poll,
                language = status.language,
            ),
            minPollSeconds = limits.minPollSeconds,
            limit = limits.maxCharacters,
            reservedPerUrl = limits.reservedPerUrl,
        )
    }

    private suspend fun ownedPost(id: String): Status {
        requireSource(current && id.isNotBlank())
        return api.getStatus(id).also { requireSource(current && it.isOriginal(id)) }
    }

    private fun Status.isOriginal(id: String) = this.id == id && reblog == null && account.id == owner

    private suspend fun source(id: String): StatusSource =
        api.getStatusSource(id).also { requireSource(current && it.id == id) }

    suspend fun save(draft: Draft): Result<Status> = runCatching {
        val id = draft.status.id
        val latest = ownedPost(id)
        requireSource(draft.matches(latest) && source(id) == draft.source)
        if (latest.poll?.expired == true || pollLocked(draft)) throw PollClosed()
        requireSource(current)
        api.updateStatus(id, draft.update).also { requireSource(current && it.isOriginal(id)) }
    }

    private fun requireSource(valid: Boolean) {
        if (!valid) throw SourceUnavailable()
    }

    fun unavailable(error: Throwable): Boolean =
        !current || error is SourceUnavailable || (error as? TackleException.RemoteServerException)?.code in unavailableCodes

    fun pollLocked(draft: Draft): Boolean {
        val poll = draft.update.poll ?: return false
        val deadline = poll.expiresAtEpochMillis?.let(Instant::fromEpochMilliseconds)
            ?: poll.expiresAt.toInstant(TimeZone.currentSystemDefault())
        val minimum = draft.minPollSeconds.takeIf { it > 0 } ?: DEFAULT_MINIMUM_SECONDS
        return closedPoll.value || poll.expired || (deadline - now()).inWholeSeconds < minimum
    }

    class PollClosed : Exception()
    private class SourceUnavailable : Exception()

    data class Draft(
        val status: Status,
        val source: StatusSource,
        val update: StatusUpdate,
        val minPollSeconds: Long,
        val limit: Int,
        val reservedPerUrl: Int,
    ) {
        val remaining = limit.takeIf { it >= 0 }?.let {
            remainingCharacters(update.text, update.spoilerText, it, reservedPerUrl)
        }

        // Counts, voters and relative timestamps can change without an edit.
        fun matches(other: Status): Boolean = with(status) {
            id == other.id && account.id == other.account.id && other.reblog == null &&
                editedAt == other.editedAt && content == other.content && spoilerText == other.spoilerText &&
                sensitive == other.sensitive && language == other.language &&
                mediaAttachments.map { it.id } == other.mediaAttachments.map { it.id } &&
                poll.sameDefinition(other.poll)
        }

        private fun Poll?.sameDefinition(other: Poll?): Boolean {
            if (this == null || other == null) return this == other
            return id == other.id && multiple == other.multiple && hideTotals == other.hideTotals &&
                expiresAtEpochMillis == other.expiresAtEpochMillis && expiresAt == other.expiresAt &&
                options.map { it.title } == other.options.map { it.title }
        }
    }

    private companion object {
        const val DEFAULT_MINIMUM_SECONDS = 300L
        val unavailableCodes = setOf(403, 404, 410)
    }
}
