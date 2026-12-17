package com.sedsoftware.tackle.domain.model

import kotlinx.datetime.LocalDateTime

data class StatusEdit(
    val createdAt: LocalDateTime,
    val createdAtPretty: String,
    val content: String,
    val contentAsPlainText: String,
    val sensitive: Boolean = false,
    val spoilerText: String = "",
    val mediaAttachments: List<MediaAttachment> = emptyList(),
    val pollOptions: List<String> = emptyList(),
    val emojis: List<CustomEmoji> = emptyList(),
)
