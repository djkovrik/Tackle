package com.sedsoftware.tackle.editor.stubs

import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.editor.EditorComponentGateways

class EditorComponentSettingsStub(
    override val preferences: UserPreferences = UserPreferences(),
) : EditorComponentGateways.Settings {
    var currentSession = true
    override fun invalidateQuote() = Unit
    override fun isCurrentSession(): Boolean = currentSession

    private var lastCachedTimestampStub: String = "2024-07-17"
    private var lastSelectedLanguageNameStub: String = "English"
    private var lastSelectedLanguageCodeStub: String = "en"

    override val ownAvatar: String = "avatar"
    override val ownNickname: String = "nickname"
    override val domainShort: String = "domainShort"

    override var emojiLastCachedTimestamp: String
        get() = lastCachedTimestampStub
        set(value) {
            lastCachedTimestampStub = value
        }

    override var lastSelectedLanguageName: String
        get() = lastSelectedLanguageNameStub
        set(value) {
            lastSelectedLanguageNameStub = value
        }

    override var lastSelectedLanguageCode: String
        get() = lastSelectedLanguageCodeStub
        set(value) {
            lastSelectedLanguageCodeStub = value
        }
}
