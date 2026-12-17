package com.sedsoftware.tackle.profile

import com.sedsoftware.tackle.domain.model.EditableProfile
import com.sedsoftware.tackle.domain.model.PlatformFileWrapper
import com.sedsoftware.tackle.domain.model.ProfileImage
import com.sedsoftware.tackle.domain.model.ProfileUpdate

interface ProfileApi {
    data class Snapshot(
        val profile: EditableProfile,
        val canDelete: Boolean,
        val maxFields: Int?,
        val supportsCollections: Boolean,
    )

    suspend fun supportsCollections(): Boolean

    suspend fun loadEditor(): Snapshot
    suspend fun update(update: ProfileUpdate)
    suspend fun upload(image: ProfileImage, file: PlatformFileWrapper)
    suspend fun delete(image: ProfileImage)

    suspend fun loadApproval(): Boolean
    suspend fun saveApproval(locked: Boolean): Boolean
}
