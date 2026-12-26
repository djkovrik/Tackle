package com.sedsoftware.tackle.root.gateway.auth

import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.auth.AuthComponentGateways
import com.sedsoftware.tackle.domain.api.SessionRevisionSource
import com.sedsoftware.tackle.domain.api.TackleSettings

internal class AuthComponentSettings(
    private val settings: TackleSettings,
    private val onSessionEnded: (TackleSettings) -> Unit = {},
) : AuthComponentGateways.Settings {

    override val sessionRevision: Long?
        get() = (settings as? SessionRevisionSource)?.sessionRevision?.value

    override var domainNormalized: String
        get() = settings.domainNormalized
        set(value) {
            settings.domainNormalized = value
        }

    override var domainShort: String
        get() = settings.domainShort
        set(value) {
            settings.domainShort = value
        }

    override var clientId: String
        get() = settings.clientId
        set(value) {
            settings.clientId = value
        }

    override var clientSecret: String
        get() = settings.clientSecret
        set(value) {
            settings.clientSecret = value
        }

    override var vapidPublicKey: String by settings::vapidPublicKey
    override var standardPush: Boolean by settings::standardPush

    override var token: String
        get() = settings.token
        set(value) {
            if (value.isBlank() && settings.token.isNotBlank()) {
                onSessionEnded(settings)
                settings.emojiLastCachedTimestamp = ""
            }
            settings.token = value
        }

    override var ownAvatar: String
        get() = settings.ownAvatar
        set(value) {
            settings.ownAvatar = value
        }

    override var ownUsername: String
        get() = settings.ownUsername
        set(value) {
            settings.ownUsername = value
        }

    override var preferences: UserPreferences
        get() = settings.preferences
        set(value) {
            settings.preferences = value
        }

    override var ownId: String
        get() = settings.ownId
        set(value) {
            settings.ownId = value
        }
}
