package com.sedsoftware.tackle.editor.extension

import com.sedsoftware.tackle.domain.model.NewStatusBundle

internal val NewStatusBundle.hasScheduledDate: Boolean
    get() = scheduledAt != null
