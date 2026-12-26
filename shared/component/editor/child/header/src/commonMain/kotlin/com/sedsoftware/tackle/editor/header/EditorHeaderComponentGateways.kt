package com.sedsoftware.tackle.editor.header

import com.sedsoftware.tackle.domain.model.AppLocale

interface EditorHeaderComponentGateways {
    interface Settings {
        fun isCurrentSession(): Boolean = true
        val ownAvatar: String
        val ownNickname: String
        val domainShort: String
        var lastSelectedLanguageName: String
        var lastSelectedLanguageCode: String
        val recentLanguageCodes: List<String>
            get() = listOf(lastSelectedLanguageCode).filter { it.isNotBlank() }
    }

    interface Tools {
        fun getCurrentLocale(): AppLocale
        fun getAvailableLocales(): List<AppLocale>
    }
}
