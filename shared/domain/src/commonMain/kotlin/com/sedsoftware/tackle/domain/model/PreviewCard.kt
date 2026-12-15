package com.sedsoftware.tackle.domain.model

import com.sedsoftware.tackle.domain.model.type.PreviewCardType

data class PreviewCard(
    val url: String,
    val title: String,
    val description: String,
    val type: PreviewCardType,
    val authors: List<PreviewCardAuthor>,
    val providerName: String,
    val providerUrl: String,
    val html: String,
    val width: Int,
    val height: Int,
    val image: String,
    val embedUrl: String,
    val blurhash: String,
) {
    val authorName: String
        get() = authors.firstOrNull { it.name.isNotBlank() }?.name.orEmpty()
}
