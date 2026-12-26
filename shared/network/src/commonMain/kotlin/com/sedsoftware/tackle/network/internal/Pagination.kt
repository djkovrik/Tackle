package com.sedsoftware.tackle.network.internal

import io.ktor.http.HeaderValue
import io.ktor.http.Headers
import io.ktor.http.Url
import io.ktor.http.parseHeaderValue
import kotlinx.serialization.SerializationException

// Ktor 3.0.3 can consume the next link as part of a quoted rel parameter.
private val linkSeparator = Regex(""",\s*(?=<)""")

internal fun Headers.nextMaxId(): String? = cursor("next", "max_id")

internal fun Headers.nextOffset(): Int? = cursor("next", "offset")?.toIntOrNull()

internal fun Headers.prevMinId(): String? = cursor("prev", "min_id")

// A broken continuation must never be mistaken for proof that a record is absent.
internal fun Headers.verifiedNextMaxId(): String? {
    val links = linksFor("next")
    if (links.isEmpty()) return null
    val next = links.singleOrNull()?.cursor("max_id", unique = true)
    return next?.takeUnless { id -> id.any(Char::isWhitespace) } ?: throw SerializationException("Invalid next page")
}

private fun Headers.cursor(relation: String, parameter: String): String? =
    linksFor(relation).firstNotNullOfOrNull { link -> link.cursor(parameter) }

private fun Headers.linksFor(relation: String): List<HeaderValue> =
    getAll("Link").orEmpty()
        .flatMap { it.split(linkSeparator) }
        .flatMap { parseHeaderValue(it) }
        .filter { link ->
            val value = link.params.firstOrNull { it.name.equals("rel", ignoreCase = true) }?.value
            value?.split(' ')?.any { it.equals(relation, ignoreCase = true) } == true
        }

private fun HeaderValue.cursor(parameter: String, unique: Boolean = false): String? {
    if (!value.startsWith('<') || !value.endsWith('>')) return null

    // Keep requests on the configured instance even if the server returns a different origin.
    return runCatching { val values = Url(value.removeSurrounding("<", ">")).parameters.getAll(parameter)
        if (unique) values?.singleOrNull() else values?.firstOrNull() }
        .getOrNull()
        ?.takeIf { it.isNotBlank() }
}
