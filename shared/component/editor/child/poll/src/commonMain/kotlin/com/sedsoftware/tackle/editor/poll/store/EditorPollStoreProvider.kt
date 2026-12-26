package com.sedsoftware.tackle.editor.poll.store

import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineExecutorFactory
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.editor.poll.domain.EditorPollManager
import com.sedsoftware.tackle.editor.poll.extension.applyInput
import com.sedsoftware.tackle.editor.poll.model.PollChoiceOption
import com.sedsoftware.tackle.editor.poll.model.PollDuration
import com.sedsoftware.tackle.editor.poll.store.EditorPollStore.Intent
import com.sedsoftware.tackle.editor.poll.store.EditorPollStore.State
import com.sedsoftware.tackle.domain.StoreCreate
import com.sedsoftware.tackle.utils.generateUUID
import kotlin.coroutines.CoroutineContext

internal class EditorPollStoreProvider(
    private val storeFactory: StoreFactory,
    private val manager: EditorPollManager,
    private val mainContext: CoroutineContext,
) {

    private val emptyPollOption: PollChoiceOption
        get() = PollChoiceOption(id = generateUUID(), text = "")

    @StoreCreate
    fun create(autoInit: Boolean = true): EditorPollStore =
        object : EditorPollStore, Store<Intent, State, Nothing> by storeFactory.create<Intent, Nothing, Msg, State, Nothing>(
            name = "EditorPollStore",
            initialState = State(),
            autoInit = autoInit,
            executorFactory = coroutineExecutorFactory(mainContext) {
                onIntent<Intent.UpdateInstanceConfig> {
                    dispatch(Msg.InstanceConfigAvailable(it.config, manager.getAvailableDurations(it.config)))
                }

                onIntent<Intent.OnDurationPickerRequested> { dispatch(Msg.DurationDialogVisibilityChanged(it.show)) }

                onIntent<Intent.OnDurationSelected> { dispatch(Msg.DurationSelected(it.duration)) }

                onIntent<Intent.OnMultiselectEnabled> { dispatch(Msg.MultiselectEnabled(it.enabled)) }

                onIntent<Intent.OnHideTotalsEnabled> { dispatch(Msg.HideTotalsEnabled(it.enabled)) }

                onIntent<Intent.ChangeComponentAvailability> { dispatch(Msg.ComponentAvailabilityChanged(it.available)) }

                onIntent<Intent.ToggleComponentVisibility> { dispatch(Msg.ComponentVisibilityToggled) }

                onIntent<Intent.OnTextInput> { dispatch(Msg.TextInput(it.id, it.text)) }

                onIntent<Intent.OnPollOptionAdded> { dispatch(Msg.PollOptionAdded) }

                onIntent<Intent.OnPollOptionDeleted> { dispatch(Msg.PollOptionDeleted(it.id)) }
            },
            reducer = { msg ->
                when (msg) {
                    is Msg.InstanceConfigAvailable -> {
                        val choices = options.ifEmpty { listOf(emptyPollOption, emptyPollOption) }
                        copy(
                            config = msg.config,
                            configLoaded = true,
                            options = choices,
                            availableDurations = msg.durations,
                            duration = duration.takeIf { it in msg.durations } ?: msg.durations.firstOrNull() ?: PollDuration.NOT_SELECTED,
                            durationEdited = durationEdited && duration in msg.durations,
                        )
                    }

                    is Msg.DurationDialogVisibilityChanged -> copy(durationPickerVisible = msg.visible)
                    is Msg.DurationSelected -> if (msg.duration in availableDurations && msg.duration != duration) {
                        copy(duration = msg.duration, durationEdited = msg.duration != availableDurations.first())
                    } else this
                    is Msg.MultiselectEnabled -> copy(multiselectEnabled = msg.enabled)
                    is Msg.HideTotalsEnabled -> copy(hideTotalsEnabled = msg.enabled)
                    is Msg.ComponentAvailabilityChanged -> copy(pollAvailable = msg.available)
                    Msg.ComponentVisibilityToggled -> if (pollVisible || canOpen) {
                        copy(pollVisible = !pollVisible, durationPickerVisible = false)
                    } else this
                    is Msg.TextInput -> copy(options = options.applyInput(msg.id, msg.text))
                    Msg.PollOptionAdded -> if (insertionAvailable) copy(options = options + emptyPollOption) else this
                    is Msg.PollOptionDeleted -> if (deletionAvailable) {
                        copy(options = options.filterNot { it.id == msg.id })
                    } else this
                }
            },
        ) {}

    sealed interface Msg {
        data class InstanceConfigAvailable(val config: Instance.Config, val durations: List<PollDuration>) : Msg
        data class DurationDialogVisibilityChanged(val visible: Boolean) : Msg
        data class DurationSelected(val duration: PollDuration) : Msg
        data class MultiselectEnabled(val enabled: Boolean) : Msg
        data class HideTotalsEnabled(val enabled: Boolean) : Msg
        data class ComponentAvailabilityChanged(val available: Boolean) : Msg
        data object ComponentVisibilityToggled : Msg
        data class TextInput(val id: String, val text: String) : Msg
        data object PollOptionAdded : Msg
        data class PollOptionDeleted(val id: String) : Msg
    }
}
