package com.sedsoftware.tackle.utils

import com.mohamedrejeb.ksoup.entities.KsoupEntities
import com.mohamedrejeb.ksoup.html.parser.KsoupHtmlHandler
import com.mohamedrejeb.ksoup.html.parser.KsoupHtmlOptions
import com.mohamedrejeb.ksoup.html.parser.KsoupHtmlParser

object StringUtils {

    fun decodeHtml(html: String, mentions: Map<String, String> = emptyMap()): String {
        var inMention = false
        val output = StringBuilder()
        // Ksoup 0.5.0's chained Builder delegates can fail in onEnd after R8 optimization.
        val handler = object : KsoupHtmlHandler {
            override fun onText(text: String) {
                if (!inMention) output.append(text)
            }

            override fun onOpenTag(name: String, attributes: Map<String, String>, isImplied: Boolean) {
                if (name == "a" && "mention" in attributes["class"].orEmpty().split(' ')) {
                    val acct = mentions[attributes["href"]]
                    if (!acct.isNullOrBlank()) {
                        output.append('@').append(acct)
                        inMention = true
                    }
                }
                if (name == LINE_BREAK || name == PARAGRAPH) output.append('\n')
            }

            override fun onCloseTag(name: String, isImplied: Boolean) {
                if (name == "a") inMention = false
                if (name == PARAGRAPH) output.append('\n')
            }
        }
        val parser = KsoupHtmlParser(handler = handler, options = KsoupHtmlOptions())
        parser.write(html)
        parser.end()
        return KsoupEntities.decodeHtml(output.toString().trim('\n'))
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
