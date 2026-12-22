package com.sedsoftware.tackle.domain.model

import kotlinx.serialization.Serializable

/** Text-only navigation data. A mosaic can have just one described photo. */
@Serializable
data class AlternateText(
    val source: Source,
    val descriptions: List<Description>,
) {
    enum class Source { SINGLE, MOSAIC }

    @Serializable
    data class Description(val number: Int?, val text: String)

    constructor(text: String) : this(Source.SINGLE, listOf(Description(null, text)))
}
