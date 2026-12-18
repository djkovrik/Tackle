package com.sedsoftware.tackle.notifications

import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.AlertPolicy
import com.sedsoftware.tackle.domain.model.AlertRequest

interface AlertRequestsComponent {
    val model: Value<Model>

    fun onOpen()
    fun onRefresh()
    fun onLoadMore()
    fun onRetry()
    fun onPolicyOpen()
    fun onPolicyRefresh()
    fun onSavePolicy(policy: AlertPolicy)
    fun onAccountClick(id: String)
    fun onDetailsClick(id: String)
    fun onDetailsDismiss()
    fun onToggle(id: String)
    fun onDecision(id: String, accept: Boolean)
    fun onBatchDecision(accept: Boolean)
    fun onAccountBlocked(id: String)

    data class Model(
        val items: List<AlertRequest> = emptyList(),
        val selected: Set<String> = emptySet(),
        val detail: AlertRequest? = null,
        val loading: Boolean = false,
        val failed: Boolean = false,
        val hasMore: Boolean = false,
        val unsupported: Boolean = false,
        val policy: AlertPolicy? = null,
        val policyLoading: Boolean = false,
        val policyFailed: Boolean = false,
        val policyUnsupported: Boolean = false,
        val accepted: Boolean? = null,
        val merging: Boolean = false,
        val mergePending: Boolean = false,
    )
}
