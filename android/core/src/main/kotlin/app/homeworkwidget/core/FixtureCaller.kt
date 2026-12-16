package app.homeworkwidget.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Serves fixtures.json (times relative to "now") as a Moodle caller: demo mode and tests. */
class FixtureCaller(json: String, now: Long) : MoodleCaller {
    val overrides = mutableMapOf<String, (Map<String, Any?>) -> JsonElement>()
    private val fix: JsonObject = absolute(Json.parseToJsonElement(json), now) as JsonObject

    fun fixture(fn: String, p: Map<String, Any?> = emptyMap()): JsonElement {
        val value = fix[fn] ?: throw MoodleException(fn, "not_in_fixture")
        val byParam = value.field("byParam").str() ?: return value
        val key = p[byParam]?.toString()
        return value.field("values").field(key ?: "") ?: throw MoodleException(fn, "not_in_fixture")
    }

    override suspend fun call(fn: String, params: Map<String, Any?>): JsonElement =
        overrides[fn]?.invoke(params) ?: fixture(fn, params)

    private companion object {
        val TIME_KEYS = setOf("duedate", "timeclose", "timestamp", "timesort", "timemodified")

        fun absolute(value: JsonElement, now: Long): JsonElement = when (value) {
            is JsonObject -> JsonObject(value.mapValues { (k, v) ->
                val rel = if (k in TIME_KEYS) v.long() else null
                if (rel != null) JsonPrimitive(now + rel) else absolute(v, now)
            })
            is JsonArray -> JsonArray(value.map { absolute(it, now) })
            else -> value
        }
    }
}
