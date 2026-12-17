package com.sedsoftware.tackle.utils

import com.mohamedrejeb.ksoup.entities.KsoupEntities
import com.mohamedrejeb.ksoup.html.parser.KsoupHtmlHandler
import com.mohamedrejeb.ksoup.html.parser.KsoupHtmlOptions
import com.mohamedrejeb.ksoup.html.parser.KsoupHtmlParser

object StringUtils {

    fun decodeHtml(html: String): String {
        val text = StringBuilder()
        val handler = KsoupHtmlHandler.Builder()
            .onText { text.append(it) }
            .onOpenTag { name, _, _ ->
                if (name == LINE_BREAK || name == PARAGRAPH) text.append('\n')
            }
            .onCloseTag { name, _ ->
                if (name == PARAGRAPH) text.append('\n')
            }
            .build()
        val parser = KsoupHtmlParser(handler = handler, options = KsoupHtmlOptions())
        parser.write(html)
        parser.end()
        return KsoupEntities.decodeHtml(text.toString().trim('\n'))
    }

    fun extractYoutubeId(videoUrl: String): String {
        val regex = YOUTUBE_REGEX.toRegex()
        val matchResult = regex.find(videoUrl)
        matchResult?.groups?.forEach { group ->
            if (group?.value?.length == YOUTUBE_ID_LENGTH) {
                return group.value
            }
        }

        return ""
    }

    private const val LINE_BREAK = "br"
    private const val PARAGRAPH = "p"
    private const val YOUTUBE_ID_LENGTH = 11
    private const val YOUTUBE_REGEX = "^(?:https?:\\/\\/)?(?:www\\.)?(?:youtube\\.com\\/watch\\?v=([a-zA-Z0-9_]+)" +
            "|youtu\\.be\\/([a-zA-Z\\d_]+))(?:&.*)?\$"
}
