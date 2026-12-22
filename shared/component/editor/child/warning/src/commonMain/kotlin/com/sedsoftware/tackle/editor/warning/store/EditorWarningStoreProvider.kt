package com.sedsoftware.tackle.editor.warning.store

import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.core.store.StoreFactory
import com.arkivanov.mvikotlin.extensions.coroutines.coroutineExecutorFactory
import com.sedsoftware.tackle.editor.warning.store.EditorWarningStore.Intent
import com.sedsoftware.tackle.editor.warning.store.EditorWarningStore.State
import com.sedsoftware.tackle.domain.StoreCreate
import kotlin.coroutines.CoroutineContext

internal class EditorWarningStoreProvider(
    private val storeFactory: StoreFactory,
    private val mainContext: CoroutineContext,
) {

    @StoreCreate
    fun create(autoInit: Boolean = true): EditorWarningStore =
        object : EditorWarningStore, Store<Intent, State, Nothing> by storeFactory.create<Intent, Nothing, Msg, State, Nothing>(
            name = "EditorWarningStore",
            initialState = State(),
            autoInit = autoInit,
            executorFactory = coroutineExecutorFactory(mainContext) {
                onIntent<Intent.OnTextInput> { dispatch(Msg.TextInput(it.text)) }

                onIntent<Intent.ResolveDisable> { dispatch(Msg.Resolved(it.request, it.confirm)) }

                onIntent<Intent.ToggleComponentVisibility> { dispatch(Msg.ComponentVisibilityToggled) }
            },
            reducer = { msg ->
                when (msg) {
                    is Msg.TextInput -> if (disableRequest == null) copy(text = msg.text) else this
                    is Msg.Resolved -> if (disableRequest == msg.request) {
                        copy(warningVisible = !msg.confirm, disableRequest = null)
                    } else this
                    Msg.ComponentVisibilityToggled -> when {
                        disableRequest != null -> this
                        warningVisible && text.isNotBlank() -> copy(revision = revision + 1, disableRequest = revision + 1)
                        else -> copy(warningVisible = !warningVisible)
                    }
                }
            }
        ) {}

    private sealed interface Msg {
        data class TextInput(val text: String) : Msg
        data class Resolved(val request: Long, val confirm: Boolean) : Msg
        data object ComponentVisibilityToggled : Msg
    }
}
