package com.sedsoftware.tackle.editor.poll.integration

import com.arkivanov.decompose.value.MutableValue
import com.arkivanov.decompose.value.Value
import com.sedsoftware.tackle.domain.model.Instance.Config
import com.sedsoftware.tackle.editor.poll.EditorPollComponent
import com.sedsoftware.tackle.editor.poll.EditorPollComponent.Model
import com.sedsoftware.tackle.editor.poll.model.PollDuration
import com.sedsoftware.tackle.editor.poll.model.PollChoiceOption

class EditorPollComponentPreview(
    options: List<PollChoiceOption> = emptyList(),
    multiselectEnabled: Boolean = false,
    duration: PollDuration = PollDuration.FIVE_MINUTES,
    availableDurations: List<PollDuration> = listOf(duration),
    durationPickerVisible: Boolean = false,
    insertionAvailable: Boolean = false,
    deletionAvailable: Boolean = false,
    pollButtonAvailable: Boolean = true,
    pollContentVisible: Boolean = false,
    maxOptions: Int = 4,
    hideTotalsEnabled: Boolean = false,
) : EditorPollComponent {

    override val model: Value<Model> =
        MutableValue(
            Model(
                options = options,
                multiselectEnabled = multiselectEnabled,
                hideTotalsEnabled = hideTotalsEnabled,
                maxOptions = maxOptions,
                maxLength = 50,
                duration = duration,
                availableDurations = availableDurations,
                durationPickerVisible = durationPickerVisible,
                insertionAvailable = insertionAvailable,
                deletionAvailable = deletionAvailable,
                pollButtonAvailable = pollButtonAvailable,
                pollContentVisible = pollContentVisible,
            )
        )

    override fun onDurationPickerRequest(show: Boolean) = Unit
    override fun onDurationSelect(duration: PollDuration) = Unit
    override fun onMultiselectEnable(enabled: Boolean) = Unit
    override fun onHideTotalsEnable(enabled: Boolean) = Unit
    override fun onTextInput(id: String, text: String) = Unit
    override fun onAddPollOptionClick() = Unit
    override fun onDeletePollOptionClick(id: String) = Unit
    override fun changeComponentAvailability(available: Boolean) = Unit
    override fun toggleComponentVisibility() = Unit
    override fun updateInstanceConfig(config: Config) = Unit
}
