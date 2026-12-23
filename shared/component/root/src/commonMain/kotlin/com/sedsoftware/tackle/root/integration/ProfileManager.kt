package com.sedsoftware.tackle.root.integration

import com.sedsoftware.tackle.domain.TackleException.RemoteServerException
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.SearchRequestBundle

internal class ProfileManager(private val api: AuthorizedApi, private val current: () -> Boolean = { true }) {
    suspend fun resolve(address: String, allowLocalSearch: Boolean = false): Account {
        val account = try {
            api.lookupAccount(address)
        } catch (error: RemoteServerException) {
            val remote = '@' in address
            val searchable = remote || allowLocalSearch
            if (!current() || error.code != NOT_FOUND || !searchable) throw error
            val request = SearchRequestBundle(query = address, type = "accounts", resolve = remote)
            api.search(request).accounts.firstOrNull { it.acct.equals(address, ignoreCase = true) } ?: throw error
        }
        return account.also { require(it.id.isNotBlank()) }
    }

    suspend fun endorse(address: String, existing: List<Account>): Account {
        val account = resolve(address, allowLocalSearch = true)
        if (existing.none { it.id == account.id }) api.setEndorsed(account.id, true)
        return account
    }

    suspend fun unendorse(id: String) = api.setEndorsed(id, false)

    private companion object {
        const val NOT_FOUND = 404
    }
}
