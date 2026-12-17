package com.sedsoftware.tackle.root.gateway.editor

import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.editor.EditorComponentGateways

internal class EditorTabComponentSettings(
    private val settings: TackleSettings,
) : EditorComponentGateways.Settings {

    private val domain = settings.domainNormalized
    private val accountId = settings.ownId
    private val token = settings.token

    private fun isCurrentSession(): Boolean =
        domain == settings.domainNormalized && accountId == settings.ownId && token == settings.token

    override val preferences: UserPreferences
        get() {
            if (!settings.useServerPreferences) return UserPreferences()
            val defaults = settings.preferences
            // An unavailable or incomplete first fetch must not silently widen the audience to public.
            return if (defaults.visibility == null) defaults.copy(visibility = StatusVisibility.PRIVATE) else defaults
        }

    override val ownAvatar: String
        get() = settings.ownAvatar

    override val ownNickname: String
        get() = settings.ownUsername

    override val domainShort: String
        get() = settings.domainShort

    override var emojiLastCachedTimestamp: String
        get() = settings.emojiLastCachedTimestamp
        set(value) {
            settings.emojiLastCachedTimestamp = value
        }

    override var lastSelectedLanguageName: String
        get() = settings.lastSelectedLanguageName
        set(value) {
            if (isCurrentSession()) settings.lastSelectedLanguageName = value
        }

    override var lastSelectedLanguageCode: String
        get() = settings.lastSelectedLanguageCode
        set(value) {
            if (isCurrentSession()) settings.lastSelectedLanguageCode = value
        }
}
