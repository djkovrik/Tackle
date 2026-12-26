package com.sedsoftware.tackle.notifications

import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.AlertPolicy
import com.sedsoftware.tackle.domain.model.AlertRequest

@Suppress("TooManyFunctions")
interface AlertRequestsComponent {
    val model: Value<Model>

    fun onOpen()
    fun onRefresh()
    fun onLoadMore()
    fun onRetry()
    fun onPolicyOpen()
    fun onPolicy(version: Long, action: PolicyAction)
    fun onAccountClick(id: String)
    fun onDetailsClick(id: String)
    fun onDetailsDismiss()
    fun onSelectMode(enabled: Boolean)
    fun onConfirm(confirmation: Confirmation)
    fun onCancel(confirmation: Confirmation)
    fun onToggle(id: String)
    fun onDecision(id: String, accept: Boolean)
    fun onBatchDecision(accept: Boolean)
    fun onAccountBlocked(id: String)

    // Each prompt has a unique identity even if the same IDs are selected again.
    class Confirmation(val ids: List<String>, val accept: Boolean, val batch: Boolean)

    data class Model(
        val items: List<AlertRequest> = emptyList(),
        val selected: Set<String> = emptySet(),
        val detail: AlertRequest? = null,
        val loading: Boolean = false,
        val responding: Boolean = false,
        val failed: Boolean = false,
        val hasMore: Boolean = false,
        val unsupported: Boolean = false,
        val policy: AlertPolicy? = null,
        val policyDraft: AlertPolicy? = null,
        val policyPicker: PolicyField? = null,
        val policyDiscard: PolicyExit? = null,
        val policyVersion: Long = 0L,
        val policyReconcile: Boolean = false,
        val policyReadFailed: Boolean = false,
        val policySaved: Boolean = false,
        val policyLoading: Boolean = false,
        val policyFailed: Boolean = false,
        val policyUnsupported: Boolean = false,
        val accepted: Boolean? = null,
        val merging: Boolean = false,
        val mergePending: Boolean = false,
        val selecting: Boolean = selected.isNotEmpty(),
        val confirmation: Confirmation? = null,
        val reconcile: Boolean = false,
        val revision: Long = 0L,
        val pageFailed: Boolean = false,
        val decisionCount: Int = 0,
    )
}
