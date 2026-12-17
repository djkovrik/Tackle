package com.sedsoftware.tackle.main.viewmedia.domain

import assertk.assertThat
import assertk.assertions.isEqualTo
import com.sedsoftware.tackle.main.viewmedia.ViewMediaComponentGateways
import io.github.vinceglb.filekit.PlatformFile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.single
import kotlinx.coroutines.test.runTest
import java.io.File
import kotlin.test.Test

class FileDownloadDestinationTest {

    @Test
    fun writesAllChunksAndClosesDestinationBeforeCompletion() = runTest {
        val file = File.createTempFile("tackle-media", ".bin")
        try {
            file.writeText("existing contents")
            val api = object : ViewMediaComponentGateways.Api {
                override suspend fun downloadFile(url: String, write: suspend (Flow<ByteArray>) -> Unit): Flow<Float> = flow {
                    write(flowOf("first".encodeToByteArray(), "second".encodeToByteArray()))
                    assertThat(file.readText()).isEqualTo("firstsecond")
                    emit(1f)
                }
            }
            val progress = FileDownloadManager(api).downloadFile("url", PlatformFile(file.absolutePath))
            assertThat(progress.single()).isEqualTo(1f)
        } finally {
            file.delete()
        }
    }
}
