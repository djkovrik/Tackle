package com.sedsoftware.tackle.editor.integration

import kotlinx.datetime.LocalDateTime
import com.sedsoftware.tackle.domain.api.TackleDispatchers
import kotlinx.coroutines.CoroutineDispatcher
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Runnable
import assertk.assertThat
import assertk.assertions.isEqualTo
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.domain.model.UserPreferences
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.editor.EditorComponent
import com.sedsoftware.tackle.editor.EditorComponentGateways
import com.sedsoftware.tackle.editor.Instances
import com.sedsoftware.tackle.editor.Responses
import com.sedsoftware.tackle.editor.stubs.EditorComponentSettingsStub
import com.sedsoftware.tackle.editor.stubs.EditorComponentToolsStub
import com.sedsoftware.tackle.utils.test.ComponentTest
import dev.mokkery.answering.returns
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.matcher.matching
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.Test

class EditorPreferencesTest : ComponentTest<EditorComponent>() {
    private var ioDispatcher: CoroutineDispatcher = testDispatchers.io
    private val pending = ArrayDeque<Runnable>()
    private val queuedIo = object : CoroutineDispatcher() {
        override fun dispatch(context: CoroutineContext, block: Runnable) {
            pending.addLast(block)
        }
    }
    private var editorSettings = EditorComponentSettingsStub()
    private val api: EditorComponentGateways.Api = mock {
        everySuspend { getServerEmojis() } returns Responses.emojis
        everySuspend { sendStatus(any()) } returns Responses.statusNormal
        everySuspend { sendStatusScheduled(any()) } returns Responses.statusScheduled
    }
    private val database: EditorComponentGateways.Database = mock {
        everySuspend { cacheServerEmojis(any()) } returns Unit
        everySuspend { observeCachedEmojis() } returns flowOf(Instances.customEmojiList.groupBy { it.category })
    }

    override fun createComponent(): EditorComponent =
        EditorComponentDefault(
            componentContext = DefaultComponentContext(lifecycle),
            storeFactory = DefaultStoreFactory(),
            api = api,
            database = database,
            settings = editorSettings,
            tools = EditorComponentToolsStub(),
            dispatchers = object : TackleDispatchers by testDispatchers {
                override val io = ioDispatcher
            },
            editorOutput = { componentOutput.add(it) },
        )

    @AfterTest
    fun afterTest() = tearDown()

    @Test
    fun immediateSendBeforeCatalogUsesAccountPreference() = runTest {
        startBeforeCatalog(UserPreferences(language = "ru"), "ru")
        component.onSendButtonClick()
        while (pending.isNotEmpty()) pending.removeLast().run()
        verifySuspend(exactly(1)) { api.sendStatus(matching { it.language == "ru" }) }
    }

    @Test
    fun staleSessionCannotApplyOrSend() = runTest {
        everySuspend { database.getCachedInstanceInfo() } returns flowOf(Instances.instanceInfo)
        setUp()
        component.onTextInput("Draft", 2 to 4)
        component.openSchedule()
        val request = checkNotNull(component.model.value.scheduleRequest)
        editorSettings.currentSession = false
        component.applySchedule(request, LocalDateTime.parse("2100-01-01T12:15"))
        component.dismissSchedule(request)
        component.onSendButtonClick()
        assertThat(component.model.value.schedule).isEqualTo(null)
        assertThat(component.model.value.statusText).isEqualTo("Draft")
        verifySuspend(exactly(0)) { api.sendStatusScheduled(any()) }
        verifySuspend(exactly(0)) { api.sendStatus(any()) }
    }

    @Test
    fun scheduledSendBeforeCatalogUsesDeviceLanguage() = runTest {
        startBeforeCatalog(UserPreferences(), "en")
        component.scheduleTestPost()
        component.onSendButtonClick()
        while (pending.isNotEmpty()) pending.removeLast().run()
        verifySuspend(exactly(1)) { api.sendStatusScheduled(matching { it.language == "en" }) }
    }

    private fun startBeforeCatalog(defaults: UserPreferences, expected: String) {
        everySuspend { database.getCachedInstanceInfo() } returns flowOf(Instances.instanceInfo)
        editorSettings = EditorComponentSettingsStub(defaults).apply { lastSelectedLanguageCode = "" }
        ioDispatcher = queuedIo
        setUp()
        // Let the limit arrive ahead of the header catalog. Unknown limits prohibit sending.
        while (!component.model.value.instanceInfoLoaded && pending.isNotEmpty()) pending.removeLast().run()
        assertThat(component.model.value.instanceInfoLoaded).isEqualTo(true)
        component.onTextInput("Draft", 5 to 5)
        val header = component.header.model.value
        assertThat(header.availableLocales).isEqualTo(emptyList())
        assertThat(header.selectedLocale.languageCode).isEqualTo(expected)
    }

