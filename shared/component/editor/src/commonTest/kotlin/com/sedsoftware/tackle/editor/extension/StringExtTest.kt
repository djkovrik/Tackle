package com.sedsoftware.tackle.editor.extension

import assertk.assertThat
import assertk.assertions.isEqualTo
import assertk.assertions.isFalse
import assertk.assertions.isTrue
import com.sedsoftware.tackle.editor.Instances
import com.sedsoftware.tackle.editor.model.EditorInputHintItem
import com.sedsoftware.tackle.editor.store.EditorStore
import kotlin.test.Test

class StringExtTest {

    @Test
    fun decomposedAccentBelongsToTheWholeTag() {
        val state = EditorStore.State(statusText = "#cafe\u0301teria, ok", statusTextSelection = 3 to 3)
        val changed = state.insertHint(EditorInputHintItem.HashTag("cafe"))
        assertThat(changed.statusText).isEqualTo("#cafe, ok")
        assertThat(changed.statusTextSelection).isEqualTo(5 to 5)
    }

    @Test
    fun hasRecipientAcceptsLocalAccountsAndUnicodeDomains() {
        assertThat("@alice".hasRecipient()).isTrue()
        assertThat("Привет, (@bob_2@пример.рф)!".hasRecipient()).isTrue()
        assertThat("@alice@東京.テスト".hasRecipient()).isTrue()
    }

    @Test
    fun hasRecipientRejectsEmailsProfileLinksAndPartialNames() {
        assertThat("почта@example.org".hasRecipient()).isFalse()
        assertThat("https://example.org/@alice".hasRecipient()).isFalse()
        assertThat("ǅ@alice ー@alice 字@alice Ⅳ@alice ²@alice".hasRecipient()).isFalse()
        assertThat("@aliceя".hasRecipient()).isFalse()
    }

    @Test
    fun recipientsKeepFirstSpellingAndOnlyMergeKnownLocalAliases() {
        val text = "👋 (@Jo), @JO@home.example @jo @a.b-c@Пример.рф!\n@A.B-C@пример.РФ @jo@other.example"
        assertThat(text.recipients("HOME.example")).isEqualTo(listOf("@Jo", "@a.b-c@Пример.рф", "@jo@other.example"))
        assertThat(text.recipients()).isEqualTo(listOf("@Jo", "@JO@home.example", "@a.b-c@Пример.рф", "@jo@other.example"))
    }

    @Test
    fun profileAndQueryLinksAndMailNeverSupplyAddresses() {
        val links = "HTTPS://example.org/@one?next=(@two) www.example.org/#@three example.org/path?x:@four"
        val mail = "mail+tag@example.org name+@example.org почта@пример.рф mailto:a@example.org?subject=Hi+@five"
        assertThat("$links $mail".hasRecipient()).isFalse()
        assertThat("$links @www.person $mail @real@東京.テスト".recipients()).isEqualTo(listOf("@www.person", "@real@東京.テスト"))
    }

    @Test
    fun hiddenServerMatchesRequireAnExplicitCorrection() {
        val ambiguous = listOf("https://example.org/#@extra", "@broken@", "x+@example.org", "@@extra", "@nameя",
            "name++@example.org", "name!@example.org")
        for (fragment in ambiguous) {
            assertThat(fragment.recipients()).isEqualTo(emptyList<String>())
            val draft = "@real $fragment"
            assertThat(draft.recipients()).isEqualTo(listOf("@real"))
            assertThat(draft.hasRecipient()).isFalse()
        }
        assertThat("@real mail@example.org https://example.org/@profile".hasRecipient()).isTrue()
    }

    @Test
    fun incompleteAddressesAndUnicodeWordFragmentsAreNeverShortened() {
        val text = "@ @name@ @name@- @a@b@c @aliceя Ⅳ@not e\u0301@no @cafe\u0301 @ok@cafe\u0301.example"
        assertThat(text.recipients()).isEqualTo(listOf("@ok@cafe\u0301.example"))
    }

    private val emoji = Instances.emoji.copy(shortcode = "moon")
    private val hints = mapOf(
        "@mi" to EditorInputHintItem.Account("", "mira", "mira@photo.example"),
        ":mo" to EditorInputHintItem.Emoji("moon", ""),
        "#го" to EditorInputHintItem.HashTag("горы"),
    )

    @Test
    fun hintsReplaceWholeTokenAtMiddleAndEndWithoutChangingPunctuationOrWhitespace() {
        for ((token, hint) in hints) {
            for (tail in listOf("", "  ", "!),\t next\n")) {
                val prefix = "🌿 ("
                val rest = if (tail.isEmpty()) "" else if (token == ":mo") "on:" else "abc"
                val draft = prefix + token + rest + tail
                val cursor = prefix.length + token.length
                val state = EditorStore.State(statusText = draft, statusTextSelection = cursor to cursor)
                val inserted = state.insertHint(hint)
                val end = prefix.length + hint.insertion.length
                assertThat(inserted.statusText).isEqualTo(prefix + hint.insertion + tail)
                assertThat(inserted.statusTextSelection).isEqualTo(end to end)
                assertThat(inserted.statusCharactersLeft).isEqualTo(-1)
            }
        }
    }

    @Test
    fun oversizedHintsKeepMiddleAndEndIncludingTheOriginalCaret() {
        for ((token, hint) in hints) {
            for (tail in listOf("", ", after")) {
                val draft = "a $token$tail"
                val state = EditorStore.State(
                    statusText = draft, statusTextSelection = 5 to 5,
                    statusCharactersLimit = draft.length, statusCharactersLeft = 0,
                )
                val result = state.insertHint(hint)
                assertThat(result.insertionOverflow > 0).isTrue()
                assertThat(result.copy(insertionOverflow = 0)).isEqualTo(state)
            }
        }
    }

    @Test
    fun emojiAtMiddleAndEndIsAtomicAndUsesServerWeights() {
        for (tail in listOf("", "!?")) {
            val prefix = "🌿 https://example.org/a/long/path "
            val cursor = prefix.length
            val state = EditorStore.State(
                statusText = prefix + tail, statusTextSelection = cursor to cursor,
                statusCharactersLimit = 32 + tail.length, statusCharactersLeft = 7,
            )
            val result = state.insertEmoji(emoji)
            assertThat(result.statusText).isEqualTo(prefix + ":moon:" + tail)
            assertThat(result.statusTextSelection).isEqualTo(cursor + 6 to cursor + 6)
            assertThat(result.statusCharactersLeft).isEqualTo(0)
            val blocked = state.copy(spoilerText = "⚠️")
            assertThat(blocked.insertEmoji(emoji)).isEqualTo(blocked.copy(insertionOverflow = 1))
        }
    }

    @Test
    fun reversedSelectionReplacesOnlySelectedTextAndNeverBisectsSurrogatePair() {
        val state = EditorStore.State(statusText = "a🌿b", statusTextSelection = 3 to 1)
        val result = state.insertEmoji(emoji)
        assertThat(result.statusText).isEqualTo("a:moon:b")
        assertThat(result.statusTextSelection).isEqualTo(7 to 7)
        val invalid = state.copy(statusTextSelection = 2 to 2)
        assertThat(invalid.insertEmoji(emoji)).isEqualTo(invalid)
        val exact = state.copy(statusCharactersLimit = 8)
        assertThat(exact.insertEmoji(emoji).statusCharactersLeft).isEqualTo(0)
        val limited = state.copy(statusCharactersLimit = 7)
        assertThat(limited.insertEmoji(emoji)).isEqualTo(limited.copy(insertionOverflow = 1))
    }
}
