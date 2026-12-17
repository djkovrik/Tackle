package com.sedsoftware.tackle.domain.model

data class AccountPage(
    val items: List<Account>,
    val nextMaxId: String?,
)
