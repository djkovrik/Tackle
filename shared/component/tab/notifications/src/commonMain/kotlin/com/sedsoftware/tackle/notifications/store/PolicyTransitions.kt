package com.sedsoftware.tackle.notifications.store

import com.sedsoftware.tackle.domain.TackleException.RemoteServerException
import com.sedsoftware.tackle.domain.model.AlertPolicy
import com.sedsoftware.tackle.notifications.AlertRequestsComponent.Model
import com.sedsoftware.tackle.notifications.PolicyAction
import com.sedsoftware.tackle.notifications.PolicyExit
import com.sedsoftware.tackle.notifications.PolicyField

// Invalidate callbacks even when a picker reopens on the same row or a draft returns to an earlier value.
internal fun Model.advancePolicy() = copy(policyVersion = policyVersion + 1)

internal fun Model.transition(action: PolicyAction): Model? {
    if (policyLoading) return null
    if (policyPicker != null || policyDiscard != null) {
        return modalTransition(action)
    }
    val editable = policy != null && !policyUnsupported && !policyReconcile && !policyReadFailed
    return when (action) {
        PolicyAction.Back -> copy(policyDiscard = policyDraft?.let { PolicyExit.BACK })
        PolicyAction.Check -> if (policyReconcile) {
            copy(policyLoading = true, policyFailed = false, policyUnsupported = false)
        } else null
        PolicyAction.Refresh -> if (policyDraft != null) {
            copy(policyDiscard = PolicyExit.REFRESH)
        } else {
            copy(policyLoading = true, policyFailed = false, policyUnsupported = false, policySaved = false)
        }
        is PolicyAction.Open -> if (editable) copy(policyPicker = action.field) else null
        PolicyAction.Save -> if (editable && policyDraft != null && policyDraft != policy) {
            copy(policyLoading = true, policyFailed = false)
        } else null
        else -> null
    }
}

private fun Model.modalTransition(action: PolicyAction): Model? {
    val closed = copy(policyPicker = null, policyDiscard = null)
    return when {
        action == PolicyAction.Cancel || action == PolicyAction.Back -> closed
        action == PolicyAction.Discard && policyDiscard != null -> closed.copy(
            policyDraft = null, policyFailed = policyReconcile || policyReadFailed,
            policyLoading = policyDiscard == PolicyExit.REFRESH,
        )
        action is PolicyAction.Choose && policyPicker != null && policy != null -> {
            val draft = policyPicker.edit(policyDraft ?: policy, action.rule)
            closed.copy(policyDraft = draft.takeUnless { it == policy }, policyFailed = false, policySaved = false)
        }
        else -> null
    }
}

internal fun Model.confirmPolicy(server: AlertPolicy, wrote: Boolean): Model {
    // Reapply only locally edited fields after a lost receipt. Never overwrite unrelated changes from the GET.
    val pending = if (policyReconcile && policy != null && policyDraft != null) {
        PolicyField.entries.fold(server) { result, field ->
            val desired = field.value(policyDraft)
            if (desired == field.value(policy)) result else field.edit(result, desired)
        }.takeUnless { it == server }
    } else null
    return advancePolicy().copy(
        policy = server, policyDraft = pending, policyLoading = false, policyReconcile = false,
        policyReadFailed = false, policyFailed = false, policyUnsupported = false,
        policySaved = wrote || (policyReconcile && policyDraft != null && pending == null),
    )
}

internal fun Model.failPolicy(error: Throwable, wrote: Boolean, unsupported: Boolean): Model {
    val rejected = error is RemoteServerException && error.code in setOf(400, 401, 403, 404, 405, 409, 422, 429)
    return advancePolicy().copy(
        policyLoading = false, policyFailed = !unsupported, policyUnsupported = unsupported,
        policyReadFailed = !wrote, policyReconcile = policyReconcile || (wrote && !rejected),
    )
}
