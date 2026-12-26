package com.sedsoftware.tackle.main.viewmedia.integration

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.essenty.lifecycle.LifecycleRegistry
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.essenty.lifecycle.resume
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.model.AlternateText
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.main.viewmedia.ViewMediaComponent
import com.sedsoftware.tackle.main.viewmedia.ViewMediaComponentGateways
import com.sedsoftware.tackle.utils.test.ComponentTest
import dev.mokkery.answering.returns
import dev.mokkery.every
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verify
import dev.mokkery.verify.VerifyMode.Companion.exactly
import io.github.vinceglb.filekit.PlatformFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

class ViewMediaComponentTest : ComponentTest<ViewMediaComponent>() {

    private val onBackMock: () -> Unit = mock {
        every { invoke() } returns Unit
    }
    private val downloadsFlow: MutableStateFlow<Float> = MutableStateFlow(0f)
    private val api: ViewMediaComponentGateways.Api = mock {
        everySuspend { downloadFile(any(), any()) } returns downloadsFlow
    }

    private val activeModel: ViewMediaComponent.Model
        get() = component.model.value

    @BeforeTest
    fun beforeTest() {
        setUp()
    }

    @AfterTest
    fun afterTest() {
        tearDown()
    }

    @Test
    fun `onBack should call for back callback`() = runTest {
        // given
        // when
        component.onBack()
        // then
        verify(exactly(1)) { onBackMock() }
    }

    @Test
    fun `onSelectNewItem should update model`() = runTest {
        // given
        val newIndex = 4
        // when
        component.onSelectNewItem(newIndex)
        // then
        assertThat(activeModel.selectedIndex).isEqualTo(newIndex)
    }

    @Test
    fun `onDownload should update download progress`() = runTest {
        // given
        val tempProgress = 0.5f
        val destination = PlatformFile("test")
        // when
        component.onDownload(destination)
        downloadsFlow.tryEmit(tempProgress)
        // then
        assertThat(activeModel.selectedIndex).isEqualTo(0)
        assertThat(activeModel.downloadInProgress[0]).isTrue()
        assertThat(activeModel.downloadCompleted[0]).isFalse()
        // when
        downloadsFlow.tryEmit(1f)
        assertThat(activeModel.downloadInProgress[0]).isFalse()
        assertThat(activeModel.downloadCompleted[0]).isTrue()
    }


    @Test
    fun onlyCurrentDescriptionSurvivesUntilSelectionOrClose() = runTest {
        for (index in listOf(0, 1, 2, 4, 3, 0, 4)) {
            component.onSelectNewItem(index)
            val count = componentOutput.size
            component.onPhotoDescription("stale")
            component.onPhotoDescription("id-${index + 1}")
            if (index % 2 == 0) {
                val request = componentOutput.last() as ComponentOutput.SingleStatus.AlternateTextClicked
                assertThat(request.mediaType).isEqualTo(MediaAttachmentType.IMAGE)
                assertThat(request.alternateText).isEqualTo(AlternateText("alt-${index + 1}"))
                assertThat(requireNotNull(request.active).value).isTrue()
            } else {
                assertThat(componentOutput.size).isEqualTo(count)
            }
        }
        component.onSelectNewItem(-1)
        component.onSelectNewItem(5)
        assertThat(activeModel.selectedIndex).isEqualTo(4)
        component.onBack()
        component.onPhotoDescription("id-5")
        assertThat(componentOutput.size).isEqualTo(5)
        componentOutput.forEach {
            assertThat(requireNotNull((it as ComponentOutput.SingleStatus.AlternateTextClicked).active).value).isFalse()
        }
    }

