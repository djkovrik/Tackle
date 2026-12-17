package com.sedsoftware.tackle.root.gateway

import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.quotes.QuotesGateway

internal class QuotesApi(private val api: AuthorizedApi) : QuotesGateway {
    override suspend fun getStatus(id: String) = api.getStatus(id)
    override suspend fun getQuotes(id: String, maxId: String?) = api.getQuotes(id, maxId)
    override suspend fun revokeQuote(id: String, quotingStatusId: String) = api.revokeQuote(id, quotingStatusId)
    override suspend fun updateQuotePolicy(id: String, policy: String) = api.updateQuotePolicy(id, policy)
}
