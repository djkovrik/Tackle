package com.sedsoftware.tackle.root.gateway.editor

import kotlinx.coroutines.flow.MutableStateFlow
import com.sedsoftware.tackle.domain.api.PostRequest
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.editor.EditorComponentGateways

internal class EditorTabComponentSettings(
    private val settings: TackleSettings,
    private val active: () -> Boolean = { true },
) : EditorComponentGateways.Settings {

    private val domain = settings.domainNormalized
    private val accountId = settings.ownId
    private val token = settings.token

    override fun isCurrentSession(): Boolean =
        active() && domain == settings.domainNormalized && accountId == settings.ownId && token == settings.token

    private val sourceUnavailable = MutableStateFlow(false)

    override fun invalidateQuote() {
        sourceUnavailable.value = true
    }

    fun request(key: String) = PostRequest(key, domain, token) { !sourceUnavailable.value && isCurrentSession() }

    override val preferences: UserPreferences
        get() {
            if (!isCurrentSession() || !settings.useServerPreferences) return UserPreferences()
            val defaults = settings.preferences
            // An unavailable or incomplete first fetch must not silently widen the audience to public.
            return if (defaults.visibility == null) defaults.copy(visibility = StatusVisibility.PRIVATE) else defaults
        }

    override val ownAvatar: String
        get() = settings.ownAvatar.takeIf { isCurrentSession() }.orEmpty()

    override val ownNickname: String
        get() = settings.ownUsername.takeIf { isCurrentSession() }.orEmpty()

    override val domainShort: String
        get() = "" // The public domain comes from the cached Instance, never the API origin.

    override var emojiLastCachedTimestamp: String
        get() = settings.emojiLastCachedTimestamp.takeIf { isCurrentSession() }.orEmpty()
        set(value) {
            if (isCurrentSession()) settings.emojiLastCachedTimestamp = value
        }

    override val recentLanguageCodes: List<String>
        get() = if (isCurrentSession()) settings.recentLanguageCodes else emptyList()

    override var lastSelectedLanguageName: String
        get() = settings.lastSelectedLanguageName.takeIf { isCurrentSession() }.orEmpty()
        set(value) {
            if (isCurrentSession()) settings.lastSelectedLanguageName = value
        }

    override var lastSelectedLanguageCode: String
        get() = settings.lastSelectedLanguageCode.takeIf { isCurrentSession() }.orEmpty()
        set(value) {
            if (isCurrentSession()) settings.lastSelectedLanguageCode = value
        }
}
