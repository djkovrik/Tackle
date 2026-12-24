package com.sedsoftware.tackle.root.integration

import assertk.assertThat
import assertk.assertions.isEqualTo
import com.arkivanov.decompose.ExperimentalDecomposeApi
import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.domain.model.ConversationPage
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.type.StatusVisibility
import com.sedsoftware.tackle.root.RootComponent
import com.sedsoftware.tackle.root.WindowClose
import dev.mokkery.answering.returns
import dev.mokkery.every
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.matcher.matching
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlinx.coroutines.flow.flowOf
import kotlin.test.Test

@OptIn(ExperimentalDecomposeApi::class)
class DirectMessageNavigationTest : ListNavigationFixture() {
    private fun openEmptyInbox(): RootComponent.Child.Inbox {
        val limits = Instance.Config.Statuses(maxCharacters = 500, charactersReservedPerUrl = 23)
        everySuspend { database.getCachedInstanceInfo() } returns flowOf(Instance(config = Instance.Config(statuses = limits)))
        everySuspend { server.getServerEmojis() } returns emptyList()
        everySuspend { database.insertEmojis(any()) } returns Unit
        everySuspend { database.observeEmojis() } returns flowOf(emptyMap())
        every { tools.getAvailableLocales() } returns listOf(AppLocale("English", "en"))
        everySuspend { api.conversations(null) } returns ConversationPage(emptyList(), null)
        home.onInboxClick()
        val inbox = active as RootComponent.Child.Inbox
        val state = inbox.component.model.value
        assertThat(state.available && !state.loading && !state.failed && state.conversations.isEmpty()).isEqualTo(true)
        return inbox
    }

    @Test
    fun newMessageFromEmptyInboxSendsOnlyTheExplicitDirectDraftAndRefreshesInbox() {
        val origin = home
        val inbox = openEmptyInbox()
        inbox.component.onNewMessageClick()
        val draft = (active as RootComponent.Child.Editor).component
        assertThat(draft.model.value.replyVisibility).isEqualTo(StatusVisibility.DIRECT)
        assertThat(draft.model.value.statusText).isEqualTo("")
        assertThat(draft.model.value.recipients).isEqualTo(emptyList<String>())
        for (part in listOf("@@alex", "@alex@", "https://example.org/#@alex", "name++@example.org", "name!@example.org")) {
            val mixed = "@jo private $part"
            draft.onTextInput(mixed, mixed.length to mixed.length)
            val blocked = draft.model.value
            assertThat(blocked.recipients).isEqualTo(listOf("@jo"))
            draft.onSendButtonClick(blocked.schedule, blocked.textRevision)
            assertThat(draft.model.value.statusText).isEqualTo(mixed)
        }
        val body = "Привет, @Jo и @lee@remote.example! @jo 🐟\nmail@example.org https://example.org/@link"
        draft.onTextInput(body, body.length to body.length)
        val rendered = draft.model.value
        assertThat(rendered.recipients).isEqualTo(listOf("@Jo", "@lee@remote.example"))
        verifySuspend(exactly(0)) { api.sendStatus(any()) }
        everySuspend { api.sendStatus(any()) } returns post.copy(visibility = StatusVisibility.DIRECT)
        repeat(2) { draft.onSendButtonClick(rendered.schedule, rendered.textRevision) }
        verifySuspend(exactly(1)) {
            api.sendStatus(matching {
                it.status == body && it.visibility == StatusVisibility.DIRECT && it.inReplyToId.isEmpty() &&
                    it.quotedStatusId == null && it.quoteApprovalPolicy == null && it.scheduledAt == null
            })
        }
        // Mokkery consumes verified calls. Reject any additional payload after the exact match.
        verifySuspend(exactly(0)) { api.sendStatus(any()) }
        verifySuspend(exactly(2)) { api.conversations(null) }
        assertThat(active).isEqualTo(inbox)
        component.onBack()
        assertThat(home).isEqualTo(origin)
    }

    @Test
    fun directDraftDefersPushAndInvalidatesWindowConsentBeforeBackToInbox() {
        val origin = home
        val inbox = openEmptyInbox()
        inbox.component.onNewMessageClick()
        val route = active as RootComponent.Child.Editor
        val draft = route.component
        draft.onTextInput("@jo hello", 9 to 9)
        val window = component.windowClose
        window.request { error("An outdated consent must not close the draft") }
        val prompt = window.prompt.value as WindowClose.Prompt.Confirm
        assertThat(prompt.forms).isEqualTo(setOf(WindowClose.Form.Editor))
        draft.onTextInput("@li hello", 9 to 9)
        prompt.discard()
        assertThat(window.prompt.value).isEqualTo(WindowClose.Prompt.Idle)
        var installationCurrent = true
        component.openPushNotifications { installationCurrent }
        assertThat(active).isEqualTo(route)
        assertThat(draft.model.value.statusText).isEqualTo("@li hello")
        val rendered = draft.model.value
        installationCurrent = false
        component.onBack()
        assertThat(active).isEqualTo(route)
        val stay = checkNotNull(draft.discardRequest.value.request)
        draft.resolveDiscard(stay, false)
        assertThat(draft.model.value.statusText).isEqualTo("@li hello")
        component.onBack()
        draft.resolveDiscard(stay, true)
        assertThat(active).isEqualTo(route)
        draft.resolveDiscard(checkNotNull(draft.discardRequest.value.request), true)
        assertThat(active).isEqualTo(inbox)
        draft.onSendButtonClick(rendered.schedule, rendered.textRevision)
        component.onBack()
        assertThat(home).isEqualTo(origin)
        verifySuspend(exactly(0)) { api.sendStatus(any()) }
    }

    @Test
    fun switchingAccountsAndReturningCannotReactivateAnEarlierDirectDraft() {
        val inbox = openEmptyInbox()
        inbox.component.onNewMessageClick()
        val route = active as RootComponent.Child.Editor
        val draft = route.component
        draft.onTextInput("@jo hello", 9 to 9)
        val rendered = draft.model.value
        val owner = settings.ownId
        val token = settings.token
        settings.ownId = "other"
        settings.token = "other-token"
        draft.onTextInput("@li hello", 9 to 9)
        assertThat(draft.model.value.statusText).isEqualTo("@jo hello")
        draft.onSendButtonClick(rendered.schedule, rendered.textRevision)
        assertThat(inbox.component.model.value.available).isEqualTo(false)
        settings.ownId = owner
        settings.token = token
        draft.onSendButtonClick(rendered.schedule, rendered.textRevision)
        draft.onBackButtonClick()
        assertThat(active).isEqualTo(route)
        verifySuspend(exactly(0)) { api.sendStatus(any()) }
        verifySuspend(exactly(0)) { api.sendStatusScheduled(any()) }
    }
}
