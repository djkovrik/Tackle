package com.sedsoftware.tackle.quotes.domain

import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.quotes.QuotesGateway

internal class QuotesManager(
    private val gateway: QuotesGateway,
    private val statusId: String,
    private val ownId: String,
) {
    data class Permissions(val isOwn: Boolean, val canChangePolicy: Boolean, val policy: String?)

    suspend fun load(cursor: String?): Result<Pair<Permissions?, StatusPage>> = runCatching {
        val permissions = if (cursor == null) permissions(gateway.getStatus(statusId)) else null
        permissions to gateway.getQuotes(statusId, cursor)
    }

    suspend fun revoke(id: String): Result<Status> = runCatching {
        gateway.revokeQuote(statusId, id).also { check(it.id == id) }
    }

    suspend fun changePolicy(policy: String): Result<Status> = runCatching {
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
