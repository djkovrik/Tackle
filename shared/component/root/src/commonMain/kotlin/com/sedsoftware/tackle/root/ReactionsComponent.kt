package com.sedsoftware.tackle.root

import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.Account
import com.sedsoftware.tackle.domain.model.type.ProfileSection

interface ReactionsComponent {
    val model: Value<Model>
    fun onBack()
    fun onRetry()
    fun onLoadMore()
    fun onAccountClick(id: String)

    data class Model(
        val reblogs: Boolean = false,
        val accounts: List<Account> = emptyList(),
        val loading: Boolean = true,
        val failed: Boolean = false,
        val hasMore: Boolean = false,
        val section: ProfileSection? = null,
    )
}
