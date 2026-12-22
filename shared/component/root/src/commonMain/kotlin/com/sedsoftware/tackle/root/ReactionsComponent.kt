package com.sedsoftware.tackle.root

import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.type.ProfileSection

interface ReactionsComponent {
    val model: Value<Model>
    fun onBack()
    fun onRetry()
    fun onLoadMore()
    fun onAccountClick(id: String, rowOffsetPx: Int? = null)
    fun onRowRestored(row: ReturnRow)
    fun onAdd(address: String)
    fun onRemove(id: String)
    fun onRetryChange()

    // One request per profile visit, even for two visits to the same row.
    class ReturnRow(val id: String, val offsetPx: Int)

    data class Model(
        val reblogs: Boolean = false,
        val accounts: List<Account> = emptyList(),
        val loading: Boolean = true,
        val failed: Boolean = false,
        val hasMore: Boolean = false,
        val section: ProfileSection? = null,
        val busy: Boolean = false,
        val changeFailed: Boolean = false,
        val successCount: Int = 0,
        val returnRow: ReturnRow? = null,
    ) {
        val canChange: Boolean get() = !loading && !busy && (!failed || hasMore)
    }
}
