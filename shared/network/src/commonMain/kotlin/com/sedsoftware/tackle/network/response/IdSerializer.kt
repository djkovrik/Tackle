package com.sedsoftware.tackle.network.response

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonPrimitive

/** Keep the original decimal token even when an instance emits a snowflake as a JSON number. */
internal object IdSerializer : KSerializer<String> {
    override val descriptor = PrimitiveSerialDescriptor("MastodonId", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: String) = encoder.encodeString(value)

    override fun deserialize(decoder: Decoder): String =
        decoder.decodeSerializableValue(JsonPrimitive.serializer()).exactId()
}

internal fun JsonPrimitive.exactId(): String {
    if (!isString && !content.all { it in '0'..'9' }) throw SerializationException("Expected an integer ID")
    return content
}