    @Test
    fun cancellingPreservesMigratedLanguageAndDoesNotDirtyOrPublishDraft() = runTest {
        everySuspend { database.getCachedInstanceInfo() } returns flowOf(Instances.instanceInfo)
        editorSettings.lastSelectedLanguageCode = "EN"
        editorSettings.lastSelectedLanguageName = "Английский"
        setUp()
        val header = component.header
        assertThat(header.model.value.recentLocales).isEqualTo(listOf(AppLocale("English", "EN")))
        repeat(2) {
            header.onLocalePickerRequest(true)
            component.onBackButtonClick()
            assertThat(component.draftForClose {}).isEqualTo(EditorComponent.Draft.Clean)
        }
        assertThat(editorSettings.lastSelectedLanguageName).isEqualTo("Английский")
        component.onTextInput("Hello", 2 to 4)
        header.onLocalePickerRequest(true)
        component.onSendButtonClick()
        verifySuspend(exactly(0)) { api.sendStatus(any()) }
        header.onLocalePickerRequest(false)
        component.onSendButtonClick()
        verifySuspend(exactly(1)) { api.sendStatus(matching { it.language == "EN" }) }
    }

    @Test
    fun stalePickerCannotChangeDraftHistoryOrPayload() = runTest {
        everySuspend { database.getCachedInstanceInfo() } returns flowOf(Instances.instanceInfo)
        setUp()
        val header = component.header
        header.onLocaleSelect(AppLocale("German", "de"))
        assertThat(component.draftForClose {}).isEqualTo(EditorComponent.Draft.Changed)
        component.onTextInput("Hello", 3 to 4)
        header.onLocalePickerRequest(true)
        val before = header.model.value
        editorSettings.currentSession = false
        header.onLocaleSelect(AppLocale("French", "fr"))
        header.onLocalePickerRequest(false)
        component.onSendButtonClick()
        assertThat(header.model.value).isEqualTo(before)
        assertThat(editorSettings.lastSelectedLanguageCode).isEqualTo("de")
        verifySuspend(exactly(0)) { api.sendStatus(any()) }
    }

    @Test
    fun staleSessionRejectsHintsEmojiPanelAndQueryActions() = runTest {
        everySuspend { api.search(any()) } returns Responses.searchResponseDefault
        everySuspend { database.getCachedInstanceInfo() } returns flowOf(Instances.instanceInfo)
        setUp()
        component.onTextInput("@ab", 3 to 3)
        val hint = component.model.value.suggestions.single()
        editorSettings.currentSession = false
        component.onInputHintSelect(hint)
        component.onEmojisButtonClick()
        component.onEmojiQuery("test")
        component.onEmojiSelect(Instances.emoji)
        assertThat(component.model.value.statusText).isEqualTo("@ab")
        assertThat(component.model.value.statusTextSelection).isEqualTo(3 to 3)
        assertThat(component.emojis.model.value.emojisContentVisible).isEqualTo(false)
        assertThat(component.emojiQuery.value).isEqualTo(null)
    }

    @Test
    fun newPostUsesServerDefaultsInOutgoingPayload() = runTest {
        val config = Instances.instanceConfig.copy(mastodonApiVersion = 7)
        everySuspend { database.getCachedInstanceInfo() } returns flowOf(Instances.instanceInfo.copy(config = config))
        val defaults = UserPreferences(
            visibility = StatusVisibility.UNLISTED,
            language = "ru",
            sensitive = true,
            quoteApprovalPolicy = "followers",
        )
        editorSettings = EditorComponentSettingsStub(defaults).apply {
            lastSelectedLanguageCode = ""
            lastSelectedLanguageName = ""
        }
        setUp()
        assertThat(component.header.model.value.statusVisibility).isEqualTo(StatusVisibility.UNLISTED)
        assertThat(component.header.model.value.selectedLocale.languageCode).isEqualTo("ru")
        assertThat(component.model.value.quoteApprovalPolicy).isEqualTo("followers")
        assertThat(component.model.value.policySelected).isEqualTo(false)
        component.onTextInput("Hello", 5 to 5)
        component.onSendButtonClick()
        verifySuspend(exactly(1)) {
            api.sendStatus(matching {
                it.language == "ru" && it.visibility == StatusVisibility.UNLISTED && it.sensitive &&
                    it.spoilerText.isEmpty() && it.quoteApprovalPolicy == "followers"
            })
        }
    }

