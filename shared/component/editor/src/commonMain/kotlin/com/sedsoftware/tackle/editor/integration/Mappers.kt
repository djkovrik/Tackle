package com.sedsoftware.tackle.editor.integration

import com.sedsoftware.tackle.editor.EditorComponent.Model
import com.sedsoftware.tackle.editor.store.EditorStore.State

internal val stateToModel: (State) -> Model = {
    Model(
        statusText = it.statusText,
        textRevision = it.textRevision,
        statusTextSelection = it.statusTextSelection,
        statusCharactersLimit = it.statusCharactersLimit,
        publicDomain = it.instanceInfo.domain,
        statusCharactersLeft = it.statusCharactersLeft,
        insertionOverflow = it.insertionOverflow,
        suggestions = if (it.sendingActive) emptyList() else it.suggestions,
        scheduleRequest = it.scheduleRequest,
        schedule = it.schedule,
        sending = it.sendingActive,
        instanceInfoLoaded = it.instanceInfoLoaded,
        quotesSupported = it.quotesSupported,
        policySelected = it.policySelected,
        quoteApprovalPolicy = if (it.quotesSupported) it.quoteApprovalPolicy else null,
    )
}
