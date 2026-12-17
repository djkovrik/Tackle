package com.sedsoftware.tackle.domain.model

data class EditableProfile(
    val displayName: String = "",
    val note: String = "",
    val fields: List<ProfileField> = emptyList(),
    val discoverable: Boolean? = null,
    val avatar: String = "",
    val header: String = "",
    val avatarStatic: String = avatar,
)

data class ProfileField(val name: String = "", val value: String = "")

enum class ProfileImage { AVATAR, HEADER }

/** Null leaves a setting untouched. An empty string or empty field list clears it. */
data class ProfileUpdate(
    val displayName: String? = null,
    val note: String? = null,
    val fields: List<ProfileField>? = null,
    val discoverable: Boolean? = null,
)
