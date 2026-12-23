package com.sedsoftware.tackle.profile.safety.integration

import com.arkivanov.decompose.value.MutableValue
import com.sedsoftware.tackle.profile.safety.FiltersComponent
import com.sedsoftware.tackle.profile.safety.FiltersComponent.Draft
import com.sedsoftware.tackle.profile.safety.FiltersComponent.Model

class FiltersComponentPreview(state: Model = Model()) : FiltersComponent {
    override val model = MutableValue(state)
    override fun canNavigate() = true
    override fun onReload() = Unit
    override fun onOpen(id: String) = Unit
    override fun onEdit(draft: Draft) = Unit
    override fun onSave() = Unit
    override fun onDelete() = Unit
    override fun onRemoveKeyword(id: String) = Unit
    override fun onRemovePost(id: String) = Unit
    override fun onBack() = Unit
    override fun onDiscard(discard: Boolean) = Unit
}
