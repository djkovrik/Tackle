package com.sedsoftware.tackle.profile.store

import com.arkivanov.mvikotlin.core.store.Store
import com.sedsoftware.tackle.profile.ProfileTabComponent.Approval

internal interface ApprovalStore : Store<ApprovalStore.Intent, Approval, Throwable> {
    sealed interface Intent {
        data class Change(val locked: Boolean) : Intent
        data object Retry : Intent
    }
}
