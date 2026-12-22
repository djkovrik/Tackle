package com.sedsoftware.tackle.editor.poll.integration

import com.sedsoftware.tackle.editor.poll.EditorPollComponent.Model
import com.sedsoftware.tackle.editor.poll.store.EditorPollStore.State

internal val stateToModel: (State) -> Model = {
    Model(
        options = it.options,
        multiselectEnabled = it.multiselectEnabled,
        hideTotalsEnabled = it.hideTotalsEnabled,
        duration = it.duration,
        durationEdited = it.durationEdited,
        availableDurations = it.availableDurations,
        durationPickerVisible = it.durationPickerVisible,
        insertionAvailable = it.insertionAvailable,
        deletionAvailable = it.deletionAvailable,
        pollButtonAvailable = it.pollVisible || it.canOpen,
        maxOptions = it.config.polls.maxOptions,
        maxLength = it.config.polls.maxCharactersPerOption,
        pollContentVisible = it.pollVisible,
    )
}
