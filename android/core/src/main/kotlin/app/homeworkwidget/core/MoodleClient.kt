package app.homeworkwidget.core

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** A Moodle failure. The message names only the function and a code: never the token, never a server echo. */
open class MoodleException(val fn: String, val code: String) : Exception("$fn failed: $code")

class TokenInvalidException(fn: String = "moodle") : MoodleException(fn, "invalidtoken")

class NotAllowedException(fn: String) : Exception("Moodle function not allowed: $fn")

interface MoodleCaller {
    suspend fun call(fn: String, params: Map<String, Any?> = emptyMap()): JsonElement
}

/** Read-only Moodle web service client: whitelisted functions, at least 150 ms between calls. */
class MoodleClient(
    siteUrl: String,
    private val token: String,
    private val post: suspend (url: String, form: Map<String, String>) -> Pair<Int, String>,
    private val sleep: suspend (Long) -> Unit,
    private val nowMs: () -> Long,
) : MoodleCaller {
    private val endpoint = siteUrl.trimEnd('/') + "/webservice/rest/server.php"
    private var next: Long? = null
    private val gate = Any()

    override suspend fun call(fn: String, params: Map<String, Any?>): JsonElement {
        if (fn !in ALLOWED_FUNCTIONS) throw NotAllowedException(fn)
        // Each call books its start time, so calls made at once still go out MIN_INTERVAL_MS apart.
        val wait = synchronized(gate) {
            val now = nowMs()
            val start = next?.let { maxOf(now, it) } ?: now
            next = start + MIN_INTERVAL_MS
            start - now
        }
        if (wait > 0) sleep(wait)
        val form = linkedMapOf("wstoken" to token, "wsfunction" to fn, "moodlewsrestformat" to "json")
        for ((k, v) in params) flatten(k, v, form)
        val (status, text) = try {
            post(endpoint, form)
        } catch (e: Exception) {
            throw MoodleException(fn, "network") // never chain: the inner error may echo the token
        }
        if (status !in 200..299) throw MoodleException(fn, "http_$status")
        val body = try {
            Json.parseToJsonElement(text)
        } catch (e: SerializationException) {
            throw MoodleException(fn, "bad_response")
        }
        if (body !is JsonObject && body !is JsonArray) throw MoodleException(fn, "bad_response")
        if (body.field("exception") != null) {
            val code = body.field("errorcode").str() ?: "unknown_error"
            if (code == "invalidtoken") throw TokenInvalidException(fn)
            throw MoodleException(fn, code)
        }
        return body
    }

    companion object {
        val ALLOWED_FUNCTIONS = setOf(
            "core_webservice_get_site_info", "core_enrol_get_users_courses", "core_course_get_contents",
            "core_completion_get_activities_completion_status",
            "core_calendar_get_action_events_by_timesort", "mod_assign_get_assignments", "mod_quiz_get_quizzes_by_courses",
            "mod_assign_get_submission_status", "mod_quiz_get_user_attempts", "gradereport_user_get_grade_items",
            "gradereport_overview_get_course_grades", "mod_forum_get_forums_by_courses", "mod_forum_get_forum_discussions",
        )
        private const val MIN_INTERVAL_MS = 150L

        fun flatten(prefix: String, value: Any?, out: MutableMap<String, String>) {
            when (value) {
                null -> Unit
                is String -> out[prefix] = value
                is Boolean -> out[prefix] = if (value) "1" else "0"
                is Map<*, *> -> for ((k, v) in value) flatten("$prefix[$k]", v, out)
                is Iterable<*> -> value.forEachIndexed { i, v -> flatten("$prefix[$i]", v, out) }
                is Array<*> -> value.forEachIndexed { i, v -> flatten("$prefix[$i]", v, out) }
                else -> out[prefix] = value.toString()
            }
        }
    }
}
