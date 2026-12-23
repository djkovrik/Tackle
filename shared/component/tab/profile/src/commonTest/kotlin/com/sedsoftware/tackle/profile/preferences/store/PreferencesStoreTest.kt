package com.sedsoftware.tackle.profile.preferences.store

import assertk.assertThat
import assertk.assertions.isEqualTo
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.profile.preferences.PreferencesComponent.Model
import com.sedsoftware.tackle.profile.preferences.PreferencesGateway
import com.sedsoftware.tackle.profile.preferences.domain.PreferencesManager
import com.sedsoftware.tackle.profile.preferences.store.PreferencesStore.Intent
import com.sedsoftware.tackle.utils.test.StoreTest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

internal class PreferencesStoreTest : StoreTest<Intent, Model, TackleException>() {
    private val cached = UserPreferences(language = "ru", sensitive = true)
    private val remote = UserPreferences(language = "de", expandMedia = "hide_all")
    private var response = CompletableDeferred<UserPreferences>()
    private var cleared = CompletableDeferred<Unit>()
    private var requests = 0
    private var clears = 0
    private var writable = true
    private val gateway = object : PreferencesGateway {
        override val accountLabel = "@ann@example.org"
        override var useServerPreferences = true
            set(value) {
                check(writable)
                field = value
            }
        override var preferences = cached
            set(value) {
                check(writable)
                field = value
            }

        override suspend fun getPreferences(): UserPreferences {
            requests++
            return response.await()
        }

        override suspend fun clearImageCaches() {
            clears++
            cleared.await()
        }
    }

    override fun createStore(): PreferencesStore {
        val dispatchers = object : TackleDispatchers {
            override val main = Dispatchers.Unconfined
            override val io = Dispatchers.Unconfined
            override val unconfined = Dispatchers.Unconfined
        }
        return PreferencesStoreProvider(DefaultStoreFactory(), PreferencesManager(gateway), dispatchers).create(autoInit = false)
    }

    @BeforeTest
    fun before() {
        setUp()
        store.init()
    }

    @AfterTest
    fun after() {
        store.dispose()
        tearDown()
    }

    @Test
    fun refreshKeepsCachedPreferencesAndPreservesLocalChoiceMadeWhileWaiting() = runTest {
        assertThat(store.state).isEqualTo(Model(gateway.accountLabel, loading = true, preferences = cached))
        store.accept(Intent.Refresh)
        assertThat(requests).isEqualTo(1)
        store.accept(Intent.SetEnabled(false))
        response.complete(remote)
        assertThat(gateway.useServerPreferences).isEqualTo(false)
        assertThat(gateway.preferences).isEqualTo(remote)
        assertThat(store.state).isEqualTo(Model(gateway.accountLabel, useServerPreferences = false, preferences = remote))
    }

    @Test
    fun failedLoadKeepsCacheAndRetriesWithFreshValues() = runTest {
        val failure = TackleException.RemoteServerException(null, 401, null)
        response.completeExceptionally(failure)
        assertThat(labels.single()).isEqualTo(failure)
        assertThat(store.state).isEqualTo(Model(gateway.accountLabel, loadFailed = true, preferences = cached))
        assertThat(gateway.preferences).isEqualTo(cached)
        response = CompletableDeferred(remote)
        store.accept(Intent.Refresh)
        assertThat(store.state).isEqualTo(Model(gateway.accountLabel, preferences = remote))
        assertThat(requests).isEqualTo(2)
    }

    @Test
    fun clearingIsIndependentOfRefreshAndCanBeRetriedAfterFailure() = runTest {
        store.accept(Intent.RequestClear)
        val cancelled = checkNotNull(store.state.confirmation)
        store.accept(Intent.Cancel(cancelled))
        store.accept(Intent.RequestClear)
        val current = checkNotNull(store.state.confirmation)
        store.accept(Intent.Confirm(cancelled))
        assertThat(clears).isEqualTo(0)
        repeat(2) { store.accept(Intent.Confirm(current)) }
        assertThat(clears).isEqualTo(1)
        assertThat(store.state.clearing).isEqualTo(true)
        val failure = IllegalStateException("Files remain")
        cleared.completeExceptionally(failure)
        val cause = checkNotNull(labels.single().cause)
        assertThat(cause::class).isEqualTo(failure::class)
        assertThat(cause.message).isEqualTo(failure.message)
        assertThat(store.state.clearFailed).isEqualTo(true)
        cleared = CompletableDeferred(Unit)
        store.accept(Intent.RequestClear)
        store.accept(Intent.Confirm(checkNotNull(store.state.confirmation)))
        assertThat(clears).isEqualTo(2)
        assertThat(store.state).isEqualTo(Model(gateway.accountLabel, loading = true, cleared = true, preferences = cached))
        response.complete(remote)
        assertThat(store.state).isEqualTo(Model(gateway.accountLabel, cleared = true, preferences = remote))
    }

    @Test
    fun failedWritesDoNotApplyUnpersistedValues() = runTest {
        writable = false
        store.accept(Intent.SetEnabled(false))
        assertThat(store.state.useServerPreferences).isEqualTo(true)
        response.complete(remote)
        assertThat(store.state).isEqualTo(Model(gateway.accountLabel, loadFailed = true, preferences = cached))
        assertThat(labels.size).isEqualTo(2)
    }
}
