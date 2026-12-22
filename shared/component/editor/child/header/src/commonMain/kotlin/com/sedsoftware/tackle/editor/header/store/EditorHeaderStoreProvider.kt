package com.sedsoftware.tackle.editor.header.store

import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineBootstrapper
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineExecutorFactory
import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.editor.header.editorAudiences
import com.sedsoftware.tackle.editor.header.domain.EditorHeaderManager
import com.sedsoftware.tackle.editor.header.model.EditorProfileData
import com.sedsoftware.tackle.editor.header.store.EditorHeaderStore.Intent
import com.sedsoftware.tackle.editor.header.store.EditorHeaderStore.Label
import com.sedsoftware.tackle.editor.header.store.EditorHeaderStore.State
import com.sedsoftware.tackle.domain.StoreCreate
import com.sedsoftware.tackle.utils.extension.unwrap
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.CoroutineContext

private const val RECENT_LANGUAGE_LIMIT = 3

internal class EditorHeaderStoreProvider(
    private val storeFactory: StoreFactory,
    private val manager: EditorHeaderManager,
    private val mainContext: CoroutineContext,
    private val ioContext: CoroutineContext,
    private val replyVisibility: StatusVisibility? = null,
    private val allowDirect: Boolean = true,
) {

    // Capture the opening choice before a delayed catalog load or a manual selection.
    private val saved = runCatching { manager.savedLocales() }
    private val opening = saved.mapCatching { manager.getRecommendedLocale(it).getOrThrow() }
    private val initial = opening.getOrDefault(AppLocale.empty())

    @StoreCreate
    fun create(autoInit: Boolean = true): EditorHeaderStore =
        object : EditorHeaderStore, Store<Intent, State, Label> by storeFactory.create<Intent, Action, Msg, State, Label>(
            name = "EditorHeaderStore",
            initialState = State(
                statusVisibility = manager.initialVisibility(replyVisibility, allowDirect),
                recentLocales = saved.getOrNull().orEmpty(),
                recommendedLocale = initial,
                selectedLocale = initial,
            ),
            autoInit = autoInit,
            bootstrapper = coroutineBootstrapper(mainContext) {
                dispatch(Action.FetchProfileData)
                dispatch(Action.FetchAvailableLocales)
            },
            executorFactory = coroutineExecutorFactory(mainContext) {
                onAction<Action.FetchProfileData> {
                    launch {
                        unwrap(
                            result = withContext(ioContext) { manager.getEditorProfileData() },
                            onSuccess = { profileData: EditorProfileData ->
                                if (manager.isCurrentSession()) dispatch(Msg.ProfileDataLoaded(profileData))
                            },
                            onError = { throwable: Throwable ->
                                if (manager.isCurrentSession()) publish(Label.ErrorCaught(throwable))
                            }
                        )
                    }
                }

                onAction<Action.FetchAvailableLocales> {
                    opening.exceptionOrNull()?.let { if (manager.isCurrentSession()) publish(Label.ErrorCaught(it)) }
                    launch {
                        unwrap(
                            result = withContext(ioContext) { manager.getAvailableLocales() },
                            onSuccess = { availableLocales: List<AppLocale> ->
                                if (manager.isCurrentSession()) dispatch(Msg.AvailableLocalesLoaded(availableLocales))
                            },
                            onError = { throwable: Throwable ->
                                if (manager.isCurrentSession()) publish(Label.ErrorCaught(throwable))
                            }
                        )
                    }
                }

                onIntent<Intent.OnLocalePickerRequested> {
                    if (manager.isCurrentSession()) dispatch(Msg.LocaleDialogVisibilityChanged(it.show))
                }

                onIntent<Intent.OnLocaleSelected> {
                    if (!manager.isCurrentSession() || it.language.languageCode.isBlank()) return@onIntent
                    unwrap(
                        result = manager.saveSelectedLocale(it.language),
                        onSuccess = { locale -> if (manager.isCurrentSession()) dispatch(Msg.LocaleSelected(locale)) },
                        onError = { throwable -> if (manager.isCurrentSession()) publish(Label.ErrorCaught(throwable)) },
                    )
                }

                onIntent<Intent.OnVisibilityPickerRequested> { dispatch(Msg.StatusDialogVisibilityChanged(it.show)) }

                onIntent<Intent.OnVisibilityPickerSelected> {
                    if (it.visibility in editorAudiences(replyVisibility, allowDirect)) {
                        dispatch(Msg.VisibilitySelected(it.visibility))
                    }
                }

                onIntent<Intent.ChangeSendingAvailability> { dispatch(Msg.SendingAvailabilityChanged(it.available)) }
            },
            reducer = { msg ->
                when (msg) {
                    is Msg.ProfileDataLoaded -> copy(
                        avatar = msg.data.avatar,
                        nickname = msg.data.name,
                        domain = msg.data.domain,
                    )

                    is Msg.LocaleSelected -> copy(
                        localePickerDisplayed = false,
                        recentLocales = (listOf(msg.locale) + recentLocales)
                            .distinctBy { it.languageCode.lowercase() }.take(RECENT_LANGUAGE_LIMIT),
                        selectedLocale = msg.locale,
                    )

                    is Msg.AvailableLocalesLoaded -> copy(
                        availableLocales = msg.locales,
                        localePickerAvailable = msg.locales.isNotEmpty(),
                    )

                    is Msg.LocaleDialogVisibilityChanged -> copy(
                        localePickerDisplayed = msg.visible,
                    )

                    is Msg.StatusDialogVisibilityChanged -> copy(
                        statusVisibilityPickerDisplayed = msg.visible,
                    )

                    is Msg.VisibilitySelected -> copy(
                        statusVisibility = msg.visibility,
                    )

                    is Msg.SendingAvailabilityChanged -> copy(
                        sendingAvailable = msg.available,
                    )
                }
            },
        ) {}

    private sealed interface Action {
        data object FetchProfileData : Action
        data object FetchAvailableLocales : Action
    }

    private sealed interface Msg {
        data class ProfileDataLoaded(val data: EditorProfileData) : Msg
        data class AvailableLocalesLoaded(val locales: List<AppLocale>) : Msg
        data class LocaleDialogVisibilityChanged(val visible: Boolean) : Msg
        data class LocaleSelected(val locale: AppLocale) : Msg
        data class StatusDialogVisibilityChanged(val visible: Boolean) : Msg
        data class VisibilitySelected(val visibility: StatusVisibility) : Msg
        data class SendingAvailabilityChanged(val available: Boolean) : Msg
    }
}
