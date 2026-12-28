package com.sedsoftware.tackle.domain.api

import com.sedsoftware.tackle.domain.model.UserPreferences
import kotlinx.coroutines.flow.StateFlow

/** Invalidates private views without publishing credentials. */
interface SessionRevisionSource {
    val sessionRevision: StateFlow<Long>
}

/** Compare the revision and publish the avatar in the same critical section as identity changes. */
interface SessionAvatarCache : SessionRevisionSource {
    fun cacheAvatar(revision: Long, url: String)
}

interface TackleSettings {
    /** Nonzero until installation cleanup has completed, including across process restarts. */
    var deletionStep: Int
        get() = 0
        set(value) = error("Deletion journal unavailable")

    fun eraseSettings(): Unit = error("Settings reset unavailable")

    var domainNormalized: String
    var domainShort: String
    var clientId: String
    var clientSecret: String
    var vapidPublicKey: String
    var standardPush: Boolean
    var token: String
    var ownAvatar: String
    var ownUsername: String
    var ownId: String
    var emojiLastCachedTimestamp: String
    var lastSelectedLanguageName: String
    var lastSelectedLanguageCode: String
    val recentLanguageCodes: List<String>
        get() = listOf(lastSelectedLanguageCode).filter { it.isNotBlank() }
    var preferences: UserPreferences
    var useServerPreferences: Boolean
}
