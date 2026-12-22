package com.sedsoftware.tackle.utils.extension

import com.sedsoftware.tackle.domain.model.MediaAttachment

val MediaAttachment.openableUrl: String?
    get() = listOf(url, remoteUrl).firstOrNull { webDestination(it)?.url == it }
