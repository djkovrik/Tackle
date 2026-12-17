package com.sedsoftware.tackle.network.mapper

import com.sedsoftware.tackle.domain.model.EditableProfile
import com.sedsoftware.tackle.domain.model.ProfileField
import com.sedsoftware.tackle.network.response.EditableProfileResponse
import kotlinx.serialization.SerializationException

internal object EditableProfileMapper {
    fun map(response: EditableProfileResponse, modern: Boolean): EditableProfile {
        // CredentialAccount's top-level text contains HTML and must never be sent back to the server.
        val plain = if (modern) {
            if (response.note == null || response.fields == null) throw SerializationException("Missing profile text")
            EditableProfileResponse.Source(response.note, response.fields)
        } else {
            response.source ?: throw SerializationException("Missing credential source")
        }
        return EditableProfile(
            displayName = response.displayName,
            note = plain.note,
            fields = plain.fields.map { ProfileField(it.name, it.value) },
            discoverable = response.discoverable,
            avatar = response.avatar.orEmpty().withoutPlaceholder("avatars"),
            avatarStatic = (response.avatarStatic ?: response.avatar).orEmpty().withoutPlaceholder("avatars"),
            header = response.header.orEmpty().withoutPlaceholder("headers"),
        )
    }

    private fun String.withoutPlaceholder(folder: String): String =
        if (substringBefore('?').endsWith("/$folder/original/missing.png")) "" else this
}
