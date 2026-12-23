package com.sedsoftware.tackle.profile.preferences.integration

import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.profile.preferences.PreferencesComponent
import com.sedsoftware.tackle.profile.preferences.PreferencesComponent.Model

class PreferencesComponentPreview(model: Model) : PreferencesComponent {
    override val model: Value<Model> = MutableValue(model)
    override fun onRefresh() = Unit
    override fun onUseServerPreferencesChange(enabled: Boolean) = Unit
    override fun onCancelClear(confirmation: PreferencesComponent.Confirmation) = Unit
    override fun onConfirmClear(confirmation: PreferencesComponent.Confirmation) = Unit
    override fun onClearCache() = Unit
}
