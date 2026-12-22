package com.sedsoftware.tackle.root.integration

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import com.arkivanov.decompose.DefaultComponentContext
import com.arkivanov.decompose.router.stack.active
import com.arkivanov.essenty.lifecycle.destroy
import com.arkivanov.mvikotlin.main.store.DefaultStoreFactory
import com.sedsoftware.tackle.auth.AuthComponent
import com.sedsoftware.tackle.domain.ComponentOutput
import com.sedsoftware.tackle.domain.TackleException
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import com.sedsoftware.tackle.main.viewmedia.ViewMediaComponent
import com.sedsoftware.tackle.main.viewmedia.integration.ViewMediaComponentDefault
import com.sedsoftware.tackle.network.NetworkModule
import com.sedsoftware.tackle.network.NetworkModuleDependencies
import com.sedsoftware.tackle.root.RootComponent
import com.sedsoftware.tackle.root.gateway.media.ViewMediaComponentApi
import com.sedsoftware.tackle.utils.test.ComponentTest
import com.sun.net.httpserver.HttpServer
import dev.mokkery.mock
import io.github.vinceglb.filekit.PlatformFile
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.publicvalue.multiplatform.oidc.appsupport.CodeAuthFlowFactory
import java.io.File
import java.net.HttpURLConnection.HTTP_UNAUTHORIZED
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test

private const val MESSAGE_TIMEOUT_MS = 10_000L

class MediaDownloadSessionTest : ComponentTest<RootComponent>() {
    private val settings = SessionSettings()
    private val network = NetworkModule(object : NetworkModuleDependencies {
        override val authFlowFactory: CodeAuthFlowFactory get() = error("Unexpected OAuth")
        override val domainProvider = { settings.domainNormalized }
        override val tokenProvider = { settings.token }
    })
    private lateinit var authOutput: (ComponentOutput) -> Unit
    private lateinit var mainOutput: (ComponentOutput) -> Unit

    @BeforeTest
    fun signIn() {
        setUp()
        authOutput(ComponentOutput.Auth.AuthFlowCompleted)
    }

    @AfterTest
    fun close() {
        lifecycle.destroy()
        tearDown()
    }

