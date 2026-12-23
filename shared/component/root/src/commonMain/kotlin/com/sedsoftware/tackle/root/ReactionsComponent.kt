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
    fun onAdd(address: String, source: Model = model.value)
    fun onRemove(id: String, source: Model = model.value)
    fun onRetryChange(source: Model = model.value)
    fun onOpenAdd()
    fun onCancelAdd(source: Model = model.value)
    fun onEditDraft(text: String, source: Model = model.value)
    fun onCancelRemove(source: Model = model.value)
    fun onConfirmRemove(id: String, source: Model = model.value)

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
        val adding: Boolean = false,
        val draftToken: Any? = null,
        val draft: String = "",
        val removalId: String? = null,
        val failedAddition: String? = null,
        val checking: Boolean = false,
        // Keep successive failures observable even when the request finishes within a frame.
        val failureCount: Int = 0,
        val expired: Boolean = false,
        val localDomain: String = "",
        val returnRow: ReturnRow? = null,
    ) {
        val canChange: Boolean get() = !expired && !loading && !busy && (!failed || hasMore)
    }
}
