package com.sedsoftware.tackle.network.mapper

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isNotEmpty
import assertk.assertions.isNotNull
import com.sedsoftware.tackle.domain.model.Translation
import com.sedsoftware.tackle.network.response.TranslationResponse
import com.sedsoftware.tackle.utils.test.JsonBasedTest
import kotlinx.coroutines.test.runTest
import kotlin.test.Test

class TranslationMapperTest : JsonBasedTest() {

    @Test
    fun translatedMentionsKeepDistinctProfilesWithAndWithoutQuote() {
        val mentions = mapOf("https://a.example/@jo" to "jo@a.example", "https://b.example/@jo" to "jo@b.example")
        val links = mentions.keys.joinToString(" ") { """<a href="$it" class="mention">@jo</a>""" }
        val html = """<p class="quote-inline">RE: original</p><p>$links</p>"""
        val mapped = TranslationMapper.map(TranslationResponse(content = html), mentions)
        assertThat(mapped.content.endsWith("@jo@a.example @jo@b.example")).isEqualTo(true)
        assertThat(mapped.contentWithoutInlineQuote.trim()).isEqualTo("@jo@a.example @jo@b.example")
    }

    @Test
    fun `translation preserves the fallback for legacy posts only`() {
        val html = """<p class="quote-inline">RE: example</p><p>Comment</p>"""
        val translation = TranslationMapper.map(TranslationResponse(content = html))
        assertThat(translation.content.contains("example")).isEqualTo(true)
        assertThat(translation.contentWithoutInlineQuote.trim()).isEqualTo("Comment")
    }

    @Test
    fun `TranslationMapper should map response to entity`() = runTest {
        // given
        val response: TranslationResponse = responseFromFile("src/commonTest/resources/responses/api_v1_statuses_translate.json")
        // when
        val mapped: Translation = TranslationMapper.map(response)
        // then
        assertThat(mapped.sourceLanguage).isEqualTo("en")
        assertThat(mapped.language).isEqualTo("ru")
        assertThat(mapped.provider).isEqualTo("DeepL.com")
        assertThat(mapped.spoilerText).isEqualTo("Spoiler")
        assertThat(mapped.content).isNotEmpty()
        assertThat(mapped.poll).isNotNull()
        assertThat(mapped.poll?.options?.size).isEqualTo(2)
        assertThat(mapped.attachments.size).isEqualTo(1)
        mapped.poll?.options?.forEach { option ->
            assertThat(option.title).isNotEmpty()
        }
        mapped.attachments.forEach { attachment ->
            assertThat(attachment.id).isNotEmpty()
            assertThat(attachment.description).isNotEmpty()
        }
    }
}
