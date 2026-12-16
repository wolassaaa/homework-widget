package app.homeworkwidget.core

import kotlinx.serialization.json.JsonElement

/** Spec §7: gathers assignments, quizzes and other dated activities into one deduplicated list. */
object Collector {
    private const val DAY = 86400L
    private const val PAST_WINDOW = 7 * DAY
    private const val FUTURE_WINDOW = 30 * DAY
    private val ASSESS_MODULES = setOf("assign", "quiz", "turnitintooltwo", "lesson", "workshop", "choice", "feedback", "h5pactivity")
    private val DUE_LABELS = setOf("due", "due date", "closes", "close", "closing date", "截止日期", "截止时间", "到期日")

    private class Rec(val item: Item) { var dueAt = item.dueAt; var status = item.status }

    private fun validTimestamp(v: JsonElement?): Long? = v.long()?.takeIf { it > 0 }

    fun moduleDue(module: JsonElement): Long? {
        val found = mutableSetOf<Long>()
        for (entry in module.field("dates").arr().orEmpty()) {
            val label = (entry.field("label").str() ?: "").trim().trimEnd(':', '：').trim().lowercase()
            if (label in DUE_LABELS) validTimestamp(entry.field("timestamp"))?.let { found += it }
        }
        return found.singleOrNull()
    }

    suspend fun collect(client: MoodleCaller, siteUrl: String, now: Long, keywords: List<String>): Snapshot {
        val site = siteUrl.trimEnd('/')
        val errors = mutableListOf<String>()

        suspend fun read(fn: String, p: Map<String, Any?>, label: String): JsonElement? = try {
            client.call(fn, p)
        } catch (e: TokenInvalidException) {
            throw e
        } catch (e: Exception) {
            errors += label
            null
        }

        val info = client.call("core_webservice_get_site_info")
        val courses = client.call("core_enrol_get_users_courses", mapOf("userid" to info.field("userid").long()))
        val courseById = linkedMapOf<Long, JsonElement>()
        for (c in courses.arr().orEmpty()) c.field("id").long()?.let { courseById[it] = c }
        val courseIds = courseById.keys.toList()

        val records = linkedMapOf<String, Rec>()
        val instanceOf = mutableMapOf<String, Long>()
        val cmidOfInstance = mutableMapOf<String, Long>()

        fun put(modname: String, cmid: Long, title: String?, courseId: Long?, dueAt: Long?, url: String?) {
            val id = "$modname:$cmid"
            records[id]?.let { if (it.dueAt == null && dueAt != null) it.dueAt = dueAt; return }
            val course = courseId?.let { courseById[it] }
            records[id] = Rec(Item(
                id = id, modname = modname, kind = Classify.kind(modname, title ?: "", keywords), title = title ?: "",
                course = course.field("shortname").str() ?: "", courseName = course.field("fullname").str() ?: "",
                dueAt = dueAt, status = "unknown",
                url = if (url != null && url.startsWith("$site/")) url else "$site/mod/$modname/view.php?id=$cmid",
            ))
        }

        val assigns = read("mod_assign_get_assignments", mapOf("courseids" to courseIds), "assignments")
        for (course in assigns.field("courses").arr().orEmpty()) for (a in course.field("assignments").arr().orEmpty()) {
            val cmid = a.field("cmid").long() ?: continue
            put("assign", cmid, a.field("name").str(), a.field("course").long() ?: course.field("id").long(), validTimestamp(a.field("duedate")), null)
            a.field("id").long()?.let { instanceOf["assign:$cmid"] = it; cmidOfInstance["assign:$it"] = cmid }
        }

        val quizzes = read("mod_quiz_get_quizzes_by_courses", mapOf("courseids" to courseIds), "quizzes")
        for (q in quizzes.field("quizzes").arr().orEmpty()) {
            val cmid = q.field("coursemodule").long() ?: continue
            put("quiz", cmid, q.field("name").str(), q.field("course").long(), validTimestamp(q.field("timeclose")), null)
            q.field("id").long()?.let { instanceOf["quiz:$cmid"] = it; cmidOfInstance["quiz:$it"] = cmid }
        }

        for (courseId in courseIds) {
            val sections = read("core_course_get_contents", mapOf("courseid" to courseId), "contents:$courseId")
            for (section in sections.arr().orEmpty()) for (m in section.field("modules").arr().orEmpty()) {
                val modname = m.field("modname").str() ?: continue
                val name = m.field("name").str() ?: continue
                val cmid = m.field("id").long() ?: continue
                if (modname !in ASSESS_MODULES) continue
                put(modname, cmid, name, courseId, moduleDue(m), m.field("url").str())
                m.field("instance").long()?.let { inst ->
                    cmidOfInstance["$modname:$inst"] = cmid
                    instanceOf.putIfAbsent("$modname:$cmid", inst)
                }
            }
        }

        val events = read("core_calendar_get_action_events_by_timesort", mapOf("timesortfrom" to now - PAST_WINDOW, "limitnum" to 50), "events")
        for (ev in events.field("events").arr().orEmpty()) {
            val modname = ev.field("modulename").str()
            val cmid = cmidOfInstance["$modname:${ev.field("instance").long()}"] ?: continue
            val record = records["$modname:$cmid"] ?: continue
            if (record.dueAt == null) record.dueAt = validTimestamp(ev.field("timesort"))
        }

        val kept = records.values.filter { r -> r.dueAt.let { it == null || (it >= now - PAST_WINDOW && it <= now + FUTURE_WINDOW) } }
        for (r in kept) {
            val inst = instanceOf[r.item.id] ?: continue
            when (r.item.modname) {
                "assign" -> r.status = Classify.assignStatus(read("mod_assign_get_submission_status", mapOf("assignid" to inst), "status:${r.item.id}"))
                "quiz" -> r.status = Classify.quizStatus(read("mod_quiz_get_user_attempts", mapOf("quizid" to inst, "status" to "all"), "status:${r.item.id}"))
            }
        }

        val items = kept.map { it.item.copy(dueAt = it.dueAt, status = it.status) }
            .filterNot { it.status == "submitted" && it.dueAt != null && it.dueAt < now }
        return Snapshot(fetchedAt = now, items = items, errors = errors)
    }
}