    @Test
    fun savingUnavailableImageReportsFileErrorAndKeepsSession() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val authorization = AtomicReference<String?>("No request")
        val destination = File.createTempFile("tackle-media", ".jpg")
        try {
            destination.writeText("previous contents")
            server.createContext("/image.jpg") { exchange ->
                authorization.set(exchange.requestHeaders.getFirst("Authorization"))
                exchange.sendResponseHeaders(HTTP_UNAUTHORIZED, -1)
                exchange.close()
            }
            server.start()
            val image = MediaAttachment(
                "1", MediaAttachmentType.IMAGE, "http://127.0.0.1:${server.address.port}/image.jpg", "", "", "", "", null,
            )
            val home = component.childStack.active.instance
            mainOutput(ComponentOutput.SingleStatus.ViewImage(listOf(image), 0, "42"))
            val viewer = component.childStack.active.instance as RootComponent.Child.ViewImage
            val message = async(start = CoroutineStart.UNDISPATCHED) { component.errorMessages.first() }
            requireNotNull(viewer.component.beginPhotoSave(image.id))(PlatformFile(destination.absolutePath))

            assertThat(withTimeout(MESSAGE_TIMEOUT_MS) { message.await() }).isEqualTo(TackleException.FileNotAvailable)
            assertThat(authorization.get()).isNull()
            assertThat(destination.readText()).isEqualTo("previous contents")
            assertThat(viewer.component.model.value.downloadInProgress.single()).isEqualTo(false)
            assertThat(viewer.component.model.value.downloadCompleted.single()).isEqualTo(false)
            assertThat(settings.token).isEqualTo("first")
            assertThat(component.childStack.active.instance).isEqualTo(viewer)
            viewer.component.onBack()
            assertThat(component.childStack.active.instance).isEqualTo(home)
        } finally {
            server.stop(0)
            destination.delete()
        }
    }

    @Test
    fun photoSheetBackAndLogoutInvalidateOldViewer() {
        val images = listOf("1", "2", "3").map {
            MediaAttachment(it, MediaAttachmentType.IMAGE, "file-$it", "", "", "description-$it", "", null)
        }
        mainOutput(ComponentOutput.SingleStatus.ViewImage(images, 0, "42"))
        val viewer = (component.childStack.active.instance as RootComponent.Child.ViewImage).component
        viewer.onPhotoDescription("1")
        val sheet = requireNotNull(component.alternateTextDialog.value.child).instance
        assertThat(sheet.model.value.alternateText.descriptions.single().text).isEqualTo("description-1")
        component.onBack()
        assertThat(component.alternateTextDialog.value.child == null).isEqualTo(true)
        assertThat((component.childStack.active.instance as RootComponent.Child.ViewImage).component).isEqualTo(viewer)
        viewer.onSelectNewItem(2)
        val pending = requireNotNull(viewer.beginPhotoSave("3"))
        viewer.onPhotoDescription("3")
        mainOutput(ComponentOutput.Common.ErrorCaught(TackleException.RemoteServerException(null, HTTP_UNAUTHORIZED, null)))
        assertThat(component.childStack.active.instance is RootComponent.Child.Auth).isEqualTo(true)
        settings.token = "second"
        authOutput(ComponentOutput.Auth.AuthFlowCompleted)
        pending(PlatformFile("expired"))
        viewer.onPhotoDescription("3")
        assertThat(component.alternateTextDialog.value.child == null).isEqualTo(true)
        assertThat(settings.token).isEqualTo("second")
        assertThat(component.childStack.active.instance is RootComponent.Child.Main).isEqualTo(true)
    }

    @Test
    fun mainCallbacksAlreadyHeldBeforeTokenChangeCannotCaptureNewSession() {
        val image = MediaAttachment("i", MediaAttachmentType.IMAGE, "image", "", "", "Private", "", null)
        val held = mainOutput
        settings.token = "new-token"
        held(ComponentOutput.SingleStatus.ViewImage(listOf(image), 0, "42"))
        held(ComponentOutput.SingleStatus.ViewVideo(image.copy(type = MediaAttachmentType.VIDEO), "42"))
        held(ComponentOutput.SingleStatus.AlternateTextClicked("Private"))
        assertThat(component.childStack.active.instance is RootComponent.Child.Main).isEqualTo(true)
        assertThat(component.alternateTextDialog.value.child == null).isEqualTo(true)
    }

    @Test
    fun videoPickerAndDescriptionCannotCrossLogoutOrReopen() {
        val clip = MediaAttachment("v", MediaAttachmentType.VIDEO, "https://example.invalid/v", "", "", "Ferry", "", null)
        fun open(): ViewMediaComponent {
            mainOutput(ComponentOutput.SingleStatus.ViewVideo(clip, "42"))
            return (component.childStack.active.instance as RootComponent.Child.ViewVideo).component
        }
        val first = open()
        val closed = requireNotNull(first.beginVideoSave(clip))
        first.onBack()
        val second = open()
        val expired = requireNotNull(second.beginVideoSave(clip))
        second.onVideoDescription(clip)
        val sheet = requireNotNull(component.alternateTextDialog.value.child).instance
        assertThat(sheet.model.value.alternateText.descriptions.single().text).isEqualTo("Ferry")
        mainOutput(ComponentOutput.Common.ErrorCaught(TackleException.RemoteServerException(null, HTTP_UNAUTHORIZED, null)))
        assertThat(component.childStack.active.instance is RootComponent.Child.Auth).isEqualTo(true)
        settings.token = "second"
        authOutput(ComponentOutput.Auth.AuthFlowCompleted)
        val current = open()
        closed(PlatformFile("closed"))
        expired(PlatformFile("expired"))
        second.onVideoDescription(clip)
        second.onBack()
        assertThat(component.alternateTextDialog.value.child == null).isEqualTo(true)
        assertThat((component.childStack.active.instance as RootComponent.Child.ViewVideo).component).isEqualTo(current)
        assertThat(current.model.value.downloadInProgress.single()).isEqualTo(false)
        assertThat(settings.token).isEqualTo("second")
        current.onBack()
    }

    override fun createComponent(): RootComponent = RootComponentDefault(
        componentContext = DefaultComponentContext(lifecycle),
        dispatchers = testDispatchers,
        session = SessionManager(settings, mock()),
        actions = StatusDependencies(DefaultStoreFactory(), mock(), { settings.ownId }, mock(), mock()) { _, _, _ ->
            error("Unexpected edit")
        },
        authComponent = { _, output ->
            authOutput = output
            mock<AuthComponent>()
        },
        mainComponent = { _, output ->
            mainOutput = output
            RootComponent.Child.Main(mock(), mock())
        },
        mediaComponent = { context, attachments, index, back, output ->
            ViewMediaComponentDefault(
                context, DefaultStoreFactory(), ViewMediaComponentApi(network.unauthorized),
                attachments, index, back, testDispatchers, output,
            )
        },
        editorComponent = { _, _, _, _, _ -> error("Unexpected editor") },
        scheduledComponent = { _, _, _, _ -> error("Unexpected scheduled posts") },
        timelineComponent = { _, _, _, _ -> error("Unexpected timeline") },
        threadComponent = { _, _, _, _ -> error("Unexpected thread") },
    )
}
