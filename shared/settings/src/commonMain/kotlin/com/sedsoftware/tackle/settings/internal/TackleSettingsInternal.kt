package com.sedsoftware.tackle.settings.internal

import com.russhwolf.settings.Settings
import com.sedsoftware.tackle.domain.api.SessionAvatarCache
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.model.UserPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okio.ByteString.Companion.encodeUtf8

internal class TackleSettingsInternal(
    private val settings: Settings,
) : TackleSettings, SessionAvatarCache {
    private val revision = MutableStateFlow(settings.getLong(PREF_KEY_REVISION, 0L))
    override val sessionRevision = revision.asStateFlow()

    override var deletionStep: Int
        get() = settings.getInt(PREF_KEY_DELETION, 0)
        set(value) = withIdentityLock {
            when {
                settings is DeletionSettings -> settings.checkpoint(PREF_KEY_DELETION, value)
                value == 0 -> settings.remove(PREF_KEY_DELETION)
                else -> settings.putInt(PREF_KEY_DELETION, value)
            }
        }

    override fun eraseSettings() = withIdentityLock {
        // Desktop uses Preferences.userRoot(). Never clear unrelated applications' settings.
        val keys = settings.keys.filterTo(mutableSetOf()) { key ->
            key in GLOBAL_KEYS || key in SCOPED_KEYS ||
                (key.substringBefore('.') in SCOPED_KEYS && HASH.matches(key.substringAfter('.', "")))
        }
        val next = settings.getLong(PREF_KEY_REVISION, 0L) + 1
        if (settings is DeletionSettings) {
            settings.erase(keys, PREF_KEY_REVISION, next)
        } else {
            settings.putLong(PREF_KEY_REVISION, next)
            keys.forEach(settings::remove)
        }
        revision.value = next
    }

    private fun writeIfActive(action: () -> Unit) = withIdentityLock {
        if (deletionStep == 0) action()
    }

    private fun setIdentity(key: String, value: String) = writeIfActive {
        val previous = settings.getValue(key, "")
        if (previous != value) {
            // Invalidate saved private routes before replacing any identity field.
            val next = settings.getLong(PREF_KEY_REVISION, 0L) + 1
            settings.putLong(PREF_KEY_REVISION, next)
            settings.setValue(key, value)
            revision.value = next
        }
    }

    init {
        writeIfActive { restoreAccountPreferences() }
    }

    override var domainNormalized: String
        get() = settings.getValue(PREF_KEY_DOMAIN, "")
        set(value) {
            setIdentity(PREF_KEY_DOMAIN, value)
        }

    override var domainShort: String
        get() = settings.getValue(PREF_KEY_DOMAIN_SHORT, "")
        set(value) = writeIfActive {
            settings.setValue(PREF_KEY_DOMAIN_SHORT, value)
        }

    override var clientId: String
        get() = settings.getValue(PREF_KEY_CLIENT_ID, "")
        set(value) = writeIfActive {
            settings.setValue(PREF_KEY_CLIENT_ID, value)
        }

    override var clientSecret: String
        get() = settings.getValue(PREF_KEY_CLIENT_SECRET, "")
        set(value) = writeIfActive {
            settings.setValue(PREF_KEY_CLIENT_SECRET, value)
        }

    override var vapidPublicKey: String
        get() = serverKey(PREF_KEY_VAPID)?.let { settings.getString(it, "") }.orEmpty()
        set(value) = writeIfActive {
            serverKey(PREF_KEY_VAPID)?.let { settings.putString(it, value) }
        }

    override var standardPush: Boolean
        get() = serverKey(PREF_KEY_STANDARD_PUSH)?.let { settings.getBoolean(it, false) } ?: false
        set(value) = writeIfActive {
            serverKey(PREF_KEY_STANDARD_PUSH)?.let { settings.putBoolean(it, value) }
        }

    private fun serverKey(prefix: String): String? =
        domainNormalized.takeIf { it.isNotBlank() }?.let { "$prefix.${it.encodeUtf8().sha256().hex()}" }

    override var token: String
        get() = settings.getValue(PREF_KEY_TOKEN, "")
        set(value) {
            setIdentity(PREF_KEY_TOKEN, value)
        }

    override fun cacheAvatar(revision: Long, url: String) = writeIfActive {
        if (settings.getLong(PREF_KEY_REVISION, 0L) == revision) settings.setValue(PREF_KEY_AVATAR, url)
    }

    override var ownAvatar: String
        get() = settings.getValue(PREF_KEY_AVATAR, "")
        set(value) {
            writeIfActive { settings.setValue(PREF_KEY_AVATAR, value) }
        }

    override var ownUsername: String
        get() = settings.getValue(PREF_KEY_USERNAME, "")
        set(value) = writeIfActive {
            settings.setValue(PREF_KEY_USERNAME, value)
        }

    override var ownId: String
        get() = settings.getValue(PREF_KEY_OWN_ID, "")
        set(value) {
            setIdentity(PREF_KEY_OWN_ID, value)
            writeIfActive { restoreAccountPreferences() }
        }

    // An unscoped legacy date cannot establish freshness for this account and instance.
    override var emojiLastCachedTimestamp: String
        get() = accountKey(PREF_KEY_EMOJI_TIMESTAMP)?.let { settings.getString(it, "") }.orEmpty()
        set(value) = writeIfActive {
            accountKey(PREF_KEY_EMOJI_TIMESTAMP)?.let { settings.putString(it, value) }
        }

    // Legacy unscoped language keys have no verifiable owner.
    override var lastSelectedLanguageName: String
        get() = accountKey(PREF_KEY_LAST_SELECTED_LANGUAGE_NAME)?.let { settings.getString(it, "") }.orEmpty()
        set(value) = writeIfActive {
            accountKey(PREF_KEY_LAST_SELECTED_LANGUAGE_NAME)?.let { settings.putString(it, value) }
        }

    override var lastSelectedLanguageCode: String
        get() = recentLanguageCodes.firstOrNull().orEmpty()
        set(value) = writeIfActive {
            val key = accountKey(PREF_KEY_LANGUAGES) ?: return@writeIfActive
            val codes = if (value.isBlank()) emptyList() else distinctLanguages(listOf(value) + recentLanguageCodes)
            settings.putString(key, json.encodeToString(codes))
        }

    // Read the previous scoped code as a singleton until the first explicit selection.
    // Looking at the menu never writes preferences. The list becomes authoritative in one write.
    override val recentLanguageCodes: List<String>
        get() {
            val key = accountKey(PREF_KEY_LANGUAGES) ?: return emptyList()
            val stored = settings.getStringOrNull(key)
            if (stored != null) {
                try {
                    return distinctLanguages(json.decodeFromString<List<String>>(stored))
                } catch (_: SerializationException) {
                    // Recover the original scoped choice if the list is unreadable.
                }
            }
            val code = accountKey(PREF_KEY_LAST_SELECTED_LANGUAGE_CODE)?.let { settings.getStringOrNull(it) }
            return listOfNotNull(code?.takeIf { it.isNotBlank() })
        }

    private fun distinctLanguages(codes: List<String>): List<String> =
        codes.filter { it.isNotBlank() }.distinctBy { it.lowercase() }.take(HISTORY_SIZE)

    override var useServerPreferences: Boolean
        get() = accountKey(PREF_KEY_USE_SERVER)?.let { settings.getBoolean(it, true) } ?: true
        set(value) = writeIfActive {
            accountKey(PREF_KEY_USE_SERVER)?.let { settings.putBoolean(it, value) }
        }

    override var preferences: UserPreferences
        get() {
            val stored = accountKey(PREF_KEY_PREFERENCES)?.let { settings.getStringOrNull(it) } ?: return UserPreferences()
            return try {
                json.decodeFromString<UserPreferences>(stored)
            } catch (_: SerializationException) {
                UserPreferences()
            }
        }
        set(value) = writeIfActive {
            accountKey(PREF_KEY_PREFERENCES)?.let { settings.putString(it, json.encodeToString(value)) }
        }

    private fun accountKey(prefix: String): String? {
        val server = domainNormalized
        val id = ownId
        if (server.isBlank() || id.isBlank()) return null

        return accountKey(prefix, server.lowercase(), id)
    }

    // The stored origin contains only https://, a DNS host and an optional port.
    // Preserve the spelling used for login so older keys can still be identified.
    private fun restoreAccountPreferences() {
        val server = domainNormalized
        val canonical = server.lowercase()
        val id = ownId
        if (server == canonical || id.isBlank()) return

        for (prefix in ACCOUNT_KEYS) {
            val target = accountKey(prefix, canonical, id)
            if (settings.hasKey(target)) continue
            val source = accountKey(prefix, server, id)
            if (prefix == PREF_KEY_USE_SERVER) {
                settings.getBooleanOrNull(source)?.let { settings.putBoolean(target, it) }
            } else {
                settings.getStringOrNull(source)?.let { settings.putString(target, it) }
            }
        }
    }

    private fun accountKey(prefix: String, server: String, id: String): String {
        // Desktop Java Preferences limits keys to 80 characters, even for long instance URLs.
        val account = "${server.length}:$server$id".encodeUtf8().sha256().hex()
        return "$prefix.$account"
    }

    private fun Settings.setValue(key: String, value: Any) {
        when (value) {
            is String -> putString(key, value)
            is Int -> putInt(key, value)
            is Boolean -> putBoolean(key, value)
            is Float -> putFloat(key, value)
            is Long -> putLong(key, value)
            else -> throw UnsupportedOperationException("Not implemented yet")
        }
    }

    private inline fun <reified T : Any> Settings.getValue(key: String, defaultValue: T? = null): T =
        when (T::class) {
            String::class -> getString(key, defaultValue as? String ?: "") as T
            Int::class -> getInt(key, defaultValue as? Int ?: -1) as T
            Boolean::class -> getBoolean(key, defaultValue as? Boolean ?: false) as T
            Float::class -> getFloat(key, defaultValue as? Float ?: -1f) as T
            Long::class -> getLong(key, defaultValue as? Long ?: -1L) as T
            else -> throw UnsupportedOperationException("Not implemented yet")
        }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
        const val PREF_KEY_PREFERENCES = "prefs"
        const val PREF_KEY_USE_SERVER = "usp"
        const val PREF_KEY_DOMAIN = "dn"
        const val PREF_KEY_DOMAIN_SHORT = "dns"
        const val PREF_KEY_CLIENT_ID = "ci"
        const val PREF_KEY_CLIENT_SECRET = "cs"
        const val PREF_KEY_VAPID = "vapid"
        const val PREF_KEY_STANDARD_PUSH = "stdPush"
        const val PREF_KEY_REVISION = "sessionRevision"
        const val PREF_KEY_DELETION = "tackle.deletionStep"
        const val PREF_KEY_TOKEN = "tn"
        const val PREF_KEY_AVATAR = "av"
        const val PREF_KEY_USERNAME = "un"
        const val PREF_KEY_OWN_ID = "oi"
        const val PREF_KEY_EMOJI_TIMESTAMP = "et"
        const val HISTORY_SIZE = 3
        const val PREF_KEY_LANGUAGES = "langs"
        const val PREF_KEY_LAST_SELECTED_LANGUAGE_NAME = "lsln"
        const val PREF_KEY_LAST_SELECTED_LANGUAGE_CODE = "lslc"
        val ACCOUNT_KEYS = listOf(
            PREF_KEY_PREFERENCES, PREF_KEY_USE_SERVER, PREF_KEY_LAST_SELECTED_LANGUAGE_NAME, PREF_KEY_LAST_SELECTED_LANGUAGE_CODE,
        )
        val GLOBAL_KEYS = setOf(
            PREF_KEY_DOMAIN, PREF_KEY_DOMAIN_SHORT, PREF_KEY_CLIENT_ID, PREF_KEY_CLIENT_SECRET,
            PREF_KEY_TOKEN, PREF_KEY_AVATAR, PREF_KEY_USERNAME, PREF_KEY_OWN_ID,
        )
        val SCOPED_KEYS = ACCOUNT_KEYS + listOf(PREF_KEY_LANGUAGES, PREF_KEY_EMOJI_TIMESTAMP, PREF_KEY_VAPID, PREF_KEY_STANDARD_PUSH)
        val HASH = Regex("[0-9a-f]{64}")
    }
}
