package com.sedsoftware.tackle.profile.preferences.store

import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineBootstrapper
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineExecutorFactory
import com.sedsoftware.tackle.domain.StoreCreate
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.model.UserPreferences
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
                onIntent<Intent.Refresh> {
                    if (!state().loading) forward(Load)
                }
                onAction<Load> {
                    dispatch(Msg.Loading)
                    launch {
                        val fetched = withContext(dispatchers.io) { manager.fetch() }
                        // Persist on main only while this session's store is still alive.
                        ensureActive()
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
                    if (change.enabled != state().useServerPreferences) {
                        unwrap(
                            result = manager.setEnabled(change.enabled),
                            onSuccess = { dispatch(Msg.Enabled(change.enabled)) },
                            onError = { publish(it.asTackleException()) },
                        )
                    }
                }
                onIntent<Intent.Clear> {
                    if (!state().clearing) {
                        dispatch(Msg.Clearing)
                        launch {
                            val result = withContext(dispatchers.io) { manager.clear() }
                            ensureActive()
                            unwrap(
                                result = result,
                                onSuccess = { dispatch(Msg.Cleared) },
                                onError = {
                                    dispatch(Msg.ClearFailed)
                                    publish(it.asTackleException())
                                },
                            )
                        }
                    }
                }
            },
            reducer = { msg ->
                when (msg) {
                    Msg.Loading -> copy(loading = true, loadFailed = false)
                    Msg.LoadFailed -> copy(loading = false, loadFailed = true)
                    is Msg.Loaded -> copy(loading = false, preferences = msg.preferences)
                    is Msg.Enabled -> copy(useServerPreferences = msg.enabled)
                    Msg.Clearing -> copy(clearing = true, cleared = false, clearFailed = false)
                    Msg.ClearFailed -> copy(clearing = false, clearFailed = true)
                    Msg.Cleared -> copy(clearing = false, cleared = true)
                }
            },
        ) {}

    private data object Load

    private sealed interface Msg {
        data object Loading : Msg
        data object LoadFailed : Msg
        data class Loaded(val preferences: UserPreferences) : Msg
        data class Enabled(val enabled: Boolean) : Msg
        data object Clearing : Msg
        data object ClearFailed : Msg
        data object Cleared : Msg
    }
}

private fun Throwable.asTackleException(): TackleException = this as? TackleException ?: TackleException.Unknown(this)
