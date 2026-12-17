package com.sedsoftware.tackle.network.response

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class EditableProfileResponse(
    @SerialName("display_name") val displayName: String,
    val note: String? = null,
    val fields: List<Field>? = null,
    val source: Source? = null,
    val discoverable: Boolean? = null,
    val avatar: String? = null,
    @SerialName("avatar_static") val avatarStatic: String? = null,
    val header: String? = null,
) {
    @Serializable
    data class Source(val note: String, val fields: List<Field>)

    @Serializable
    data class Field(val name: String, val value: String)
}
