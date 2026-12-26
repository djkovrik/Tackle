package com.sedsoftware.tackle.profile.preferences.store

import com.arkivanov.mvikotlin.core.store.Store
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.profile.preferences.PreferencesComponent.Confirmation
import com.sedsoftware.tackle.profile.preferences.PreferencesComponent.Model
import com.sedsoftware.tackle.profile.preferences.store.PreferencesStore.Intent

internal interface PreferencesStore : Store<Intent, Model, TackleException> {
    sealed interface Intent {
        data object Expire : Intent
        data object Refresh : Intent
        data class SetEnabled(val enabled: Boolean) : Intent
        data object RequestClear : Intent
        data class Cancel(val confirmation: Confirmation) : Intent
        data class Confirm(val confirmation: Confirmation) : Intent
    }
}
