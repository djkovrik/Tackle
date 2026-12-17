package com.sedsoftware.tackle.utils.extension

import com.sedsoftware.tackle.domain.model.MediaAttachment

private val webAddress = Regex("""https?://[^\s/?#@\\:]+(?::\d+)?(?:[/?#][^\s\\]*)?""", RegexOption.IGNORE_CASE)

val MediaAttachment.openableUrl: String?
    get() = listOf(url, remoteUrl).firstOrNull { it.matches(webAddress) }
