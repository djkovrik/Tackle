package com.sedsoftware.tackle.editor.header.store

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isGreaterThan
import assertk.assertions.isNotEmpty
import assertk.assertions.isTrue
import com.arkivanov.mvikotlin.core.store.Store
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.editor.header.EditorHeaderComponentGateways
import com.sedsoftware.tackle.editor.header.domain.EditorHeaderManager
import com.sedsoftware.tackle.editor.header.integration.stateToModel
import com.sedsoftware.tackle.editor.header.stubs.EditorHeaderSettingsStub
import com.sedsoftware.tackle.utils.test.StoreTest
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.every
import dev.mokkery.mock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

internal class EditorHeaderStoreTest : StoreTest<EditorHeaderStore.Intent, EditorHeaderStore.State, EditorHeaderStore.Label>() {

    @BeforeTest
    fun beforeTest() {
        setUp()
    }

    @AfterTest
    fun afterTest() {
        tearDown()
    }

    private val settings: EditorHeaderSettingsStub = EditorHeaderSettingsStub()

    private val tools: EditorHeaderComponentGateways.Tools = mock {
        every { getCurrentLocale() } returns AppLocale("English", "en")
        every { getAvailableLocales() } returns listOf(AppLocale("English", "en"), AppLocale("Russian", "ru"))
    }

    private val manager: EditorHeaderManager = EditorHeaderManager(settings, tools)

    @Test
    fun emptySystemLanguageAndPickerCancelDoNotInventASelection() {
        every { tools.getCurrentLocale() } returns AppLocale.empty()
        val empty = createStore()
        try {
            empty.init()
            empty.accept(EditorHeaderStore.Intent.OnLocalePickerRequested(true))
            empty.accept(EditorHeaderStore.Intent.OnLocalePickerRequested(false))
            assertThat(empty.state.selectedLocale).isEqualTo(AppLocale.empty())
            assertThat(empty.state.recentLocales).isEqualTo(emptyList())
            assertThat(settings.lastSelectedCode).isEqualTo("")
        } finally {
            empty.dispose()
        }
    }

    @Test
    fun delayedCatalogRelabelsLegacyCodeWithoutOverwritingManualChoice() = runTest {
        settings.lastSelectedCode = "EN"
        settings.lastSelectedName = "Английский"
        every { tools.getAvailableLocales() } returns listOf(
            AppLocale("English", "en"), AppLocale("Duplicate", "EN"), AppLocale("Russian", "ru"),
        )
        val header = EditorHeaderStoreProvider(
            DefaultStoreFactory(), manager, Dispatchers.Unconfined, StandardTestDispatcher(testScheduler),
        ).create()
        try {
            assertThat(header.state.selectedLocale.languageCode).isEqualTo("EN")
            header.accept(EditorHeaderStore.Intent.OnLocaleSelected(AppLocale("Russian", "ru")))
            testScheduler.runCurrent()
            val model = stateToModel(header.state)
            assertThat(model.selectedLocale.languageCode).isEqualTo("ru")
            assertThat(model.recommendedLocale).isEqualTo(AppLocale("English", "EN"))
            assertThat(model.recentLocales.map { it.languageName }).isEqualTo(listOf("Russian", "English"))
            assertThat(model.availableLocales.size).isEqualTo(2)
        } finally {
            header.dispose()
        }
    }

    @Test
    fun staleCatalogAndSelectionCannotChangeHeaderOrSettings() = runTest {
        val header = EditorHeaderStoreProvider(
            DefaultStoreFactory(), manager, Dispatchers.Unconfined, StandardTestDispatcher(testScheduler),
        ).create()
        try {
            val before = header.state
            settings.current = false
            settings.lastSelectedCode = "de"
            testScheduler.runCurrent()
            header.accept(EditorHeaderStore.Intent.OnLocaleSelected(AppLocale("Russian", "ru")))
            assertThat(header.state).isEqualTo(before)
            assertThat(settings.lastSelectedCode).isEqualTo("de")
        } finally {
            header.dispose()
        }
    }

    @Test
    fun localeIsSavedBeforeTheNextSessionCanStart() = runTest {
        val configured = EditorHeaderStoreProvider(
            storeFactory = DefaultStoreFactory(),
            manager = manager,
            mainContext = Dispatchers.Unconfined,
            ioContext = StandardTestDispatcher(testScheduler),
        ).create()
        try {
            val locale = AppLocale("Russian", "ru")
            configured.accept(EditorHeaderStore.Intent.OnLocaleSelected(locale))
            assertThat(settings.lastSelectedName).isEqualTo("")
            assertThat(settings.lastSelectedCode).isEqualTo("ru")
            assertThat(configured.state.selectedLocale).isEqualTo(locale)
        } finally {
            configured.dispose()
        }
    }

