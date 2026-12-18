package com.sedsoftware.tackle.instance.integration

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isTrue
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.domain.TackleException.RemoteServerException
import com.sedsoftware.tackle.domain.api.InstanceApi
import com.sedsoftware.tackle.domain.model.Announcement
import com.sedsoftware.tackle.domain.model.AnnouncementReaction
import com.sedsoftware.tackle.domain.model.Instance
import com.sedsoftware.tackle.domain.model.InstanceDocument
import com.sedsoftware.tackle.domain.model.Rule
import com.sedsoftware.tackle.instance.InstanceComponent
import com.sedsoftware.tackle.instance.InstanceComponent.Failure
import com.sedsoftware.tackle.instance.InstanceComponent.Section
import com.sedsoftware.tackle.utils.test.ComponentTest
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.everySuspend
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

class InstanceComponentTest : ComponentTest<InstanceComponent>() {
    private val cached = Instance(description = "Local", rules = listOf(Rule("7", "Be kind", "Always")))
    private val row = Announcement("004", "News", false, emptyList())
    private val failure = IllegalStateException("offline")
    private val api = mock<InstanceApi> {
        everySuspend { getServerInfo() } throws failure
        everySuspend { getInstanceDocument(InstanceDocument.EXTENDED_DESCRIPTION) } returns "<p>Welcome</p>"
        everySuspend { getInstanceDocument(InstanceDocument.PRIVACY_POLICY) } throws RemoteServerException(null, 401, null)
        everySuspend { getInstanceDocument(InstanceDocument.TERMS_OF_SERVICE) } returns null
        everySuspend { getAnnouncements() } returns listOf(row)
    }
    private var back = false

    @BeforeTest
    fun before() {
        setUp()
    }

    @AfterTest
    fun after() {
        lifecycle.destroy()
        tearDown()
    }

    @Test
    fun unavailableTermsAndPrivatePolicyDoNotHideRulesOrOtherSections() = runTest {
        val first = component.model.value
        assertThat(first.info).isEqualTo(cached)
        assertThat(first.documents).isEqualTo(mapOf(InstanceDocument.EXTENDED_DESCRIPTION to "<p>Welcome</p>"))
        assertThat(first.errors).isEqualTo(mapOf(Section.INFO to Failure.TEMPORARY, Section.PRIVACY_POLICY to Failure.UNAUTHORIZED))
        assertThat(first.announcements).isEqualTo(listOf(row))
        everySuspend { api.getInstanceDocument(InstanceDocument.PRIVACY_POLICY) } returns "Policy"
        component.onRetryClick(Section.PRIVACY_POLICY)
        assertThat(component.model.value.documents[InstanceDocument.PRIVACY_POLICY]).isEqualTo("Policy")
        verifySuspend(exactly(1)) { api.getAnnouncements() }
        val fresh = cached.copy(description = "Updated")
        everySuspend { api.getServerInfo() } returns fresh
        everySuspend { api.getInstanceDocument(InstanceDocument.PRIVACY_POLICY) } throws RemoteServerException(null, 429, null)
        component.refresh()
        assertThat(component.model.value.info).isEqualTo(fresh)
        assertThat(component.model.value.errors).isEqualTo(mapOf(Section.PRIVACY_POLICY to Failure.RATE_LIMITED))
        assertThat(component.model.value.documents[InstanceDocument.PRIVACY_POLICY]).isEqualTo("Policy")
        everySuspend { api.getInstanceDocument(InstanceDocument.PRIVACY_POLICY) } returns " "
        component.onRetryClick(Section.PRIVACY_POLICY)
        assertThat(component.model.value.documents).isEqualTo(first.documents)
        assertThat(component.model.value.errors.isEmpty()).isTrue()
        assertThat(componentOutput.isEmpty()).isTrue()
        component.onBackClick()
        assertThat(back).isTrue()
    }

    @Test
    fun lostReadResponseIsReconciledAndReactionsReflectNewServerCounts() = runTest {
        everySuspend { api.dismissAnnouncement(row.id) } throws failure
        component.onReadClick(row.id)
        assertThat(component.model.value.failedId).isEqualTo(row.id)
        assertThat(component.model.value.announcements).isEqualTo(listOf(row))
        val read = row.copy(read = true)
        everySuspend { api.dismissAnnouncement(row.id) } returns Unit
        everySuspend { api.getAnnouncements() } returns listOf(read)
        component.onRetryWriteClick()
        assertThat(component.model.value.failedId).isEqualTo(null)
        assertThat(component.model.value.announcements).isEqualTo(listOf(read))
        component.onReadClick(row.id)
        verifySuspend(exactly(1)) { api.dismissAnnouncement(row.id) }
        val reaction = AnnouncementReaction("🎉", 8, true)
        val added = read.copy(reactions = listOf(reaction))
        everySuspend { api.addAnnouncementReaction(row.id, reaction.name) } returns Unit
        everySuspend { api.getAnnouncements() } returns listOf(added)
        component.onReactionClick(row.id, reaction.name)
        assertThat(component.model.value.announcements).isEqualTo(listOf(added))
        val removed = read.copy(reactions = listOf(reaction.copy(count = 7, me = false)))
        everySuspend { api.removeAnnouncementReaction(row.id, reaction.name) } returns Unit
        everySuspend { api.getAnnouncements() } returns listOf(removed)
        component.onReactionClick(row.id, reaction.name)
        assertThat(component.model.value.announcements).isEqualTo(listOf(removed))
        verifySuspend(exactly(1)) { api.addAnnouncementReaction(row.id, reaction.name) }
        verifySuspend(exactly(1)) { api.removeAnnouncementReaction(row.id, reaction.name) }
    }

    override fun createComponent(): InstanceComponent =
        InstanceComponentDefault(
            componentContext = DefaultComponentContext(lifecycle),
            storeFactory = DefaultStoreFactory(),
            api = api,
            initial = { cached },
            sessionActive = { true },
            onBack = { back = true },
            dispatchers = testDispatchers,
        )
}
