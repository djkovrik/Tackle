package com.sedsoftware.tackle.network.mapper

import com.sedsoftware.tackle.domain.model.PublicFeedAccess
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal object PublicFeedAccessMapper {
    // Mastodon v5.0.4 app/models/user_role.rb and app/serializers/rest/role_serializer.rb.
    // CredentialAccount.role.permissions contains the computed mask including inherited permissions.
    private const val VIEW_FEEDS = 1L shl 20
    private const val ADMINISTRATOR = 1L

    suspend fun map(instance: JsonElement, credentials: suspend () -> JsonElement): PublicFeedAccess? {
        val feeds = instance.child("configuration")?.child("timelines_access")?.child("live_feeds") ?: return null
        val local = feeds.string("local")
        val remote = feeds.string("remote")
        val exception = if (local == "disabled" || remote == "disabled") canViewFeeds(credentials()) else null
        val access = PublicFeedAccess(resolve(local, exception), resolve(remote, exception))
        return access.takeIf { it.local != null || it.remote != null }
    }

    private fun resolve(setting: String?, exception: Boolean?): Boolean? = when (setting) {
        "public", "authenticated" -> true
        "disabled" -> exception
        else -> null
    }

    private fun canViewFeeds(credentials: JsonElement): Boolean? {
        val mask = credentials.child("role")?.string("permissions")
            ?.takeIf { it.all { digit -> digit in '0'..'9' } }
            ?.toLongOrNull() ?: return null
        return mask and (VIEW_FEEDS or ADMINISTRATOR) != 0L
    }

    private fun JsonElement.child(key: String): JsonElement? = (this as? JsonObject)?.get(key)

    private fun JsonElement.string(key: String): String? =
        (child(key) as? JsonPrimitive)?.takeIf { it.isString }?.content
}
