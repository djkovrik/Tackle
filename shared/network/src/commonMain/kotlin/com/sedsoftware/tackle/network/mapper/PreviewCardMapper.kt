package com.sedsoftware.tackle.network.mapper

import com.sedsoftware.tackle.domain.model.PreviewCard
import com.sedsoftware.tackle.domain.model.PreviewCardAuthor
import com.sedsoftware.tackle.domain.model.type.PreviewCardType
import com.sedsoftware.tackle.network.response.PreviewCardResponse
import com.sedsoftware.tackle.utils.StringUtils
import com.sedsoftware.tackle.utils.extension.toYoutubeThumbnail

internal object PreviewCardMapper {

    fun map(from: PreviewCardResponse): PreviewCard =
        PreviewCard(
            url = from.url,
            title = from.title,
            description = from.description,
            type = PreviewCardType.entries.firstOrNull { it.name.lowercase() == from.type }
                ?: PreviewCardType.UNKNOWN,
            authors = mapAuthors(from),
            providerName = from.providerName,
            providerUrl = from.providerUrl,
            html = from.html,
            width = from.width,
            height = from.height,
            image = populateImageUrl(originalImage = from.image, contentUrl = from.url, contentProvider = from.providerName),
            embedUrl = from.embedUrl,
            blurhash = from.blurhash,
        )

    private fun mapAuthors(from: PreviewCardResponse): List<PreviewCardAuthor> {
        if (from.authors.isEmpty() && (from.authorName.isNotBlank() || from.authorUrl.isNotBlank())) {
            return listOf(PreviewCardAuthor(name = from.authorName, url = from.authorUrl, account = null))
        }

        return from.authors.map { author ->
            val account = author.account?.let(AccountMapper::map)
            PreviewCardAuthor(
                name = author.name.ifBlank { account?.displayName.orEmpty().ifBlank { account?.username.orEmpty() } },
                url = author.url.ifBlank { account?.url.orEmpty() },
                account = account,
            )
        }
    }

    private fun populateImageUrl(originalImage: String, contentUrl: String, contentProvider: String): String {
        if (originalImage.isNotEmpty() || contentProvider.lowercase() != YOUTUBE_PROVIDER) {
            return originalImage
        }

        val videoId = StringUtils.extractYoutubeId(contentUrl)
        return videoId.toYoutubeThumbnail()
    }

    private const val YOUTUBE_PROVIDER = "youtube"
}
