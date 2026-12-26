@file:Suppress("MagicNumber")

package com.sedsoftware.tackle.compose.ui.media

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.sedsoftware.tackle.compose.theme.TackleTheme
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalNavAnimatedVisibilityScope
import com.sedsoftware.tackle.compose.ui.CompositionLocalProviders.LocalSharedTransitionScope
import com.sedsoftware.tackle.compose.ui.status.content.StatusAttachment
import com.sedsoftware.tackle.domain.model.MediaAttachment
import com.sedsoftware.tackle.domain.model.MediaAttachmentInfo
import com.sedsoftware.tackle.domain.model.MediaAttachmentMeta
import com.sedsoftware.tackle.domain.model.type.MediaAttachmentType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import tackle.shared.compose.generated.resources.Res
import tackle.shared.compose.generated.resources.status_image_alt
import tackle.shared.compose.generated.resources.status_play_video
import tackle.shared.compose.generated.resources.status_open_gif
import tackle.shared.compose.generated.resources.status_video

@OptIn(ExperimentalTestApi::class, ExperimentalSharedTransitionApi::class)
class VideoFeedTest {
    @Test
    fun entireMissingCoverAndBadgeOpenExactAttachmentOnce() = runComposeUiTest {
        val info = MediaAttachmentInfo(0, 0, "", 0f, "", 42f, 0L)
        val meta = MediaAttachmentMeta("", 0f, 0, "", 0, 0, 0f, "", "", "", info, null, null)
        val clip = MediaAttachment("v", MediaAttachmentType.VIDEO, "clip", "", "", "", "", meta)
        val unknown = clip.copy(id = "u", meta = meta.copy(original = info.copy(duration = Float.NaN)))
        val gif = clip.copy(id = "g", type = MediaAttachmentType.GIF)
        val gifv = clip.copy(id = "gv", type = MediaAttachmentType.GIFV)
        val current = mutableStateOf(clip)
        val opened = mutableListOf<MediaAttachment>()
        val play = runBlocking { getString(Res.string.status_play_video) }
        val video = runBlocking { getString(Res.string.status_video) }
        setContent {
            TackleTheme {
                androidx.compose.runtime.key(current.value) {
                    StatusAttachment(
                        listOf(current.value), false, false, { opened.add(it) }, { error("Unexpected ALT") }, {},
                        modifier = Modifier.size(320.dp),
                    )
                }
            }
        }
        onNodeWithText("0:42").assertExists()
        onNodeWithContentDescription(play, substring = true).performTouchInput { click(Offset(24f, 24f)) }
        for ((item, label) in listOf(unknown to video, gif to "GIF", gifv to "GIF")) {
            runOnIdle { current.value = item }
            onNodeWithText(label, useUnmergedTree = true).performTouchInput { click() }
        }
        runOnIdle { assertEquals(listOf(clip, unknown, gif, gifv), opened) }
    }

    @Test
    fun scrollingAndReadingAltDoNotOpenVideo() = runComposeUiTest {
        val clip = MediaAttachment("id", MediaAttachmentType.GIFV, "https://example.org/clip?q=1", "", "", "Ferry", "", null)
        val opened = mutableListOf<MediaAttachment>()
        val descriptions = mutableListOf<Int>()
        val alt = runBlocking { getString(Res.string.status_image_alt) }
        val play = runBlocking { getString(Res.string.status_open_gif) + " · Ferry" }
        setContent {
            TackleTheme {
                SharedTransitionLayout {
                    CompositionLocalProvider(LocalSharedTransitionScope provides this) {
                        AnimatedVisibility(true) {
                            CompositionLocalProvider(LocalNavAnimatedVisibilityScope provides this) {
                                LazyColumn(Modifier.size(320.dp, 200.dp).testTag("feed")) {
                                    item { Spacer(Modifier.height(400.dp)) }
                                    item {
                                        StatusAttachment(
                                            attachments = listOf(clip),
                                            hasSensitiveContent = false,
                                            hideSensitiveContent = false,
                                            onContentClick = { opened.add(it) },
                                            onContentAltClick = { descriptions.add(it) },
                                            onSensitiveClick = {},
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        onNodeWithTag("feed").performScrollToIndex(1)
        onNodeWithText(alt).performScrollTo().performClick()
        runOnIdle {
            assertEquals(listOf(0), descriptions)
            assertEquals(emptyList(), opened)
        }
        onNodeWithContentDescription(play).performScrollTo().performClick()
        runOnIdle { assertEquals(listOf(clip), opened) }
    }
}
