package com.sedsoftware.tackle.domain.model

data class Announcement(
    val id: String,
    val content: String,
    val read: Boolean,
    val reactions: List<AnnouncementReaction>,
    val reactionsAllowed: Boolean = true,
)

data class AnnouncementReaction(
    val name: String,
    val count: Int,
    val me: Boolean,
)
