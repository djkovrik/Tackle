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
