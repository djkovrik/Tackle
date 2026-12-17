package com.sedsoftware.tackle.quotes

import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.StatusPage

interface QuotesGateway {
    suspend fun getStatus(id: String): Status
    suspend fun getQuotes(id: String, maxId: String?): StatusPage
    suspend fun revokeQuote(id: String, quotingStatusId: String): Status
    suspend fun updateQuotePolicy(id: String, policy: String): Status
}

interface QuotesComponent {
    val model: Value<Model>
    fun onBack()
    fun onRetry()
    fun onLoadMore()
    fun onStatusClick(id: String)
    fun onRevoke(id: String)
    fun onConfirmRevoke()
    fun onDismissRevoke()
    fun onPolicyChange(policy: String)

    data class Model(
        val statuses: List<Status> = emptyList(),
        val loading: Boolean = true,
        val failed: Boolean = false,
        val hasMore: Boolean = false,
        val isOwn: Boolean = false,
        val canChangePolicy: Boolean = false,
        val policy: String? = null,
        val revokingId: String? = null,
        val saving: Boolean = false,
    )
}
