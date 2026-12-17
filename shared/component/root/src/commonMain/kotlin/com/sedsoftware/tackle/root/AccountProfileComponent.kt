package com.sedsoftware.tackle.root

import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.Account

interface AccountProfileComponent {
    val model: Value<Model>
    fun onBack()
    fun onRetry()

    data class Model(
        val account: Account? = null,
        val bio: String = "",
        val loading: Boolean = true,
        val failed: Boolean = false,
    )
}
