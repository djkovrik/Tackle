package com.sedsoftware.tackle.domain.model

data class Announcement(
    val id: String,
    val content: String,
    val read: Boolean,
    val reactions: List<AnnouncementReaction>,
    val reactionsAllowed: Boolean = true,
    // Acknowledged additions not yet present in server counters.
    val confirmedAdditions: Set<String> = emptySet(),
) {
    companion object {
        // Available add actions, never part of the server's reaction list or counts.
        val quickReactions: List<String> = listOf("👍", "❤️", "🎉")
    }
}

data class AnnouncementReaction(
    val name: String,
    val count: Int,
    val me: Boolean,
)
