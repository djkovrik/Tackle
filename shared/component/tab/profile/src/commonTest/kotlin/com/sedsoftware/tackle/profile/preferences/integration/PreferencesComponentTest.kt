package com.sedsoftware.tackle.profile.preferences.integration

import assertk.assertThat
import assertk.assertions.isEqualTo
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.Lifecycle
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.mvikotlin.core.utils.isAssertOnMainThreadEnabled
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.profile.preferences.PreferencesComponent
import com.sedsoftware.tackle.profile.preferences.PreferencesGateway
import com.sedsoftware.tackle.utils.test.ComponentTest
import kotlinx.coroutines.CompletableDeferred
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

internal class PreferencesComponentTest : ComponentTest<PreferencesComponent>() {
    private val errors = mutableListOf<TackleException>()
    private val failure = TackleException.RemoteServerException(null, 401, null)
    private val pending = CompletableDeferred<UserPreferences>()
    private val gateway = object : PreferencesGateway {
        override val accountLabel = "@bob@example.org"
        override var useServerPreferences = false
        override var preferences = UserPreferences(language = "fr")
        private var first = true

        override suspend fun getPreferences(): UserPreferences {
            if (first) {
                first = false
                throw failure
            }
            return pending.await()
        }

        override suspend fun clearImageCaches() = Unit
    }

    override fun createComponent(): PreferencesComponent = PreferencesComponentDefault(
        DefaultComponentContext(lifecycle), DefaultStoreFactory(), testDispatchers, gateway, errors::add,
    )

    @BeforeTest
    fun before() {
        isAssertOnMainThreadEnabled = false
        setUp()
    }

    @AfterTest
    fun after() {
        if (lifecycle.state != Lifecycle.State.DESTROYED) lifecycle.destroy()
        tearDown()
    }

    @Test
    fun immediateAuthorizationFailureReachesParentAndPublicActionsUpdateModel() {
        assertThat(errors.single()).isEqualTo(failure)
        assertThat(component.model.value.loadFailed).isEqualTo(true)
        assertThat(component.model.value.useServerPreferences).isEqualTo(false)
        component.onUseServerPreferencesChange(true)
        assertThat(component.model.value.useServerPreferences).isEqualTo(true)
        component.onRefresh()
        pending.complete(UserPreferences(language = "it"))
        assertThat(component.model.value.loadFailed).isEqualTo(false)
        assertThat(component.model.value.preferences.language).isEqualTo("it")
        component.onClearCache()
        component.onConfirmClear(checkNotNull(component.model.value.confirmation))
        assertThat(component.model.value.cleared).isEqualTo(true)
    }

    @Test
    fun previousSessionCannotSaveLateResponseAfterLogout() {
        component.onRefresh()
        lifecycle.destroy()
        pending.complete(UserPreferences(language = "it"))
        assertThat(gateway.preferences.language).isEqualTo("fr")
        assertThat(errors.size).isEqualTo(1)
    }
}
