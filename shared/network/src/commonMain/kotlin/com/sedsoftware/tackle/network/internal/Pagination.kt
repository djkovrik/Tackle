package com.sedsoftware.tackle.network.internal

import io.ktor.http.HeaderValue
import io.ktor.http.Headers
import io.ktor.http.Url
import io.ktor.http.parseHeaderValue

// Ktor 3.0.3 can consume the next link as part of a quoted rel parameter.
private val linkSeparator = Regex(""",\s*(?=<)""")

internal fun Headers.nextMaxId(): String? = nextParameter("max_id")

internal fun Headers.nextOffset(): Int? = nextParameter("offset")?.toIntOrNull()

private fun Headers.nextParameter(name: String): String? =
    getAll("Link").orEmpty()
        .flatMap { it.split(linkSeparator) }
        .flatMap { parseHeaderValue(it) }
        .firstNotNullOfOrNull { link -> link.nextParameter(name) }

private fun HeaderValue.nextParameter(name: String): String? {
    val relation = params.firstOrNull { it.name.equals("rel", ignoreCase = true) }?.value
    val isNext = relation?.split(' ')?.any { it.equals("next", ignoreCase = true) } == true
    if (!isNext || !value.startsWith('<') || !value.endsWith('>')) return null

    // Keep requests on the configured instance even if the server returns a different origin.
    return runCatching { Url(value.removeSurrounding("<", ">")).parameters[name] }
        .getOrNull()
        ?.takeIf { it.isNotBlank() }
}
