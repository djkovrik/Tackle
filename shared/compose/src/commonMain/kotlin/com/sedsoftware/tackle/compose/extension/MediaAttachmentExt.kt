package com.sedsoftware.tackle.compose.extension

import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType

internal val MediaAttachment.displayRatio: Float
    get() = meta?.small?.aspect?.takeIf { it.isFinite() && it > 0f }
        ?: meta?.original?.aspect?.takeIf { it.isFinite() && it > 0f }
        ?: if (type == MediaAttachmentType.VIDEO) 16f / 9f else 1f
