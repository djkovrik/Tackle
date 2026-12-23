package com.sedsoftware.tackle.root

import com.sedsoftware.tackle.domain.model.Relationship

enum class DetailAction { OPEN_NOTE, OPEN_ROW, REMOVE_FOLLOWER, DELETE_NOTE, BACK, CONFIRM }
enum class DetailPage { NOTE, DELETE, DISCARD, REMOVE }

data class ProfileDetail(
    val page: DetailPage,
    val draft: String = "",
    val fromRow: Boolean = false,
    val failed: Boolean = false,
    val checking: Boolean = false,
    val deleting: Boolean = false,
) {
    // Mastodon AccountNote.COMMENT_SIZE_LIMIT counts Unicode characters, not UTF-16 code units.
    val length: Int
        get() = draft.length - draft.indices.count { it > 0 && draft[it].isLowSurrogate() && draft[it - 1].isHighSurrogate() }

    fun canSave(saved: String): Boolean = draft != saved && when {
        draft.isBlank() -> saved.isNotEmpty()
        else -> length <= LIMIT
    }

    internal fun confirmedBy(relation: Relationship): Boolean =
        if (page == DetailPage.REMOVE) !relation.followedBy else relation.noteProvided && relation.note == if (deleting) "" else draft

    companion object {
        const val LIMIT = 2_000
    }
}

enum class DetailNotice { SAVED, DELETED, REMOVED }
