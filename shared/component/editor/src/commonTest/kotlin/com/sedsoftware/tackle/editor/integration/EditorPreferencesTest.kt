package com.sedsoftware.tackle.editor.integration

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
    private var editorSettings = EditorComponentSettingsStub()
    private val api: EditorComponentGateways.Api = mock {
        everySuspend { getServerEmojis() } returns Responses.emojis
        everySuspend { sendStatus(any()) } returns Responses.statusNormal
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
            dispatchers = testDispatchers,
            editorOutput = { componentOutput.add(it) },
        )

    @AfterTest
    fun afterTest() = tearDown()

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
        component.header.onLocaleSelect(AppLocale("French", "fr"))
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