    @Test
    fun changingAudienceKeepsTheDraftAndOnlyPublicAudiencesCanChangePolicy() = runTest {
        val config = Instances.instanceConfig.copy(mastodonApiVersion = 7)
        everySuspend { database.getCachedInstanceInfo() } returns flowOf(Instances.instanceInfo.copy(config = config))
        setUp()
        component.header.onStatusVisibilityPickerRequest(true)
        assertThat(component.draftForClose {}).isEqualTo(EditorComponent.Draft.Clean)
        component.onQuoteApprovalPolicySelect("followers")
        assertThat(component.draftForClose {}).isEqualTo(EditorComponent.Draft.Changed)
        val input = "@alex " + "x".repeat(config.statuses.maxCharacters)
        component.header.onStatusVisibilityPickerRequest(false)
        component.onTextInput(input, 3 to 2)
        component.header.onStatusVisibilityPickerRequest(true)
        component.onTextInput(input, 2 to 2)
        for (visibility in listOf(StatusVisibility.PUBLIC, StatusVisibility.UNLISTED)) {
            component.header.onStatusVisibilitySelect(visibility)
            for (policy in listOf("public", "followers", "nobody", null)) {
                component.onQuoteApprovalPolicySelect(policy)
                for (hidden in listOf(StatusVisibility.PRIVATE, StatusVisibility.DIRECT)) {
                    component.header.onStatusVisibilitySelect(hidden)
                    component.onQuoteApprovalPolicySelect(if (policy == null) "public" else null)
                    assertThat(component.model.value.canSetPolicy(hidden)).isEqualTo(false)
                    assertThat(component.header.model.value.statusVisibility).isEqualTo(hidden)
                }
                component.header.onStatusVisibilitySelect(visibility)
                assertThat(component.model.value.quoteApprovalPolicy).isEqualTo(policy)
                assertThat(component.model.value.statusTextSelection).isEqualTo(3 to 2)
                assertThat(component.model.value.statusText).isEqualTo(input)
                assertThat(component.header.model.value.sendButtonAvailable).isEqualTo(false)
            }
        }
        component.header.onStatusVisibilityPickerRequest(false)
        component.onSendButtonClick()
        verifySuspend(exactly(0)) { api.sendStatus(any()) }
    }

    @Test
    fun staleAudienceAndPolicyCallbacksCannotChangeThePreviousAuthorsDraft() = runTest {
        val config = Instances.instanceConfig.copy(mastodonApiVersion = 7)
        everySuspend { database.getCachedInstanceInfo() } returns flowOf(Instances.instanceInfo.copy(config = config))
        setUp()
        component.header.onStatusVisibilitySelect(StatusVisibility.UNLISTED)
        component.onTextInput("Draft", 1 to 3)
        component.onQuoteApprovalPolicySelect("followers")
        component.header.onStatusVisibilityPickerRequest(true)
        component.onSendButtonClick()
        editorSettings.currentSession = false
        component.onQuoteApprovalPolicySelect("public")
        component.header.onStatusVisibilitySelect(StatusVisibility.PUBLIC)
        component.onTextInput("Late", 4 to 4)
        assertThat(component.canAcceptFiles).isEqualTo(false)
        assertThat(component.header.model.value.statusVisibility).isEqualTo(StatusVisibility.UNLISTED)
        assertThat(component.model.value.quoteApprovalPolicy).isEqualTo("followers")
        assertThat(component.model.value.statusTextSelection).isEqualTo(1 to 3)
        assertThat(component.model.value.statusText).isEqualTo("Draft")
        verifySuspend(exactly(0)) { api.sendStatus(any()) }
    }

    @Test
    fun staleAuthorCannotSubmitAnOtherwiseValidDraft() = runTest {
        everySuspend { database.getCachedInstanceInfo() } returns flowOf(Instances.instanceInfo)
        setUp()
        component.onTextInput("Draft", 5 to 5)
        assertThat(component.header.model.value.sendButtonAvailable).isEqualTo(true)
        editorSettings.currentSession = false
        component.onSendButtonClick()
        verifySuspend(exactly(0)) { api.sendStatus(any()) }
        assertThat(component.model.value.statusText).isEqualTo("Draft")
    }

    @Test
    fun manualChangesWinAndUnsupportedPolicyIsOmitted() = runTest {
        val config = Instances.instanceConfig.copy(mastodonApiVersion = 6)
        everySuspend { database.getCachedInstanceInfo() } returns flowOf(Instances.instanceInfo.copy(config = config))
        val defaults = UserPreferences(visibility = StatusVisibility.PRIVATE, language = "ru", quoteApprovalPolicy = "followers")
        editorSettings = EditorComponentSettingsStub(defaults)
        setUp()
        assertThat(component.header.model.value.selectedLocale.languageCode).isEqualTo("en")
        assertThat(component.model.value.quoteApprovalPolicy).isEqualTo(null)
        for (code in listOf("ru", "de", "en", "fr")) {
            component.header.onLocalePickerRequest(true)
            component.header.onLocaleSelect(AppLocale(code, code))
        }
        assertThat(component.header.model.value.recentLocales.map { it.languageCode }).isEqualTo(listOf("fr", "en", "de"))
        component.header.onStatusVisibilitySelect(StatusVisibility.PUBLIC)
        component.onWarningButtonClick()
        component.warning.onTextInput("Spoilers")
        component.onTextInput("Hello", 5 to 5)
        component.onSendButtonClick()
        verifySuspend(exactly(1)) {
            api.sendStatus(matching {
                it.language == "fr" && it.visibility == StatusVisibility.PUBLIC && it.sensitive &&
                    it.spoilerText == "Spoilers" && it.quoteApprovalPolicy == null
            })
        }
    }
}
