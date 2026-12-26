package com.sedsoftware.tackle.editor.warning.store

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.utils.test.StoreTest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

internal class EditorWarningStoreTest : StoreTest<EditorWarningStore.Intent, EditorWarningStore.State, Nothing>() {

    @BeforeTest
    fun beforeTest() {
        setUp()
    }

    @AfterTest
    fun afterTest() {
        tearDown()
    }

    @Test
    fun staleConfirmationAndLateClearCannotChangePendingWarning() = runTest {
        store.init()
        store.accept(EditorWarningStore.Intent.ToggleComponentVisibility)
        store.accept(EditorWarningStore.Intent.OnTextInput("Finale"))
        store.accept(EditorWarningStore.Intent.ToggleComponentVisibility)
        val pending = store.state
        val request = requireNotNull(pending.disableRequest)
        store.accept(EditorWarningStore.Intent.ToggleComponentVisibility)
        store.accept(EditorWarningStore.Intent.OnTextInput(""))
        assertThat(store.state).isEqualTo(pending)
        store.accept(EditorWarningStore.Intent.ResolveDisable(request, false))
        store.accept(EditorWarningStore.Intent.ResolveDisable(request, true))
        assertThat(store.state.warningVisible).isTrue()
        assertThat(store.state.text).isEqualTo("Finale")
    }

    @Test
    fun `OnTextInput should update state`() = runTest {
        // given
        val text = "test text"
        store.init()
        // when
        store.accept(EditorWarningStore.Intent.OnTextInput(text))
        // then
        assertThat(store.state.text).isEqualTo(text)
    }

    @Test
    fun `ToggleComponentVisibility should toggle content visibility`() = runTest {
        // given
        store.init()
        // when
        store.accept(EditorWarningStore.Intent.ToggleComponentVisibility)
        // then
        assertThat(store.state.warningVisible).isTrue()
        // when
        store.accept(EditorWarningStore.Intent.ToggleComponentVisibility)
        // then
        assertThat(store.state.warningVisible).isFalse()
    }

    override fun createStore(): Store<EditorWarningStore.Intent, EditorWarningStore.State, Nothing> =
        EditorWarningStoreProvider(
            storeFactory = DefaultStoreFactory(),
            mainContext = Dispatchers.Unconfined,
        ).create(autoInit = false)
}
