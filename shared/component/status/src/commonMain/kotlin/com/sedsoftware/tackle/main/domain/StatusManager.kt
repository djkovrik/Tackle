package com.sedsoftware.tackle.main.domain

import com.sedsoftware.tackle.domain.model.QuoteTarget
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.Poll
import com.sedsoftware.tackle.domain.model.ReplyTarget
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.Translation
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.main.StatusComponentGateways
import com.sedsoftware.tackle.main.model.StatusContextAction
import com.sedsoftware.tackle.main.model.previewDestination
import kotlinx.coroutines.CancellationException

internal fun Poll.hasSameChoices(other: Poll): Boolean =
    id == other.id && multiple == other.multiple && options.map { it.title } == other.options.map { it.title }

internal fun Status.mentionedAccountId(mention: String): String? {
    val acct = mention.removePrefix("@")
    val exact = mentions.firstOrNull { it.acct.equals(acct, ignoreCase = true) }
    val match = exact ?: mentions.singleOrNull { it.username.equals(acct, ignoreCase = true) }
    return match?.id?.takeIf { it.isNotBlank() }
}

internal class StatusManager(
    private val api: StatusComponentGateways.Api,
    private val tools: StatusComponentGateways.Tools,
    private val currentAccount: () -> Boolean = { true },
) {
    suspend fun delete(statusId: String, deleteMedia: Boolean): Result<Unit> = runCatching {
        check(currentAccount() && session.isCurrent())
        api.delete(statusId, deleteMedia)
    }

    suspend fun reconcile(id: String, owner: String): Result<Unit> = runCatching {
        check(currentAccount() && session.isCurrent())
        val fresh = api.readForDeletion(id)
        check(fresh.id == id && fresh.account.id == owner && fresh.reblog == null)
    }

    suspend fun translate(status: Status, cached: Translation? = null): Result<Translation> = runCatching {
        val target = tools.getCurrentLocale().languageCode
        check(canTranslate(status, target))
        cached?.takeIf { it.language.equals(target, ignoreCase = true) }
            ?: api.translate(status.id, target, status.mentions.associate { it.url to it.acct })
    }

    private suspend fun canTranslate(status: Status, target: String): Boolean {
        if (status.visibility != StatusVisibility.PUBLIC && status.visibility != StatusVisibility.UNLISTED) return false
        val source = status.language
        if (source.isBlank() || target.isBlank() || source.equals(target, ignoreCase = true)) return false
        return api.translationLanguages().entries.any { (language, targets) ->
            language.equals(source, ignoreCase = true) && targets.any { it.equals(target, ignoreCase = true) }
        }
    }

    val session = (api as? StatusSessionOwner)?.statusSession ?: StatusSession()
    val polls = (api as? PollSessionOwner)?.pollSession ?: PollSession()

    private fun Poll.withDeadlineOf(previous: Poll): Poll =
        if (expiresAtEpochMillis == null && previous.expiresAtEpochMillis != null && hasSameChoices(previous)) {
            copy(expiresAt = previous.expiresAt, expiresAtStr = previous.expiresAtStr, expiresAtEpochMillis = previous.expiresAtEpochMillis)
        } else this

    suspend fun refreshPoll(current: Poll): Result<Poll> = runCatching {
        val refreshed = api.getPoll(current.id).withDeadlineOf(current)
        check(refreshed.options.size >= 2 && refreshed.options.all { it.title.isNotBlank() })
        check(refreshed.id == current.id)
        // A stale response must not reopen a ballot or turn a confirmed vote into a draft.
        check(!current.voted || refreshed.voted)
        check(!current.isClosed || refreshed.isClosed)
        val sameChoices = current.hasSameChoices(refreshed)
        when {
            refreshed.voted && current.voted && sameChoices && refreshed.ownVotes.isEmpty() ->
                refreshed.copy(ownVotes = current.ownVotes)
            refreshed.voted -> refreshed
            sameChoices && refreshed.canSelect -> refreshed.copy(ownVotes = current.ownVotes)
            else -> refreshed.copy(ownVotes = emptyList())
        }
    }

    suspend fun vote(current: Poll): Result<Poll> = runCatching {
        require(current.canSubmit)
        val received = api.vote(current.id, current.ownVotes)
        check(received.id == current.id && received.voted)
        val response = if (received.options.isEmpty()) {
            received.copy(multiple = current.multiple, options = current.options.map { it.copy(votesCount = null) })
        } else received
        check(current.hasSameChoices(response) && response.voted)
        // own_votes is optional. Only reuse the submitted indices after explicit confirmation.
        response.copy(ownVotes = response.ownVotes.ifEmpty { current.ownVotes }).withDeadlineOf(current)
    }

    suspend fun favourite(statusId: String, favourite: Boolean): Result<Status> = runCatching {
        val response: Status = if (favourite) {
            api.favourite(statusId)
        } else {
            api.unfavourite(statusId)
        }

        return@runCatching response
    }

    suspend fun boost(statusId: String, boost: Boolean): Result<Status> = runCatching {
        val response = if (boost) {
            api.boost(statusId)
        } else {
            api.unboost(statusId)
        }

        return@runCatching response
    }

    suspend fun bookmark(statusId: String, bookmark: Boolean): Result<Status> = runCatching {
        val response = if (bookmark) {
            api.bookmark(statusId)
        } else {
            api.unbookmark(statusId)
        }

        return@runCatching response
    }

    suspend fun pin(statusId: String, pin: Boolean): Result<Status> = runCatching {
        val response = if (pin) {
            api.pin(statusId)
        } else {
            api.unpin(statusId)
        }

        return@runCatching response
    }

    suspend fun mute(statusId: String, mute: Boolean): Result<Status> = runCatching {
        val response = if (mute) {
            api.mute(statusId)
        } else {
            api.unmute(statusId)
        }

        return@runCatching response
    }

    fun share(title: String, url: String): Result<Unit> = runCatching {
        tools.shareUrl(title, url)
    }

    fun openUrl(url: String): Result<Unit> = runCatching {
        // Instance normalization strips @ paths and embedded query URLs from absolute links.
        tools.openUrl(requireNotNull(previewDestination(url)).url)
    }

    fun quoteTarget(status: Status): QuoteTarget? {
        val permission = status.quoteApproval?.currentUser
        if (permission !in listOf("automatic", "manual") || status.visibility >= StatusVisibility.DIRECT) return null
        return QuoteTarget(status.id, status.account.acct, status.visibility, permission == "manual")
    }

    private fun unavailableOnFailure(error: Throwable): Boolean {
        if (error is CancellationException) throw error
        if ((error as? TackleException)?.action == TackleException.Action.LOGOUT) throw error
        return false
    }

    suspend fun buildContextActions(
        status: Status,
        isOwn: Boolean,
        translated: Boolean,
        checkLanguages: Boolean = true,
    ): Result<List<StatusContextAction>> = runCatching {
        val currentLocale = tools.getCurrentLocale()
        val available = runCatching {
            checkLanguages && !translated && canTranslate(status, currentLocale.languageCode)
        }.getOrElse(::unavailableOnFailure)
        val quotesAvailable = status.quoteApproval != null && runCatching {
            api.supportsQuotes()
        }.getOrElse(::unavailableOnFailure)

        return@runCatching buildList {
            if (translated) {
                add(StatusContextAction.SHOW_ORIGINAL)
            } else if (available) {
                add(StatusContextAction.TRANSLATE)
            }

            if (quotesAvailable) {
                quoteTarget(status)?.let {
                    add(if (it.manual) StatusContextAction.REQUEST_QUOTE else StatusContextAction.QUOTE)
                }
                add(StatusContextAction.QUOTES)
            }
            add(StatusContextAction.FAVOURITED_BY)
            add(StatusContextAction.REBLOGGED_BY)

            if (isOwn) {
                add(StatusContextAction.EDIT)
                if (status.id.isNotBlank()) add(StatusContextAction.DELETE)

                if (status.pinned) {
                    add(StatusContextAction.UNPIN)
                } else {
                    add(StatusContextAction.PIN)
                }
            }

            if (status.bookmarked) {
                add(StatusContextAction.UNBOOKMARK)
            } else {
                add(StatusContextAction.BOOKMARK)
            }

            if (status.muted) {
                add(StatusContextAction.UNMUTE)
            } else {
                add(StatusContextAction.MUTE)
            }

            if (!isOwn && status.account.id.isNotBlank() && status.id.isNotBlank()) {
                add(StatusContextAction.REPORT)
            }
        }
    }
}

internal fun Status.replyTarget(ownId: String): ReplyTarget {
    val parent = reblog ?: this
    val recipients = buildList {
        if (parent.account.id != ownId) add(parent.account.acct)
        parent.mentions.filterNot { it.id == ownId }.forEach { add(it.acct) }
    }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }
    return ReplyTarget(parent.id, parent.account.acct, recipients, parent.visibility)
}
