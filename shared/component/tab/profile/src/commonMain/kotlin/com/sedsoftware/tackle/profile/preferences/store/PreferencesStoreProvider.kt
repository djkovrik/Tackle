package com.sedsoftware.tackle.profile.preferences.store

import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineBootstrapper
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineExecutorFactory
import com.sedsoftware.tackle.domain.StoreCreate
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.profile.preferences.PreferencesComponent.Confirmation
import com.sedsoftware.tackle.profile.preferences.PreferencesComponent.Model
import com.sedsoftware.tackle.profile.preferences.domain.PreferencesManager
import com.sedsoftware.tackle.profile.preferences.store.PreferencesStore.Intent
import com.sedsoftware.tackle.utils.extension.unwrap
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class PreferencesStoreProvider(
    private val storeFactory: StoreFactory,
    private val manager: PreferencesManager,
    private val dispatchers: TackleDispatchers,
) {
    @StoreCreate
    fun create(autoInit: Boolean = true): PreferencesStore =
        object : PreferencesStore, Store<Intent, Model, TackleException> by storeFactory.create<Intent, Load, Msg, Model, TackleException>(
            name = "PreferencesStore",
            initialState = manager.cached(),
            autoInit = autoInit,
            bootstrapper = coroutineBootstrapper(dispatchers.main) { dispatch(Load) },
            executorFactory = coroutineExecutorFactory(dispatchers.main) {
                onIntent<Intent.Expire> { dispatch(Msg.Expired) }
                onIntent<Intent.Refresh> {
                    if (manager.isCurrent() && !state().loading) forward(Load)
                }
                onAction<Load> {
                    dispatch(Msg.Loading)
                    launch {
                        val fetched = withContext(dispatchers.io) { manager.fetch() }
                        // Persist on main only while this session's store is still alive.
                        ensureActive()
                        if (!manager.isCurrent()) return@launch
                        unwrap(
                            result = fetched.mapCatching(manager::save),
                            onSuccess = { dispatch(Msg.Loaded(it)) },
                            onError = {
                                dispatch(Msg.LoadFailed)
                                publish(it.asTackleException())
                            },
                        )
                    }
                }
                onIntent<Intent.SetEnabled> { change ->
                    if (manager.isCurrent() && change.enabled != state().useServerPreferences) {
                        unwrap(
                            result = manager.setEnabled(change.enabled),
                            onSuccess = { dispatch(Msg.Enabled(change.enabled)) },
                            onError = { publish(it.asTackleException()) },
                        )
                    }
                }
                onIntent<Intent.RequestClear> {
                    if (manager.isCurrent() && !state().clearing && state().confirmation == null) {
                        dispatch(Msg.Prompt(Confirmation()))
                    }
                }
                onIntent<Intent.Cancel> {
                    if (it.confirmation === state().confirmation) dispatch(Msg.Prompt(null))
                }
                onIntent<Intent.Confirm> {
                    if (it.confirmation === state().confirmation && manager.isCurrent()) {
                        dispatch(Msg.Clearing)
                        launch {
                            val result = withContext(dispatchers.io) { manager.clear() }
                            ensureActive()
                            if (!manager.isCurrent()) return@launch
                            unwrap(
                                result = result,
                                onSuccess = { dispatch(Msg.Cleared) },
                                onError = {
                                    dispatch(Msg.ClearFailed)
                                    publish(TackleException.Unknown(it))
                                },
                            )
                        }
                    }
                }
            },
            reducer = { msg ->
                when (msg) {
                    Msg.Expired -> Model(accountLabel = "", expiredSession = true, useServerPreferences = false)
                    Msg.Loading -> copy(loading = true, loadFailed = false)
                    Msg.LoadFailed -> copy(loading = false, loadFailed = true)
                    is Msg.Loaded -> copy(loading = false, preferences = msg.preferences)
                    is Msg.Enabled -> copy(useServerPreferences = msg.enabled)
                    is Msg.Prompt -> copy(confirmation = msg.confirmation)
                    Msg.Clearing -> copy(confirmation = null, clearing = true, cleared = false, clearFailed = false)
                    Msg.ClearFailed -> copy(clearing = false, clearFailed = true)
                    Msg.Cleared -> copy(clearing = false, cleared = true)
                }
            },
        ) {}

    private data object Load

    private sealed interface Msg {
        data object Expired : Msg
        data object Loading : Msg
        data object LoadFailed : Msg
        data class Loaded(val preferences: UserPreferences) : Msg
        data class Enabled(val enabled: Boolean) : Msg
        data class Prompt(val confirmation: Confirmation?) : Msg
        data object Clearing : Msg
        data object ClearFailed : Msg
        data object Cleared : Msg
    }
}

private fun Throwable.asTackleException(): TackleException = this as? TackleException ?: TackleException.Unknown(this)
