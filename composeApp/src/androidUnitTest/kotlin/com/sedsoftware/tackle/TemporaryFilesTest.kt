package com.sedsoftware.tackle

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class TemporaryFilesTest {
    @Test
    fun erasesOnlyTemporaryFilesAndKeepsLiveImageJournals() {
        val sandbox = Files.createTempDirectory("tackle-private-test").toFile()
        try {
            val cache = sandbox.resolve("cache")
            val managed = cache.resolve("sketch/download").apply { mkdirs() }
            val journal = managed.resolve("journal").apply { writeText("index") }
            val user = sandbox.resolve("saved.jpg").apply { writeText("download") }
            val nested = cache.resolve("picker").apply { mkdir() }
            nested.resolve("image.jpg").writeText("temp")
            // Some Windows hosts do not grant symlink privileges.
            runCatching { Files.createSymbolicLink(cache.resolve("link").toPath(), user.toPath()) }
            repeat(2) { eraseTemporaryFiles(cache, setOf(managed)) }
            assertFalse(nested.exists())
            assertFalse(cache.resolve("link").exists())
            assertEquals("index", journal.readText())
            assertEquals("download", user.readText())
        } finally {
            sandbox.deleteRecursively()
        }
    }
}
