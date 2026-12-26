package com.sedsoftware.tackle.domain.model

data class Relationship(
    val id: String,
    val following: Boolean = false,
    val requested: Boolean = false,
    val followedBy: Boolean = false,
    // Older servers do not report incoming requests in the relationship.
    val requestedBy: Boolean? = null,
    val note: String = "",
    val options: FollowOptions = FollowOptions(),
    // A missing field cannot acknowledge deletion of an existing note.
    val noteProvided: Boolean = true,
    val blocking: Boolean = false,
)

data class FollowOptions(
    val reblogs: Boolean = true,
    val notify: Boolean = false,
    val languages: List<String> = emptyList(),
)
