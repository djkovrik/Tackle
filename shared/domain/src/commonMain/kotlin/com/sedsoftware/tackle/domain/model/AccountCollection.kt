package com.sedsoftware.tackle.domain.model

data class CollectionsPage(
    val collections: List<AccountCollection>,
    val nextOffset: Int?,
)

data class AccountCollection(
    val id: String,
    val accountId: String,
    val name: String,
    val description: String = "",
    val discoverable: Boolean = false,
    val sensitive: Boolean = false,
    val items: List<CollectionItem> = emptyList(),
    val accounts: List<Account> = emptyList(),
    val url: String = "",
)

data class CollectionDraft(
    val name: String,
    val description: String = "",
    val discoverable: Boolean = false,
    val sensitive: Boolean = false,
)

data class CollectionItem(
    val id: String,
    // The server withholds the account ID for rejected and revoked items.
    val accountId: String?,
    val state: String,
)

/** Effective permission from feature_approval.current_user. Missing or unknown policies deny inclusion. */
enum class FeatureApproval { AUTOMATIC, MANUAL, DENIED }
