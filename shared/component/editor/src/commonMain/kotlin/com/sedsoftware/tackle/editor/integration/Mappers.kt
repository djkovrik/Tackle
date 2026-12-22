package com.sedsoftware.tackle.editor.integration

import com.sedsoftware.tackle.editor.EditorComponent.Model
import com.sedsoftware.tackle.editor.store.EditorStore.State
import com.sedsoftware.tackle.utils.DateTimeUtils

internal val stateToModel: (State) -> Model = {
    Model(
        statusText = it.statusText,
        statusTextSelection = it.statusTextSelection,
        statusCharactersLimit = it.statusCharactersLimit,
        publicDomain = it.instanceInfo.domain,
        statusCharactersLeft = it.statusCharactersLeft,
        insertionOverflow = it.insertionOverflow,
        suggestions = if (it.sendingActive) emptyList() else it.suggestions,
        datePickerVisible = it.datePickerVisible,
        scheduledDate = it.scheduledDate,
        timePickerVisible = it.timePickerVisible,
        scheduledHour = it.scheduledHour,
        scheduledMinute = it.scheduledMinute,
        scheduledIn24hrFormat = it.scheduledIn24hFormat,
        scheduledDateLabel = DateTimeUtils.getDisplayingLabelFromPickers(it.scheduledDate, it.scheduledHour, it.scheduledMinute),
        sending = it.sendingActive,
        instanceInfoLoaded = it.instanceInfoLoaded,
        quotesSupported = it.quotesSupported,
        policySelected = it.policySelected,
        quoteApprovalPolicy = if (it.quotesSupported) it.quoteApprovalPolicy else null,
    )
}
