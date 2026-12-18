package com.sedsoftware.tackle.domain.model.type

sealed class Timeline {
    data object Home : Timeline()
    data object Favourites : Timeline()
    data object Bookmarks : Timeline()
    data class Public(val local: Boolean, val remote: Boolean = !local) : Timeline()
    data class HashTag(val hashtag: String) : Timeline()
    data class List(val listId: String) : Timeline()
    data class Account(val id: String, val section: ProfileSection, val tagged: String? = null) : Timeline()
}
