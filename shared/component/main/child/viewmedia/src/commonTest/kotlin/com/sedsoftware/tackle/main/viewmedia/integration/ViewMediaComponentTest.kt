package com.sedsoftware.tackle.main.viewmedia.integration

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import com.arkivanov.decompose.DefaultComponentContext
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

    override fun createComponent(): ViewMediaComponent =
        ViewMediaComponentDefault(
            componentContext = DefaultComponentContext(lifecycle),
            storeFactory = DefaultStoreFactory(),
            api = api,
            attachments = (1..5).map {
                MediaAttachment("id-$it", MediaAttachmentType.IMAGE, "url-$it", "", "", if (it % 2 == 0) " " else "alt-$it", "", null)
            },
            selectedIndex = 0,
            onBackClicked = onBackMock,
            dispatchers = testDispatchers,
            viewMediaOutput = { componentOutput.add(it) },
        )
}
