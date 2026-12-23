package com.sedsoftware.tackle.main.gateway

import com.sedsoftware.tackle.discover.collections.CollectionsComponent
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.PostRequest
import com.sedsoftware.tackle.domain.api.SessionRevisionSource
import com.sedsoftware.tackle.domain.api.TackleDatabase
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.PlatformFileWrapper
import com.sedsoftware.tackle.domain.model.ProfileImage
import com.sedsoftware.tackle.domain.model.ProfileUpdate
import com.sedsoftware.tackle.profile.ProfileApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

internal class ProfileComponentApi(
    private val api: AuthorizedApi,
    private val database: TackleDatabase,
    private val settings: TackleSettings,
) : ProfileApi {
    val revisions = (settings as? SessionRevisionSource)?.sessionRevision
    private val revision = revisions?.value
    private val owner = settings.ownId
    private val server = settings.domainNormalized
    private val token = settings.token

    fun current(): Boolean = revisions?.value == revision && owner == settings.ownId &&
        server == settings.domainNormalized && token == settings.token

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

    private val approvalSession = PostRequest(owner, server, token, ::current)

    override suspend fun loadApproval(): Boolean = withContext(approvalSession) {
        api.getProfileLocked(approvalVersion())
    }

    override suspend fun saveApproval(locked: Boolean): Boolean = withContext(approvalSession) {
        api.updateProfileLocked(approvalVersion(), locked)
    }

    // Reading the instance cache may suspend across a change of credentials.
    private suspend fun approvalVersion(): Int? {
        val version = apiVersion()
        if (!current()) throw CancellationException("Profile session ended")
        return version
    }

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
