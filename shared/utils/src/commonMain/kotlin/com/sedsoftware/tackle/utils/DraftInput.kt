package com.sedsoftware.tackle.utils

import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value

// An incomplete picker value may have no domain representation. Keep only its
// relation to the baseline. Even a second invalid edit invalidates prior consent.
class DraftInput {
    class Revision(val changed: Boolean? = null)

    private val current = MutableValue(Revision())
    val revision: Value<Revision> = current

    fun update(changed: Boolean) {
        current.value = Revision(changed)
    }
}