    @Test
    fun audienceBoundsApplyToEverySelectionIncludingLateOrUnknownValues() {
        val audiences = listOf(StatusVisibility.PUBLIC, StatusVisibility.UNLISTED, StatusVisibility.PRIVATE, StatusVisibility.DIRECT)
        for (direct in listOf(true, false)) {
            val available = if (direct) audiences else audiences.dropLast(1)
            for (source in available + listOf(null)) {
                checkAudienceRange(direct, source, available)
            }
        }
    }

    private fun checkAudienceRange(direct: Boolean, source: StatusVisibility?, available: List<StatusVisibility>) {
        val header = EditorHeaderStoreProvider(
            storeFactory = DefaultStoreFactory(),
            manager = EditorHeaderManager(settings, tools),
            mainContext = Dispatchers.Unconfined,
            ioContext = Dispatchers.Unconfined,
            replyVisibility = source,
            allowDirect = direct,
        ).create()
        try {
            val allowed = available.dropWhile { source != null && it != source }
            assertThat(header.state.statusVisibility).isEqualTo(allowed.first())
            for (value in StatusVisibility.entries.reversed()) {
                val before = header.state.statusVisibility
                header.accept(EditorHeaderStore.Intent.OnVisibilityPickerSelected(value))
                assertThat(header.state.statusVisibility).isEqualTo(if (value in allowed) value else before)
            }
        } finally {
            header.dispose()
        }
    }

    @Test
    fun defaultAudienceDoesNotRestrictManualSelection() {
        val preferences = UserPreferences(visibility = StatusVisibility.PRIVATE)
        val configured = EditorHeaderStoreProvider(
            storeFactory = DefaultStoreFactory(),
            manager = EditorHeaderManager(settings, tools, preferences),
            mainContext = Dispatchers.Unconfined,
            ioContext = Dispatchers.Unconfined,
        ).create()
        try {
            assertThat(configured.state.statusVisibility).isEqualTo(StatusVisibility.PRIVATE)
            configured.accept(EditorHeaderStore.Intent.OnVisibilityPickerSelected(StatusVisibility.PUBLIC))
            assertThat(configured.state.statusVisibility).isEqualTo(StatusVisibility.PUBLIC)
        } finally {
            configured.dispose()
        }
    }

    @Test
    fun `store creation should fetch all required data`() = runTest {
        // given
        val avatar = "avatar"
        val domain = "domain"
        val nickname = "nickname"
        settings.avatar = avatar
        settings.domain = domain
        settings.nickname = nickname
        // when
        store.init()
        // then
        assertThat(store.state.avatar).isEqualTo(avatar)
        assertThat(store.state.domain).isEqualTo(domain)
        assertThat(store.state.nickname).isEqualTo(nickname)
        assertThat(store.state.recommendedLocale.languageName).isNotEmpty()
        assertThat(store.state.recommendedLocale.languageCode).isNotEmpty()
        assertThat(store.state.selectedLocale.languageName).isNotEmpty()
        assertThat(store.state.selectedLocale.languageCode).isNotEmpty()
        assertThat(store.state.availableLocales).isNotEmpty()
        assertThat(store.state.localePickerAvailable).isTrue()
    }

    @Test
    fun `store creation error on fetch should show error message`() = runTest {
        // given
        val avatar = "avatar"
        val domain = "domain"
        val nickname = "nickname"
        settings.avatar = avatar
        settings.domain = domain
        settings.nickname = nickname
        // when
        every { tools.getCurrentLocale() } throws IllegalStateException("Test")
        every { tools.getAvailableLocales() } throws IllegalStateException("Test")
        store.init()
        // then
        assertThat(labels.count { it is EditorHeaderStore.Label.ErrorCaught }).isGreaterThan(0)
    }

    @Test
    fun `OnLocalePickerRequested should change locale picker visibility`() = runTest {
        // given
        // when
        store.init()
        store.accept(EditorHeaderStore.Intent.OnLocalePickerRequested(true))
        // then
        assertThat(store.state.localePickerDisplayed).isTrue()
        // and when
        store.accept(EditorHeaderStore.Intent.OnLocalePickerRequested(false))
        // then
        assertThat(store.state.localePickerDisplayed).isFalse()
    }

