package com.sedsoftware.tackle.main.gateway

import com.sedsoftware.tackle.discover.collections.CollectionsComponent
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.TackleDatabase
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.PlatformFileWrapper
import com.sedsoftware.tackle.domain.model.ProfileImage
import com.sedsoftware.tackle.domain.model.ProfileUpdate
import com.sedsoftware.tackle.profile.ProfileApi
import kotlinx.coroutines.flow.first

internal class ProfileComponentApi(
    private val api: AuthorizedApi,
    private val database: TackleDatabase,
    private val settings: TackleSettings,
) : ProfileApi {
    override suspend fun supportsCollections(): Boolean = CollectionsComponent.supported(apiVersion())

    override suspend fun loadEditor(): ProfileApi.Snapshot {
        val server = instance()
        val profile = api.getEditableProfile(server?.config?.mastodonApiVersion)
        settings.ownAvatar = profile.avatarStatic
        return ProfileApi.Snapshot(
            profile = profile,
            canDelete = server?.supportsImageDeletion() == true,
            maxFields = server?.config?.accounts?.maxProfileFields,
            supportsCollections = CollectionsComponent.supported(server?.config?.mastodonApiVersion),
        )
    }

    override suspend fun update(update: ProfileUpdate) = api.updateProfile(apiVersion(), update)

    override suspend fun upload(image: ProfileImage, file: PlatformFileWrapper) =
        api.uploadProfileImage(apiVersion(), image, file)

    override suspend fun delete(image: ProfileImage) = api.deleteProfileImage(image)

    override suspend fun loadApproval(): Boolean = api.getProfileLocked(apiVersion())

    override suspend fun saveApproval(locked: Boolean): Boolean = api.updateProfileLocked(apiVersion(), locked)

    private suspend fun apiVersion(): Int? = instance()?.config?.mastodonApiVersion

    private suspend fun instance(): Instance? = try {
        database.getCachedInstanceInfo().first()
    } catch (_: NoSuchElementException) {
        // SQLDelight mapToOne throws when the current domain has no cached instance.
        null
    }

    private fun Instance.supportsImageDeletion(): Boolean {
        if ((config.mastodonApiVersion ?: 0) > 0) return true
        val major = version.substringBefore('.').toIntOrNull() ?: return false
        val minor = version.substringAfter('.', "").takeWhile { it.isDigit() }.toIntOrNull() ?: 0
        return major > DELETE_MAJOR || (major == DELETE_MAJOR && minor >= DELETE_MINOR)
    }

    private companion object {
        const val DELETE_MAJOR = 4
        const val DELETE_MINOR = 2
    }
}
