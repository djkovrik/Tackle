package com.sedsoftware.tackle.network.internal

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import java.io.File

internal fun quoteFixture(targetId: String, quotingId: String): String {
    val fixture = File("src/commonTest/resources/responses/api_v1_statuses_normal.json").readText()
    val post = Json.parseToJsonElement(fixture).jsonObject.getValue("reblog").jsonObject
    val target = JsonObject(post + ("id" to JsonPrimitive(targetId)))
    val quote = Json.parseToJsonElement("""{"state":"accepted","quoted_status":$target}""")
    return JsonObject(post + mapOf("id" to JsonPrimitive(quotingId), "content" to JsonPrimitive("Hello"), "quote" to quote)).toString()
}
