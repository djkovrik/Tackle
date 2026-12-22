@file:Suppress("MagicNumber")

package com.sedsoftware.tackle.compose

import androidx.compose.foundation.clickable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.compose.ui.status.content.StatusAttachment
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class StatusFilesTest {
    @Test
    fun englishFiles() = files(Locale.ENGLISH, "File 2", "File 4 unavailable", "Unavailable", "Video")

    @Test
    fun russianFiles() = files(Locale.forLanguageTag("ru"), "Файл 2", "Файл 4 недоступен", "Недоступно", "Видео")

    private fun files(locale: Locale, label: String, missing: String, error: String, video: String) {
        val previous = Locale.getDefault()
        try {
            Locale.setDefault(locale)
            runSkikoComposeUiTest(size = Size(320f, 900f), density = Density(1f, 1.6f)) {
                val clip = MediaAttachment("clip", MediaAttachmentType.VIDEO, "clip", "", "", "", "", null)
                val file = clip.copy(type = MediaAttachmentType.UNKNOWN, id = "notes", url = "https://example.org/a?q=1")
                val remote = file.copy(
                    id = "remote", description = "Race results · Итоговый протокол", url = "", remoteUrl = file.url + "2",
                )
                val blank = file.copy(id = "blank", url = " ", description = "  ")
                val named = blank.copy(id = "named", url = "", description = "Mira")
                val opened = mutableListOf<MediaAttachment>()
                var parentClicks = 0
                setContent {
                    TackleTheme {
                        StatusAttachment(
                            listOf(clip, file, remote, blank, named), false, false, { opened.add(it) }, {}, {},
                            modifier = Modifier.clickable { parentClicks++ },
                        )
                    }
                }
                onNodeWithText(video).assertIsDisplayed().performTouchInput { click() }
                onNodeWithText(missing).assertIsNotEnabled().performTouchInput { click() }
                onNodeWithText("Mira · $error").assertIsNotEnabled().performTouchInput { click() }
                onNodeWithText(label).assertHeightIsAtLeast(48.dp).requestFocus().performKeyInput { pressKey(Key.Enter) }
                onNodeWithText(remote.description).assertIsDisplayed().performTouchInput { click() }
                runOnIdle {
                    assertEquals(listOf(clip, file, remote), opened)
                    assertEquals(0, parentClicks)
                }
            }
        } finally {
            Locale.setDefault(previous)
        }
    }
}
