package com.sedsoftware.tackle.profile.integration

import assertk.assertThat
import assertk.assertions.isEqualTo
import io.github.vinceglb.filekit.PlatformFile
import kotlinx.coroutines.test.runTest
import java.io.File
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertContentEquals

class ProfileImageFileTest {
    @Test
    fun fileGrowingAfterSelectionCannotExceedReadBudget() = runTest {
        val file = File.createTempFile("tackle-header", ".png")
        try {
            file.writeBytes(byteArrayOf(1))
            val wrapped = PlatformFile(file.absolutePath).wrapProfileImage()
            java.io.RandomAccessFile(file, "rw").use { it.setLength(PROFILE_IMAGE_BYTES + 1) }
            assertFailsWith<IllegalArgumentException> { wrapped.readBytes() }
        } finally {
            file.delete()
        }
    }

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
