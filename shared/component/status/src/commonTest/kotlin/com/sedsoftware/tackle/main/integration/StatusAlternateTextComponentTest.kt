package com.sedsoftware.tackle.main.integration

import com.sedsoftware.tackle.domain.model.UserPreferences
import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.stop
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.model.AlternateText
import com.sedsoftware.tackle.domain.model.AppLocale
import com.sedsoftware.tackle.domain.model.Filter
import com.sedsoftware.tackle.domain.model.FilterResult
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.Status
import com.sedsoftware.tackle.domain.model.type.FilterAction
import com.sedsoftware.tackle.domain.model.type.FilterContext
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.main.Responses
import com.sedsoftware.tackle.main.StatusComponent
import com.sedsoftware.tackle.main.StatusComponentGateways
import com.sedsoftware.tackle.utils.test.ComponentTest
import dev.mokkery.answering.returns
import dev.mokkery.every
import dev.mokkery.mock
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

class StatusAlternateTextComponentTest : ComponentTest<StatusComponent>() {
    private val testStatus = Responses.status.copy(poll = null)

    @BeforeTest
    fun beforeTest() = setUp()

    @AfterTest
    fun afterTest() = tearDown()

    @Test
    fun readingPreferenceIsRecheckedIndependentlyOfTheHeldAction() {
        val source = listOf(MediaAttachment("1", MediaAttachmentType.IMAGE, "", "", "", "result", "", null))
        val row = createRow(testStatus.copy(mediaAttachments = source, spoilerText = "Race"))
        val held = { row.onAlternateTextRequest(source) }
        row.onReadingPreferencesChanged(UserPreferences(expandSpoilers = true))
        held()
        row.onReadingPreferencesChanged(UserPreferences(expandSpoilers = false))
        held()
        row.onAlternateTextRequest("result")
        assertThat((componentOutput.single() as ComponentOutput.SingleStatus.AlternateTextClicked).alternateText).isEqualTo(AlternateText("result"))
    }

    @Test
    fun alternateTextRechecksTheCurrentSourceAndBothGates() {
        val image = MediaAttachment("1", MediaAttachmentType.IMAGE, "", "", "", "result", "", null)
        val source = listOf(image)
        val filter = Filter("1", "Race", listOf(FilterContext.HOME), null, FilterAction.WARN, emptyList(), emptyList())
        val warning = FilterResult(filter, emptyList(), emptyList())
        val post = testStatus.copy(mediaAttachments = source, sensitive = true, spoilerText = "Spoiler")
        val row = createRow(post.copy(filtered = listOf(warning)))
        val held = { row.onAlternateTextRequest(source) }
        held()
        row.onFilterToggle(FilterAction.WARN)
        held()
        row.onAlternateTextRequest("result")
        assertThat(componentOutput.isEmpty()).isTrue()
        row.onSpoilerExpandedChange(true)
        held()
        row.onAlternateTextRequest("untrusted")
        row.onFilterToggle(FilterAction.WARN)
        held()
        row.onAlternateTextRequest("result")
        row.onFilterToggle(FilterAction.WARN)
        row.onSpoilerExpandedChange(false)
        held()
        assertThat((componentOutput.single() as ComponentOutput.SingleStatus.AlternateTextClicked).alternateText).isEqualTo(AlternateText("result"))
    }

    @Test
    fun hiddenBlurredRemovedAndReplacedSourcesCannotOpenStaleDescriptions() {
        val image = MediaAttachment("1", MediaAttachmentType.IMAGE, "", "", "", "result", "", null)
        val source = listOf(image)
        val post = testStatus.copy(mediaAttachments = source)
        for (action in listOf(FilterAction.HIDE, FilterAction.BLUR)) {
            val filter = Filter("1", "Race", listOf(FilterContext.HOME), null, action, emptyList(), emptyList())
            val row = createRow(post.copy(filtered = listOf(FilterResult(filter, emptyList(), emptyList()))))
            row.onAlternateTextRequest(source)
            row.onAlternateTextRequest("result")
        }
        listOf(emptyList(), listOf(image.copy(id = "2")), listOf(image.copy(description = "edited"))).forEach {
            createRow(post.copy(mediaAttachments = it)).onAlternateTextRequest(source)
        }
        assertThat(componentOutput.isEmpty()).isTrue()
        createRow(post).onAlternateTextRequest("result")
        assertThat((componentOutput.single() as ComponentOutput.SingleStatus.AlternateTextClicked).alternateText).isEqualTo(AlternateText("result"))
    }