    @Test
    fun `OnLocaleSelected should update selected locale`() = runTest {
        // given
        val targetLocale = AppLocale("Russian", "ru")
        // when
        store.init()
        store.accept(EditorHeaderStore.Intent.OnLocaleSelected(targetLocale))
        // then
        assertThat(store.state.selectedLocale).isEqualTo(targetLocale)
    }

    @Test
    fun `OnLocaleSelected error should show error message`() = runTest {
        // given
        val targetLocale = AppLocale("Russian", "ru")
        // when
        every { tools.getCurrentLocale() } throws IllegalStateException("Test")
        every { tools.getAvailableLocales() } throws IllegalStateException("Test")
        store.init()
        store.accept(EditorHeaderStore.Intent.OnLocaleSelected(targetLocale))
        // then
        assertThat(labels.count { it is EditorHeaderStore.Label.ErrorCaught }).isGreaterThan(0)
    }

    @Test
    fun `OnVisibilityPickerRequested should change locale picker visibility`() = runTest {
        // given
        // when
        store.init()
        store.accept(EditorHeaderStore.Intent.OnVisibilityPickerRequested(true))
        // then
        assertThat(store.state.statusVisibilityPickerDisplayed).isTrue()
        // and when
        store.accept(EditorHeaderStore.Intent.OnVisibilityPickerRequested(false))
        // then
        assertThat(store.state.statusVisibilityPickerDisplayed).isFalse()
    }

    @Test
    fun `OnVisibilityPickerSelected should update visibility`() = runTest {
        // given
        // when
        store.init()
        store.accept(EditorHeaderStore.Intent.OnVisibilityPickerSelected(StatusVisibility.PUBLIC))
        // then
        assertThat(store.state.statusVisibility).isEqualTo(StatusVisibility.PUBLIC)
        // and when
        store.accept(EditorHeaderStore.Intent.OnVisibilityPickerSelected(StatusVisibility.DIRECT))
        // then
        assertThat(store.state.statusVisibility).isEqualTo(StatusVisibility.DIRECT)
        // and when
        store.accept(EditorHeaderStore.Intent.OnVisibilityPickerSelected(StatusVisibility.PRIVATE))
        // then
        assertThat(store.state.statusVisibility).isEqualTo(StatusVisibility.PRIVATE)
        // and when
        store.accept(EditorHeaderStore.Intent.OnVisibilityPickerSelected(StatusVisibility.UNLISTED))
        // then
        assertThat(store.state.statusVisibility).isEqualTo(StatusVisibility.UNLISTED)
    }

    @Test
    fun `ChangeSendingAvailability should change sending state`() = runTest {
        // given
        // when
        store.init()
        store.accept(EditorHeaderStore.Intent.ChangeSendingAvailability(true))
        // then
        assertThat(store.state.sendingAvailable).isTrue()
        // and when
        store.accept(EditorHeaderStore.Intent.ChangeSendingAvailability(false))
        // then
        assertThat(store.state.sendingAvailable).isFalse()
    }

    @Test
    fun replyAllowsOnlyParentVisibilityOrNarrower() {
        val replyStore = EditorHeaderStoreProvider(
            storeFactory = DefaultStoreFactory(),
            manager = manager,
            mainContext = Dispatchers.Unconfined,
            ioContext = Dispatchers.Unconfined,
            replyVisibility = StatusVisibility.PRIVATE,
        ).create()
        try {
            assertThat(replyStore.state.statusVisibility).isEqualTo(StatusVisibility.PRIVATE)
            replyStore.accept(EditorHeaderStore.Intent.OnVisibilityPickerSelected(StatusVisibility.PUBLIC))
            assertThat(replyStore.state.statusVisibility).isEqualTo(StatusVisibility.PRIVATE)
            replyStore.accept(EditorHeaderStore.Intent.OnVisibilityPickerSelected(StatusVisibility.DIRECT))
            assertThat(replyStore.state.statusVisibility).isEqualTo(StatusVisibility.DIRECT)
        } finally {
            replyStore.dispose()
        }
    }

    override fun createStore(): Store<EditorHeaderStore.Intent, EditorHeaderStore.State, EditorHeaderStore.Label> =
        EditorHeaderStoreProvider(
            storeFactory = DefaultStoreFactory(),
            manager = manager,
            mainContext = Dispatchers.Unconfined,
            ioContext = Dispatchers.Unconfined,
        ).create(autoInit = false)
}
