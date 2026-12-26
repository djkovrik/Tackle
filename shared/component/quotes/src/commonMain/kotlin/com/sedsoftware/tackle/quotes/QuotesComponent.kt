package com.sedsoftware.tackle.quotes

import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.QuoteState
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.StatusPage
import com.sedsoftware.tackle.domain.model.activeFilters
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.FilterContext

interface QuotesGateway {
    suspend fun getStatus(id: String): Status
    suspend fun getQuotes(id: String, maxId: String?): StatusPage
    suspend fun revokeQuote(id: String, quotingStatusId: String): Status
    suspend fun updateQuotePolicy(id: String, policy: String): Status
}

interface QuotesComponent {
    val model: Value<Model>
    fun refreshAfterSafetyChange()
    fun updateStatus(status: Status)
    fun onBack()
    fun onRetry()
    fun onLoadMore()
    fun onStatusClick(id: String)
    fun onRevoke(id: String)
    fun onConfirmRevoke(confirmation: QuotesComponent.Confirmation)
    fun onDismissRevoke(confirmation: QuotesComponent.Confirmation)
    fun onRetryRevoke(failure: Failure)
    fun onPolicyChange(policy: String)

    // One-shot identities. Callbacks from an earlier dialog cannot confirm a later one.
    class Confirmation(val id: String)
    class Failure(
        val id: String,
        val uncertain: Boolean,
        internal val author: String? = null,
        internal val acct: String? = null,
    )

    data class Model(
        val statuses: List<Status> = emptyList(),
        val loading: Boolean = true,
        val failed: Boolean = false,
        val hasMore: Boolean = false,
        val isOwn: Boolean = false,
        val canChangePolicy: Boolean = false,
        val policy: String? = null,
        val confirmation: Confirmation? = null,
        val revokeFailures: Map<String, Failure> = emptyMap(),
        val originalId: String? = null,
        val blockedIds: Set<String> = emptySet(),
        val busyIds: Set<String> = emptySet(),
        val saving: Boolean = false,
    ) {
        fun canRevoke(status: Status): Boolean {
            val reference = status.quote
            val author = status.account
            val failure = revokeFailures[status.id]
            if (failure?.author != null && (failure.author != author.id || failure.acct != author.acct)) return false
            return isOwn && status.id !in blockedIds && status.reblog == null && author.id.isNotBlank() && author.acct.isNotBlank() &&
                (reference == null || reference.state == QuoteState.ACCEPTED &&
                    (originalId == null || (reference.quotedStatus?.id ?: reference.quotedStatusId) == originalId))
        }

        // These summaries contain no attachments. Media-only filters leave the text readable.
        fun warnsAboutText(status: Status): Boolean = status.activeFilters(FilterContext.THREAD).any {
            it.filter.filterAction == FilterAction.WARN || it.filter.filterAction == FilterAction.UNKNOWN
        }
    }
}
