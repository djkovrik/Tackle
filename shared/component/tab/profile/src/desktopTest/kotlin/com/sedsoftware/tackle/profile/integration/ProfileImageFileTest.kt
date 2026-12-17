package com.sedsoftware.tackle.profile.integration

import assertk.assertThat
import assertk.assertions.isEqualTo
import io.github.vinceglb.filekit.PlatformFile
import kotlinx.coroutines.test.runTest
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContentEquals

class ProfileImageFileTest {
    @Test
    fun selectedImageRetainsItsNameTypeSizeAndBytes() = runTest {
        val file = File.createTempFile("tackle-avatar", ".JPG")
        try {
            val bytes = "profile photo".encodeToByteArray()
            file.writeBytes(bytes)
            val image = PlatformFile(file.absolutePath).wrapProfileImage()
            assertThat(image.name).isEqualTo(file.name)
            assertThat(image.mimeType).isEqualTo("image/jpeg")
            assertThat(image.size).isEqualTo(file.length())
            assertContentEquals(bytes, image.readBytes())
        } finally {
            file.delete()
        }
    }
}
