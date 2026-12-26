package com.sedsoftware.tackle.editor.header.domain

import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.editor.header.EditorHeaderComponentGateways
import com.sedsoftware.tackle.editor.header.editorAudiences
import com.sedsoftware.tackle.editor.header.model.EditorProfileData

internal class EditorHeaderManager(
    private val settings: EditorHeaderComponentGateways.Settings,
    private val tools: EditorHeaderComponentGateways.Tools,
    private val preferences: UserPreferences = UserPreferences(),
) {
    private val availableLocales by lazy {
        tools.getAvailableLocales().filter { it.languageCode.isNotBlank() }.distinctBy { it.languageCode.lowercase() }
    }

    fun initialVisibility(replyVisibility: StatusVisibility?, allowDirect: Boolean): StatusVisibility {
        val preferred = preferences.visibility ?: StatusVisibility.PUBLIC
        return preferred.coerceIn(editorAudiences(replyVisibility, allowDirect))
    }

    fun getEditorProfileData(): Result<EditorProfileData> = runCatching {
        return@runCatching EditorProfileData(
            avatar = settings.ownAvatar,
            name = settings.ownNickname,
            domain = settings.domainShort,
        )
    }

    fun isCurrentSession(): Boolean = settings.isCurrentSession()

    fun savedLocales(): List<AppLocale> = settings.recentLanguageCodes.map { AppLocale(it, it) }

    // The outgoing code must be ready before the asynchronous platform catalog.
    fun getRecommendedLocale(saved: List<AppLocale>? = null): Result<AppLocale> = runCatching {
        (saved ?: savedLocales()).firstOrNull() ?: preferences.language?.takeIf { it.isNotBlank() }?.let { AppLocale(it, it) }
            ?: tools.getCurrentLocale()
    }

    fun getAvailableLocales(): Result<List<AppLocale>> = runCatching {
        return@runCatching availableLocales
    }

    fun saveSelectedLocale(locale: AppLocale): Result<AppLocale> = runCatching {
        settings.lastSelectedLanguageCode = locale.languageCode
        return@runCatching locale
    }
}
