package com.sedsoftware.tackle.editor.header.integration

import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.editor.header.EditorHeaderComponent.Model
import com.sedsoftware.tackle.editor.header.store.EditorHeaderStore.State

internal val stateToModel: (State) -> Model = {
    val catalog = it.availableLocales
    Model(
        avatar = it.avatar,
        nickname = it.nickname,
        domain = it.domain,
        recommendedLocale = it.recommendedLocale.localized(catalog),
        selectedLocale = it.selectedLocale.localized(catalog),
        recentLocales = it.recentLocales.map { locale -> locale.localized(catalog) },
        availableLocales = it.availableLocales,
        localePickerAvailable = it.localePickerAvailable,
        localePickerDisplayed = it.localePickerDisplayed,
        statusVisibility = it.statusVisibility,
        statusVisibilityPickerDisplayed = it.statusVisibilityPickerDisplayed,
        sendButtonAvailable = it.sendingAvailable,
    )
}

private fun AppLocale.localized(catalog: List<AppLocale>): AppLocale {
    val name = catalog.firstOrNull { it.languageCode.equals(languageCode, ignoreCase = true) }?.languageName
    return if (name.isNullOrBlank()) this else copy(languageName = name)
}
