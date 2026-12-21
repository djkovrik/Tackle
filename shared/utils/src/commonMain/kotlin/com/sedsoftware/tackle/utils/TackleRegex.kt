package com.sedsoftware.tackle.utils

object TackleRegex {
    // Kotlin/Native 2.2.21 maps \p{N} to the unsupported IsN class.
    const val NUMBERS = """\p{Nd}\p{Nl}\p{No}"""

    val editorTags: Regex by lazy {
        Regex(
            """#[\p{L}${NUMBERS}_]+|(?<![\p{L}${NUMBERS}_@])@[\p{L}${NUMBERS}_]+(?:@[\p{L}$NUMBERS-]+(?:\.[\p{L}$NUMBERS-]+)*)?"""
        )
    }

    val url: Regex by lazy {
        "((http|ftp|https):/{2})?[\\w\\-_]+(\\.[\\w\\-_]+)+([\\w\\-.,@?^=%&amp;:/~+#]*[\\w\\-@?^=%&amp;/~+#])?".toRegex()
    }

    val hashtagAndMentions: Regex by lazy {
        """#[\u4e00-\u9fa5\w]+|@[\w\u4e00-\u9fa5]+(?:@[\p{L}\d-]+(?:\.[\p{L}\d-]+)+)?""".toRegex()
    }

    val emoji: Regex by lazy {
        ":\\w+:".toRegex()
    }
}
