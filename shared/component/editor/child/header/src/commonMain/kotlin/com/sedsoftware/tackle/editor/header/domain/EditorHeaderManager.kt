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
    private val availableLocales by lazy { tools.getAvailableLocales() }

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

    fun getRecommendedLocale(): Result<AppLocale> = runCatching {
        if (settings.lastSelectedLanguageName.isNotEmpty() && settings.lastSelectedLanguageCode.isNotEmpty()) {
            return@runCatching AppLocale(
                languageName = settings.lastSelectedLanguageName,
                languageCode = settings.lastSelectedLanguageCode,
            )
        }

        val code = preferences.language?.takeIf { it.isNotBlank() } ?: return@runCatching tools.getCurrentLocale()
        availableLocales.firstOrNull { it.languageCode.equals(code, ignoreCase = true) } ?: AppLocale(code, code)
    }

    fun getAvailableLocales(): Result<List<AppLocale>> = runCatching {
        return@runCatching availableLocales
    }

    fun saveSelectedLocale(locale: AppLocale): Result<AppLocale> = runCatching {
        settings.lastSelectedLanguageName = locale.languageName
        settings.lastSelectedLanguageCode = locale.languageCode
        return@runCatching locale
    }
}
