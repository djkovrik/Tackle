package com.sedsoftware.tackle.network.internal

import io.ktor.http.HeaderValue
import io.ktor.http.Headers
import io.ktor.http.Url
import io.ktor.http.parseHeaderValue

// Ktor 3.0.3 can consume the next link as part of a quoted rel parameter.
private val linkSeparator = Regex(""",\s*(?=<)""")

internal fun Headers.nextMaxId(): String? = cursor("next", "max_id")

internal fun Headers.nextOffset(): Int? = cursor("next", "offset")?.toIntOrNull()

internal fun Headers.prevMinId(): String? = cursor("prev", "min_id")

private fun Headers.cursor(relation: String, parameter: String): String? =
    getAll("Link").orEmpty()
        .flatMap { it.split(linkSeparator) }
        .flatMap { parseHeaderValue(it) }
        .firstNotNullOfOrNull { link -> link.cursor(relation, parameter) }

private fun HeaderValue.cursor(expected: String, parameter: String): String? {
    val relation = params.firstOrNull { it.name.equals("rel", ignoreCase = true) }?.value
    val matches = relation?.split(' ')?.any { it.equals(expected, ignoreCase = true) } == true
    if (!matches || !value.startsWith('<') || !value.endsWith('>')) return null

    // Keep requests on the configured instance even if the server returns a different origin.
    return runCatching { Url(value.removeSurrounding("<", ">")).parameters[parameter] }
        .getOrNull()
        ?.takeIf { it.isNotBlank() }
}