    @Test
    fun slowSaveAndRetryStayWithTheirPhotoAcrossSwipesAndLateResults() = runTest {
        val first = MutableStateFlow(0f)
        val fifth = MutableStateFlow(0f)
        everySuspend { api.downloadFile("url-1", any()) } returns first.map { if (it < 0f) error("failed") else it }
        everySuspend { api.downloadFile("url-5", any()) } returns fifth
        val file = PlatformFile("test")
        val save = requireNotNull(component.beginPhotoSave("id-1"))
        assertThat(component.beginPhotoSave("id-1") == null).isTrue()
        component.onSelectNewItem(4)
        save(file)
        requireNotNull(component.beginPhotoSave("id-5"))(file)
        first.value = 0.25f
        assertThat(activeModel.downloadProgress).isEqualTo(listOf(0.25f, 0f, 0f, 0f, 0f))
        assertThat(activeModel.downloadInProgress).isEqualTo(listOf(true, false, false, false, true))
        first.value = -1f
        assertThat(componentOutput.size).isEqualTo(1)
        assertThat(activeModel.downloadInProgress.first()).isFalse()
        first.value = 0f
        component.onSelectNewItem(0)
        val retry = requireNotNull(component.beginPhotoSave("id-1"))
        save(file)
        assertThat(activeModel.downloadInProgress.first()).isFalse()
        retry(file)
        assertThat(component.beginPhotoSave("id-1") == null).isTrue()
        fifth.value = 1f
        fifth.value = 0.5f
        first.value = 0.75f
        assertThat(activeModel.downloadProgress).isEqualTo(listOf(0.75f, 0f, 0f, 0f, 1f))
        component.onSelectNewItem(4)
        assertThat(component.beginPhotoSave("id-5") == null).isTrue()
        assertThat(activeModel.downloadCompleted.last()).isTrue()
        first.value = 1f
    }

    @Test
    fun cancelledAndClosedPickersCannotStartDownloads() = runTest {
        val cancelled = requireNotNull(component.beginPhotoSave("id-1"))
        cancelled(null)
        val pending = requireNotNull(component.beginPhotoSave("id-1"))
        cancelled(PlatformFile("late"))
        component.onBack()
        pending(PlatformFile("closed"))
        assertThat(activeModel.downloadInProgress.any { it }).isFalse()
        assertThat(component.beginPhotoSave("id-1") == null).isTrue()
    }

    @Test
    fun suspendedVideoPickerRejectsStaleSourcesAndPinsTheOriginalSlot() = runTest {
        val video = activeModel.attachments.first().copy(type = MediaAttachmentType.VIDEO)
        val loop = video.copy(type = MediaAttachmentType.GIFV, url = "url-loop")
        val owner = LifecycleRegistry()
        val viewer = viewer(listOf(video, loop), DefaultComponentContext(owner))
        owner.resume()
        val file = PlatformFile("selected")
        assertThat(viewer.beginPhotoSave(video.id) == null).isTrue()
        assertThat(viewer.beginVideoSave(video.copy(url = loop.url)) == null).isTrue()
        assertThat(viewer.beginVideoSave(video.copy(type = loop.type)) == null).isTrue()
        viewer.onVideoDescription(loop)
        assertThat(componentOutput.isEmpty()).isTrue()
        val cancelled = requireNotNull(viewer.beginVideoSave(video))
        cancelled(null)
        val pending = requireNotNull(viewer.beginVideoSave(video))
        cancelled(file)
        viewer.onSelectNewItem(1)
        assertThat(viewer.beginVideoSave(loop) == null).isTrue()
        pending(file)
        pending(file)
        downloadsFlow.value = 0.5f
        assertThat(viewer.model.value.downloadProgress).isEqualTo(listOf(0.5f, 0f))
        downloadsFlow.value = 1f
        assertThat(viewer.model.value.downloadCompleted).isEqualTo(listOf(true, false))
        val late = requireNotNull(viewer.beginVideoSave(loop))
        viewer.onBack()
        late(file)
        assertThat(viewer.model.value.downloadCompleted).isEqualTo(listOf(true, false))
        owner.destroy()
    }

    override fun createComponent(): ViewMediaComponent = viewer(
        (1..5).map {
            MediaAttachment("id-$it", MediaAttachmentType.IMAGE, "url-$it", "", "", if (it % 2 == 0) " " else "alt-$it", "", null)
        },
        DefaultComponentContext(lifecycle),
    )

    private fun viewer(items: List<MediaAttachment>, context: ComponentContext): ViewMediaComponent =
        ViewMediaComponentDefault(
            componentContext = context,
            storeFactory = DefaultStoreFactory(),
            api = api,
            attachments = items,
            selectedIndex = 0,
            onBackClicked = onBackMock,
            dispatchers = testDispatchers,
            viewMediaOutput = { componentOutput.add(it) },
        )
}
