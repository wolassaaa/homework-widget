package app.homeworkwidget.core

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/** Lenient readers over Moodle JSON: a missing field, JSON null or a wrong type gives null, never an exception. */
internal fun JsonElement?.obj(): JsonObject? = this as? JsonObject

internal fun JsonElement?.arr(): JsonArray? = this as? JsonArray

internal fun JsonElement?.field(key: String): JsonElement? = (this as? JsonObject)?.get(key)?.takeUnless { it is JsonNull }

internal fun JsonElement?.str(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }?.content

internal fun JsonElement?.long(): Long? = (this as? JsonPrimitive)?.takeUnless { it is JsonNull }?.let { p ->
    p.longOrNull ?: p.doubleOrNull?.toLong() ?: p.content.toLongOrNull()
}

internal fun JsonElement?.dbl(): Double? = (this as? JsonPrimitive)?.takeUnless { it is JsonNull }?.let { p ->
    p.doubleOrNull ?: p.content.toDoubleOrNull()
}
