package com.sedsoftware.tackle.scheduled

import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.ScheduledStatus
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import com.sedsoftware.tackle.utils.DraftInput

interface ScheduledDetailsComponent {

    val model: Value<Model>

    fun current(): Boolean
    fun onReveal(post: ScheduledStatus, reveal: Boolean)
    fun onRetry()
    fun onEdit()
    fun onMenu()
    fun onCancelPost(menu: Panel.Menu)
    fun onDismiss(panel: Panel)
    fun onReschedule(picker: Panel.Picker, local: LocalDateTime)
    fun onDelete(confirmation: Panel.Confirm)
    fun onBack()

    // Each presentation is a single-use capability. Even reopening the same post
    // with the same fields must not reactivate an old confirmation callback.
    sealed interface Panel {
        class Menu : Panel
        class Picker(val zone: TimeZone) : Panel {
            val input = DraftInput()
        }
        class Confirm : Panel
    }

    data class Draft(val local: LocalDateTime, val zone: TimeZone)

    data class Model(
        val status: ScheduledStatus? = null,
        val loading: Boolean = false,
        val failed: Boolean = false,
        val gone: Boolean = false,
        val saving: Boolean = false,
        val invalidTime: Boolean = false,
        val panel: Panel? = null,
        val draft: Draft? = null,
        val deleting: Boolean = false,
        val revealed: Boolean = false,
    )
}
