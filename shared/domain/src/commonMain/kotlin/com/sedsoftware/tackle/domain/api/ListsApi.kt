package com.sedsoftware.tackle.domain.api

import com.sedsoftware.tackle.domain.model.AccountPage
import com.sedsoftware.tackle.domain.model.MastodonList
import com.sedsoftware.tackle.domain.model.params.ParamsList

/** Mastodon 2.1+. Requires a user token with read:lists for reads and write:lists for changes. */
interface ListsApi {
    /** [View your lists](https://docs.joinmastodon.org/methods/lists/#get) */
    suspend fun getLists(): List<MastodonList>

    /** [View a list](https://docs.joinmastodon.org/methods/lists/#get-one) */
    suspend fun getList(id: String): MastodonList

    /** [Create a list](https://docs.joinmastodon.org/methods/lists/#create) */
    suspend fun createList(params: ParamsList): MastodonList

    /** [Update a list](https://docs.joinmastodon.org/methods/lists/#update) */
    suspend fun updateList(id: String, params: ParamsList): MastodonList

    /** [Delete a list](https://docs.joinmastodon.org/methods/lists/#delete) */
    suspend fun deleteList(id: String)

    /** [View list members](https://docs.joinmastodon.org/methods/lists/#accounts) */
    suspend fun getListAccounts(id: String, maxId: String? = null): AccountPage

    /** [Add followed accounts](https://docs.joinmastodon.org/methods/lists/#accounts-add) */
    suspend fun addListAccounts(id: String, accountIds: List<String>)

    /** [Remove accounts](https://docs.joinmastodon.org/methods/lists/#accounts-remove) */
    suspend fun removeListAccounts(id: String, accountIds: List<String>)

    /** [Get lists containing this account](https://docs.joinmastodon.org/methods/accounts/#lists) */
    suspend fun getAccountLists(accountId: String): List<MastodonList>
}
