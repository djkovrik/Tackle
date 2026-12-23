package com.sedsoftware.tackle.root

import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.ListCapabilities
import com.sedsoftware.tackle.domain.model.MastodonList
import com.sedsoftware.tackle.domain.model.params.ParamsList

interface ListsComponent {
    val model: Value<Model>
    fun onBack()
    fun onInvalidate()
    fun onToggleManage()
    fun onRetryRead(failureId: Long)
    fun onRetry()
    fun onSave(id: String?, params: ParamsList)
    fun onDelete(id: String)
    fun onOpen(id: String)
    fun onMembers(id: String)
    fun onLoadMore()
    fun onRemoveMember(accountId: String)
    fun onSetMembership(id: String, member: Boolean)

    data class Model(
        val loading: Boolean = true,
        val failed: Boolean = false,
        val busy: Boolean = false,
        val changeFailed: Boolean = false,
        val revision: Int = 0,
        val capabilities: ListCapabilities? = null,
        val lists: List<MastodonList> = emptyList(),
        val accountHandle: String? = null,
        val following: Boolean = false,
        val memberships: Set<String> = emptySet(),
        val selected: MastodonList? = null,
        val members: List<Account> = emptyList(),
        val hasMore: Boolean = false,
        val managing: Boolean = false,
        val failureId: Long = 0,
    )
}
