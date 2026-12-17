package com.sedsoftware.tackle.root.integration

import com.sedsoftware.tackle.domain.TackleException.RemoteServerException
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.SearchRequestBundle

internal class ProfileManager(private val api: AuthorizedApi) {
    suspend fun resolve(address: String): Account {
        val account = try {
            api.lookupAccount(address)
        } catch (error: RemoteServerException) {
            if (error.code != NOT_FOUND || '@' !in address) throw error
            val request = SearchRequestBundle(query = address, type = "accounts", resolve = true)
            api.search(request).accounts.firstOrNull { it.acct.equals(address, ignoreCase = true) } ?: throw error
        }
        return account.also { require(it.id.isNotBlank()) }
    }

    private companion object {
        const val NOT_FOUND = 404
    }
}
