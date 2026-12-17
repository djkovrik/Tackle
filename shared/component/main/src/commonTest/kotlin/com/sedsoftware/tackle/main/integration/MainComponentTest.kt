package com.sedsoftware.tackle.main.integration

import assertk.assertThat
import assertk.assertions.hasClass
import assertk.assertions.isEqualTo
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.decompose.router.stack.active
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.api.AuthorizedApi
import com.sedsoftware.tackle.domain.api.TacklePlatformTools
import com.sedsoftware.tackle.domain.api.TackleSettings
import com.sedsoftware.tackle.main.MainComponent
import com.sedsoftware.tackle.main.model.MainScreenTab
import com.sedsoftware.tackle.utils.test.ComponentTest
import dev.mokkery.answering.returns
import dev.mokkery.every
import dev.mokkery.mock
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

class MainComponentTest : ComponentTest<MainComponent>() {

    private val authorizedApi: AuthorizedApi = mock<AuthorizedApi>()
    private val settings: TackleSettings = mock<TackleSettings>()
    private val platformTools: TacklePlatformTools = mock<TacklePlatformTools>()

    @BeforeTest
    fun beforeTest() {
        setUp()
    }

    @AfterTest
    fun afterTest() {
        tearDown()
    }

    @Test
    fun `component creation should initialize stack with TabEditor`() {
        // given
        // when
        // then
        assertThat(component.childStack.active.instance).hasClass(MainComponent.Child.HomeTab::class)
    }

    @Test
    fun `click to HOME tab should switch to TabHome`() {
        // given
        // when
        component.onTabClick(MainScreenTab.HOME)
        // then
        assertThat(component.childStack.active.instance).hasClass(MainComponent.Child.HomeTab::class)
    }

    @Test
    fun `click to EXPLORE tab should switch to TabExplore`() {
        // given
        // when
        component.onTabClick(MainScreenTab.EXPLORE)
        // then
        assertThat(component.childStack.active.instance).hasClass(MainComponent.Child.ExploreTab::class)
    }

    @Test
    fun `click to PUBLICATIONS tab should switch to TabPublications`() {
        // given
        // when
        component.onTabClick(MainScreenTab.PUBLICATIONS)
        // then
        assertThat(component.childStack.active.instance).hasClass(MainComponent.Child.PublicationsTab::class)
    }

    @Test
    fun `click to NOTIFICATIONS tab should switch to TabNotifications`() {
        // given
        // when
        component.onTabClick(MainScreenTab.NOTIFICATIONS)
        // then
        assertThat(component.childStack.active.instance).hasClass(MainComponent.Child.NotificationsTab::class)
    }

    @Test
    fun profileOpensOwnAccountAndSubmitsOnlyValidAddresses() {
        every { settings.ownUsername } returns "alex"
        every { settings.domainShort } returns "social.example"
        component.onTabClick(MainScreenTab.PROFILE)
        val profile = (component.childStack.active.instance as MainComponent.Child.ProfileTab).component
        profile.onProfileClick()
        listOf("", "@", "x@@remote.example", "x@-remote.example", "two words", "https://remote.example/@x").forEach {
            assertThat(profile.onAddressSubmit(it)).isEqualTo(false)
        }
        assertThat(profile.onAddressSubmit("local_user")).isEqualTo(true)
        assertThat(profile.onAddressSubmit(" @x@remote.example ")).isEqualTo(true)
        assertThat(componentOutput).isEqualTo(
            listOf(
                ComponentOutput.ProfileTab.OwnProfileRequested,
                ComponentOutput.ProfileTab.AddressRequested("local_user"),
                ComponentOutput.ProfileTab.AddressRequested("x@remote.example"),
            )
        )
    }

    @Test
    fun `profile shows the current account and forwards confirmed logout`() {
        // given
        // when
        every { settings.ownUsername } returns "alex"
        every { settings.domainShort } returns "social.example"
        component.onTabClick(MainScreenTab.PROFILE)
        // then
        val profile = (component.childStack.active.instance as MainComponent.Child.ProfileTab).component
        assertThat(profile.accountLabel).isEqualTo("@alex@social.example")
        profile.onLogoutClick()
        assertThat(componentOutput.single()).isEqualTo(ComponentOutput.ProfileTab.LogoutRequested)
    }

    override fun createComponent(): MainComponent =
        MainComponentDefault(
            componentContext = DefaultComponentContext(lifecycle),
            storeFactory = DefaultStoreFactory(),
            authorizedApi = authorizedApi,
            database = mock(),
            settings = settings,
            platformTools = platformTools,
            dispatchers = testDispatchers,
            mainOutput = { componentOutput.add(it) }
        )
}
