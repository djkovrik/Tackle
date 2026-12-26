package com.sedsoftware.tackle.compose.ui.status

import androidx.compose.ui.Modifier

// The enclosing feed can restore focus to the precise link that opened a Root child.
internal class PostLinks(
    val body: Modifier,
    val author: Modifier,
    val quote: Modifier,
    val text: Modifier = Modifier,
    val mention: ((String, Int) -> Unit)? = null,
)

internal val DefaultPostLinks = PostLinks(Modifier, Modifier, Modifier)
