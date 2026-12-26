package com.sedsoftware.tackle.discover.discovery

import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.discover.discovery.DiscoveryComponent.Section.Directory

// Each opening has its own identity. A late modal dismissal must never close a newer draft.
class DirectoryEditor internal constructor(
    applied: Directory,
    private val initial: Directory,
    private val finish: (DirectoryEditor, Directory?) -> Unit,
) {
    private val state = MutableValue(applied)
    val draft: Value<Directory> = state

    fun local(value: Boolean) { state.value = state.value.copy(local = value) }
    fun active(value: Boolean) { state.value = state.value.copy(active = value) }
    fun reset() { state.value = initial }
    fun cancel() = finish(this, null)
    fun applyFilters() = finish(this, state.value)
}
