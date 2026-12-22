package com.sedsoftware.tackle.quotes.domain

import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.QuoteState
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.domain.model.StatusQuote
import com.sedsoftware.tackle.domain.model.isHiddenIn
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.quotes.QuotesComponent.Failure
import com.sedsoftware.tackle.quotes.QuotesGateway
import kotlinx.coroutines.withContext

internal class QuotesManager(
    private val gateway: QuotesGateway,
    val statusId: String,
    private val session: QuotesSession,
    private val ownId: String,
) {
    data class Permissions(val isOwn: Boolean, val canChangePolicy: Boolean, val policy: String?)

    suspend fun load(cursor: String?): Result<Pair<Permissions?, StatusPage>> = runCatching {
        val permissions = if (cursor == null) permissions(gateway.getStatus(statusId)) else null
        permissions to gateway.getQuotes(statusId, cursor)
    }

    class Outcome(
        val post: Status? = null,
        val original: Status? = null,
        val failure: Failure? = null,
        val error: Throwable? = null,
        val lostOwnership: Boolean = false,
        val invalidTarget: Boolean = false,
    )

    suspend fun revoke(
        row: Status,
        reconcile: Boolean,
        active: () -> Boolean,
        observed: suspend (Status) -> Unit,
    ): Outcome {
        var sent = false
        return runCatching {
            val original = read(statusId)
            if (!permissions(original).isOwn) return Outcome(lostOwnership = true)
            val latest = read(row.id)
            if (latest.id == row.id) observed(latest)
            when {
                !latest.matches(row) || latest.isHiddenIn(FilterContext.THREAD) -> Outcome(invalidTarget = true)
                latest.quote?.state == QuoteState.REVOKED -> success(latest, original)
                !latest.quotesOriginal() -> Outcome(invalidTarget = true)
                // Verification after a lost response never writes.
                reconcile -> Outcome(failure = Failure(row.id, false, row.account.id, row.account.acct))
                else -> send(row, original, active) { sent = true }
            }
        }.getOrElse { error ->
            if (error !is Exception) throw error
            val code = (error as? TackleException.RemoteServerException)?.code
            val uncertain = reconcile || (sent && code !in REJECTED)
            Outcome(failure = Failure(row.id, uncertain, row.account.id, row.account.acct), error = error)
        }
    }

    private suspend fun send(row: Status, original: Status, active: () -> Boolean, onSend: () -> Unit): Outcome {
        val post = withContext(session.request(statusId)) {
            if (!active() || !session.current()) return@withContext null
            onSend()
            gateway.revokeQuote(statusId, row.id)
        } ?: return Outcome()
        check(post.matches(row) && post.quote?.state == QuoteState.REVOKED)
        val refresh = runCatching { read(statusId) }
        val fallback = original.copy(quotesCount = (original.quotesCount - 1).coerceAtLeast(0))
        val refreshed = refresh.getOrNull()?.takeIf { it.id == statusId && it.account.id == ownId }
        return success(post, refreshed ?: fallback, refresh.exceptionOrNull())
    }

    private suspend fun read(id: String) = withContext(session.request(id)) { gateway.getStatus(id) }

    private fun success(post: Status, original: Status, error: Throwable? = null) =
        Outcome(post.copy(quote = StatusQuote(QuoteState.REVOKED)), original, error = error)

    private fun Status.matches(row: Status) =
        id == row.id && account.id == row.account.id && account.acct == row.account.acct && reblog == null

    private fun Status.quotesOriginal(): Boolean {
        val reference = quote ?: return false
        return reference.state == QuoteState.ACCEPTED && (reference.quotedStatus?.id ?: reference.quotedStatusId) == statusId &&
            (reference.quotedStatusId == null || reference.quotedStatusId == statusId)
    }

    private companion object {
        val REJECTED = setOf(400, 401, 403, 404, 422, 429)
    }

    suspend fun changePolicy(policy: String): Result<Status> = runCatching {
        check(permissions(gateway.getStatus(statusId)).canChangePolicy && session.current())
        gateway.updateQuotePolicy(statusId, policy).also { check(it.id == statusId) }
    }

    fun permissions(status: Status): Permissions {
        check(status.id == statusId)
        val owner = ownId.isNotBlank() && status.account.id == ownId
        val editable = status.visibility == StatusVisibility.PUBLIC || status.visibility == StatusVisibility.UNLISTED
        val approval = status.quoteApproval
        val policy = when {
            approval == null || approval.manual.isNotEmpty() -> null
            approval.automatic.isEmpty() -> "nobody"
            else -> approval.automatic.singleOrNull()?.takeIf { it == "public" || it == "followers" }
        }
        return Permissions(owner, owner && editable, policy)
    }
}