    @Test
    fun mixedSourcesCarryOnlyTheSelectedKindAndCancelThePreviousDescription() {
        val photo = MediaAttachment("1", MediaAttachmentType.IMAGE, "", "", "", "photo", "", null)
        val video = photo.copy(id = "2", type = MediaAttachmentType.VIDEO, description = "clip")
        val source = listOf(video, photo, video.copy(id = "3", description = "  "))
        val row = createRow(testStatus.copy(mediaAttachments = source, sensitive = false, spoilerText = ""))
        row.onAlternateTextRequest(source)
        row.onAlternateTextRequest(source, 0)
        row.onAlternateTextRequest(source, 2)
        row.onAlternateTextRequest(source, 5)
        val requests = componentOutput.map { it as ComponentOutput.SingleStatus.AlternateTextClicked }
        assertThat(requests.map { it.mediaType }).isEqualTo(listOf(MediaAttachmentType.IMAGE, MediaAttachmentType.VIDEO))
        assertThat(requests.map { it.alternateText }).isEqualTo(listOf(AlternateText("photo"), AlternateText("clip")))
        assertThat(requests.map { it.active?.value }).isEqualTo(listOf(false, true))
    }

    @Test
    fun stoppedRowCannotOpenAnAttachmentOrItsDescription() {
        val photo = MediaAttachment("1", MediaAttachmentType.IMAGE, "", "", "", "result", "", null)
        val row = createRow(testStatus.copy(mediaAttachments = listOf(photo), sensitive = false, spoilerText = ""))
        lifecycle.stop()
        row.onAlternateTextRequest(listOf(photo))
        row.onAttachmentClick(photo)
        assertThat(componentOutput.isEmpty()).isTrue()
    }

    @Test
    fun audioPermissionChecksCurrentVisibilityIdentityAndLifecycle() {
        val item = MediaAttachment("1", MediaAttachmentType.AUDIO, "https://example.org/tone", "", "", "", "", null)
        val row = createRow(testStatus.copy(mediaAttachments = listOf(item), spoilerText = "CW", sensitive = true))
        row.onSpoilerExpandedChange(true)
        row.onMediaHiddenChange(false)
        assertThat(row.canAccessAttachment(item)).isTrue()
        row.onMediaHiddenChange(true)
        assertThat(row.canAccessAttachment(item)).isFalse()
        row.onMediaHiddenChange(false)
        row.onSpoilerExpandedChange(false)
        assertThat(row.canAccessAttachment(item)).isFalse()
        row.onSpoilerExpandedChange(true)
        assertThat(row.canAccessAttachment(item.copy(url = "https://example.org/new"))).isFalse()
        row.onReadingPreferencesChanged(null)
        assertThat(row.canAccessAttachment(item)).isFalse()
        row.onReadingPreferencesChanged(UserPreferences())
        assertThat(row.canAccessAttachment(item)).isTrue()
        lifecycle.stop()
        assertThat(row.canAccessAttachment(item)).isFalse()
    }

    @Test
    fun oldMediaClicksRespectBothGatesReadingPreferencesAndIdentity() {
        val types = listOf(MediaAttachmentType.IMAGE, MediaAttachmentType.GIF, MediaAttachmentType.VIDEO, MediaAttachmentType.GIFV)
        for (type in types) {
            val item = MediaAttachment("1", type, "https://example.org/file", "", "", "result", "", null)
            val row = createRow(testStatus.copy(mediaAttachments = listOf(item), spoilerText = "CW", sensitive = true))
            val held = { row.onAttachmentClick(item) }
            row.onMediaHiddenChange(false)
            held()
            row.onSpoilerExpandedChange(true)
            row.onMediaHiddenChange(true)
            held()
            row.onMediaHiddenChange(false)
            row.onAttachmentClick(item.copy(url = "https://example.org/edited"))
            row.onSpoilerExpandedChange(false)
            held()
            val automatic = createRow(testStatus.copy(mediaAttachments = listOf(item), sensitive = false))
            automatic.onReadingPreferencesChanged(UserPreferences(expandMedia = "hide_all"))
            automatic.onAttachmentClick(item)
            automatic.onReadingPreferencesChanged(null)
            automatic.onAttachmentClick(item)
        }
        assertThat(componentOutput.isEmpty()).isTrue()
    }

    override fun createComponent(): StatusComponent = createRow(testStatus)

    private fun createRow(status: Status): StatusComponent = StatusComponentDefault(
        componentContext = DefaultComponentContext(lifecycle),
        storeFactory = DefaultStoreFactory(),
        api = mock(),
        tools = mock<StatusComponentGateways.Tools> { every { getCurrentLocale() } returns AppLocale("English", "en") },
        dispatchers = testDispatchers,
        output = { componentOutput.add(it) },
        status = status,
        extendedInfo = false,
        ownId = "reader",
    )
}
