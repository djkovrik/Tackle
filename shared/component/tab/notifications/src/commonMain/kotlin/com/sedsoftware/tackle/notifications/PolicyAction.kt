package com.sedsoftware.tackle.notifications

import com.sedsoftware.tackle.domain.model.AlertPolicy
import com.sedsoftware.tackle.domain.model.AlertRule

enum class PolicyExit { BACK, REFRESH }

enum class PolicyField(val key: String) {
    NOT_FOLLOWING("notFollowing"),
    NOT_FOLLOWERS("notFollowers"),
    NEW_ACCOUNTS("newAccounts"),
    PRIVATE_MENTIONS("privateMentions"),
    LIMITED_ACCOUNTS("limitedAccounts");

    fun value(policy: AlertPolicy): AlertRule = when (this) {
        NOT_FOLLOWING -> policy.notFollowing
        NOT_FOLLOWERS -> policy.notFollowers
        NEW_ACCOUNTS -> policy.newAccounts
        PRIVATE_MENTIONS -> policy.privateMentions
        LIMITED_ACCOUNTS -> policy.limitedAccounts
    }

    fun edit(policy: AlertPolicy, rule: AlertRule): AlertPolicy = when (this) {
        NOT_FOLLOWING -> policy.copy(notFollowing = rule)
        NOT_FOLLOWERS -> policy.copy(notFollowers = rule)
        NEW_ACCOUNTS -> policy.copy(newAccounts = rule)
        PRIVATE_MENTIONS -> policy.copy(privateMentions = rule)
        LIMITED_ACCOUNTS -> policy.copy(limitedAccounts = rule)
    }
}

sealed interface PolicyAction {
    data class Open(val field: PolicyField) : PolicyAction
    data class Choose(val rule: AlertRule) : PolicyAction
    data object Cancel : PolicyAction
    data object Back : PolicyAction
    data object Discard : PolicyAction
    data object Refresh : PolicyAction
    data object Check : PolicyAction
    data object Save : PolicyAction
}
