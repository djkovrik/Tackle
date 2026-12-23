package com.sedsoftware.tackle.main.gateway

import com.sedsoftware.tackle.discover.collections.CollectionsComponent
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.PostRequest
import com.sedsoftware.tackle.domain.api.SessionAvatarCache
import com.sedsoftware.tackle.domain.api.SessionRevisionSource
import com.sedsoftware.tackle.domain.api.TackleDatabase
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.PlatformFileWrapper
import com.sedsoftware.tackle.domain.model.ProfileImage
import com.sedsoftware.tackle.domain.model.ProfileUpdate
import com.sedsoftware.tackle.domain.model.mastodonVersionPrefix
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

    override suspend fun loadEditor(): ProfileApi.Snapshot = withContext(profileSession) {
        val server = instance()
        ensureCurrent()
        val profile = api.getEditableProfile(server?.config?.mastodonApiVersion)
        ensureCurrent()
        if (settings is SessionAvatarCache && revision != null) {
            settings.cacheAvatar(revision, profile.avatarStatic)
        } else {
            settings.ownAvatar = profile.avatarStatic
        }
        ensureCurrent()
        ProfileApi.Snapshot(
            profile = profile,
            canDelete = server?.supportsImageDeletion() == true,
            maxFields = server?.config?.accounts?.maxProfileFields,
            supportsCollections = CollectionsComponent.supported(server?.config?.mastodonApiVersion),
            supportsDiscovery = server?.supportsDiscovery(),
        )
    }

    override suspend fun update(update: ProfileUpdate, collectionsShown: Boolean) = withContext(profileSession) {
        val instance = instance()
        ensureCurrent()
        // Do not silently drop an edit or replay it on an unverified legacy endpoint.
        check(update.discoverable == null || instance?.supportsDiscovery() == true)
        val collections = CollectionsComponent.supported(instance?.config?.mastodonApiVersion)
        if (update.discoverable == true && collections && !collectionsShown) {
            throw ProfileApi.DisclosureRequired()
        }
        api.updateProfile(instance?.config?.mastodonApiVersion, update)
    }

    override suspend fun upload(image: ProfileImage, file: PlatformFileWrapper) = withContext(profileSession) {
        api.uploadProfileImage(profileVersion(), image, file)
    }

    override suspend fun delete(image: ProfileImage) = withContext(profileSession) {
        ensureCurrent()
        api.deleteProfileImage(image)
    }

    private val profileSession = PostRequest(owner, server, token, ::current)

    override suspend fun loadApproval(): Boolean = withContext(profileSession) {
        api.getProfileLocked(profileVersion())
    }

    override suspend fun saveApproval(locked: Boolean): Boolean = withContext(profileSession) {
        api.updateProfileLocked(profileVersion(), locked)
    }

    // Reading the instance cache may suspend across a change of credentials.
    private suspend fun profileVersion(): Int? {
        val version = apiVersion()
        ensureCurrent()
        return version
    }

    private fun ensureCurrent() {
        if (!current()) throw CancellationException("Profile session ended")
    }

    private suspend fun apiVersion(): Int? = instance()?.config?.mastodonApiVersion

    private suspend fun instance(): Instance? = try {
        database.getCachedInstanceInfo().first()
    } catch (_: NoSuchElementException) {
        // SQLDelight mapToOne throws when the current domain has no cached instance.
        null
    }

    // update_credentials accepts discoverable since Mastodon 2.7, before numbered API levels.
    private fun Instance.supportsDiscovery(): Boolean? {
        if ((config.mastodonApiVersion ?: 0) > 0) return true
        val (major, minor) = mastodonVersionPrefix() ?: return null
        return major > DISCOVERY_MAJOR || (major == DISCOVERY_MAJOR && minor >= DISCOVERY_MINOR)
    }

    private fun Instance.supportsImageDeletion(): Boolean {
        if ((config.mastodonApiVersion ?: 0) > 0) return true
        val major = version.substringBefore('.').toIntOrNull() ?: return false
        val minor = version.substringAfter('.', "").takeWhile { it.isDigit() }.toIntOrNull() ?: 0
        return major > DELETE_MAJOR || (major == DELETE_MAJOR && minor >= DELETE_MINOR)
    }

    private companion object {
        const val DISCOVERY_MAJOR = 2
        const val DISCOVERY_MINOR = 7
        const val DELETE_MAJOR = 4
        const val DELETE_MINOR = 2
    }
}
