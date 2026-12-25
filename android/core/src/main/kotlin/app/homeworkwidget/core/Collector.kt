package app.homeworkwidget.core

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.json.JsonElement

/** Spec §7: gathers assignments, quizzes and other dated activities into one deduplicated list. */
object Collector {
    private const val DAY = 86400L
    private const val PAST_WINDOW = 7 * DAY
    private const val FUTURE_WINDOW = 30 * DAY
    private val ASSESS_MODULES = setOf("assign", "quiz", "turnitintooltwo", "lesson", "workshop", "choice", "feedback", "h5pactivity")
    private val DUE_LABELS = setOf("due", "due date", "closes", "close", "closing date", "截止日期", "截止时间", "到期日")

    private class Rec(val item: Item) {
        var dueAt = item.dueAt
        var status = item.status
        var weightPercent = item.weightPercent
        var gradeCategory = item.gradeCategory
    }

    private val WEIGHT_NUMBER_REGEX = Regex("""(\d+(?:\.\d+)?)""")

    private fun parseWeightPercent(gradeItem: JsonElement): Double? {
        val raw = gradeItem.field("weightraw").dbl()
        val fromRaw = when {
            raw == null || raw <= 0.0 -> null
            raw <= 1.0 -> raw * 100.0
            raw <= 100.0 -> raw
            else -> null
        }
        if (fromRaw != null) return fromRaw
        val formatted = gradeItem.field("weightformatted").str() ?: return null
        val num = WEIGHT_NUMBER_REGEX.find(formatted)?.groupValues?.get(1)?.toDoubleOrNull() ?: return null
        return num.takeIf { it > 0.0 && it <= 100.0 }
    }

    private fun validTimestamp(v: JsonElement?): Long? = v.long()?.takeIf { it > 0 }

    fun moduleDue(module: JsonElement): Long? {
        val found = mutableSetOf<Long>()
        for (entry in module.field("dates").arr().orEmpty()) {
            val label = (entry.field("label").str() ?: "").trim().trimEnd(':', '：').trim().lowercase()
            if (label in DUE_LABELS) validTimestamp(entry.field("timestamp"))?.let { found += it }
        }
        return found.singleOrNull()
    }

    /** At most this many Moodle requests in flight; MoodleClient still spaces their starts. */
    const val MAX_CONCURRENT = 4

    private suspend fun <T> inParallel(jobs: List<suspend () -> T>): List<T> = coroutineScope {
        val gate = Semaphore(MAX_CONCURRENT)
        jobs.map { job -> async { gate.withPermit { job() } } }.awaitAll()
    }

    suspend fun collect(client: MoodleCaller, siteUrl: String, now: Long, keywords: List<String>): Snapshot {
        val site = siteUrl.trimEnd('/')
        val errors = mutableListOf<String>()

        // Run side by side; failures are recorded afterwards, in order, so errors read the same as one by one.
        suspend fun tryRead(fn: String, p: Map<String, Any?>): Pair<JsonElement?, Boolean> = try {
            client.call(fn, p) to false
        } catch (e: TokenInvalidException) {
            throw e
        } catch (e: Exception) {
            null to true
        }

        suspend fun read(fn: String, p: Map<String, Any?>, label: String): JsonElement? {
            val (body, failed) = tryRead(fn, p)
            if (failed) errors += label
            return body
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

        val contents = inParallel(courseIds.map { id -> suspend { tryRead("core_course_get_contents", mapOf("courseid" to id)) } })
        for ((index, courseId) in courseIds.withIndex()) {
            val (sections, failed) = contents[index]
            if (failed) errors += "contents:$courseId"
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
        val checkable = kept.filter { instanceOf[it.item.id] != null && (it.item.modname == "assign" || it.item.modname == "quiz") }
        val statuses = inParallel(checkable.map { r ->
            val inst = instanceOf.getValue(r.item.id)
            suspend {
                if (r.item.modname == "assign") tryRead("mod_assign_get_submission_status", mapOf("assignid" to inst))
                else tryRead("mod_quiz_get_user_attempts", mapOf("quizid" to inst, "status" to "all"))
            }
        })
        for ((index, r) in checkable.withIndex()) {
            val (body, failed) = statuses[index]
            if (failed) errors += "status:${r.item.id}"
            r.status = if (r.item.modname == "assign") Classify.assignStatus(body) else Classify.quizStatus(body)
        }

        val userId = info.field("userid").long()
        val gradeReports = if (userId != null && courseIds.isNotEmpty()) {
            inParallel(courseIds.map { cid ->
                suspend { tryRead("gradereport_user_get_grade_items", mapOf("courseid" to cid, "userid" to userId)) }
            })
        } else emptyList()
        val collectedGrades = mutableListOf<GradeRecord>()
        for ((index, courseId) in courseIds.withIndex()) {
            val body = gradeReports.getOrNull(index)?.first ?: continue
            val courseEl = courseById[courseId]
            val courseShort = courseEl.field("shortname").str() ?: ""
            val courseFull = courseEl.field("fullname").str() ?: ""
            for (ug in body.field("usergrades").arr().orEmpty()) {
                val gradeItems = ug.field("gradeitems").arr().orEmpty()
                val categoryNames = mutableMapOf<Long, String>()
                for (gi in gradeItems) {
                    if (gi.field("itemtype").str() == "category") {
                        val catId = gi.field("iteminstance").long() ?: gi.field("categoryid").long()
                        val catName = gi.field("itemname").str()?.trim()?.takeIf { it.isNotEmpty() }
                        if (catId != null && catName != null) categoryNames[catId] = catName
                    }
                }
                for (gi in gradeItems) {
                    val itemType = gi.field("itemtype").str() ?: continue
                    if (itemType != "mod" && itemType != "manual") continue
                    val weight = parseWeightPercent(gi)
                    val catId = gi.field("categoryid").long()
                    val catName = catId?.let { categoryNames[it] }
                    val rawScore = gi.field("graderaw").dbl()
                    val maxScore = gi.field("grademax").dbl()?.takeIf { it > 0.0 } ?: 100.0
                    val gradedAt = validTimestamp(gi.field("gradedategraded"))
                    val title = gi.field("itemname").str()?.trim().orEmpty()
                    val giId = gi.field("id").long()

                    if (itemType == "mod") {
                        val mod = gi.field("itemmodule").str()
                        val cmid = gi.field("cmid").long()
                            ?: gi.field("iteminstance").long()?.let { cmidOfInstance["$mod:$it"] }
                        val rec = if (mod != null && cmid != null) records["$mod:$cmid"] else null
                        if (rec != null) {
                            if (weight != null) rec.weightPercent = weight
                            if (catName != null) rec.gradeCategory = catName
                        }
                    }

                    if (rawScore != null || weight != null) {
                        val gradeId = if (giId != null) "grade:$courseId:$giId" else "grade:$courseId:${collectedGrades.size}"
                        collectedGrades += GradeRecord(
                            id = gradeId,
                            course = courseShort,
                            courseName = courseFull,
                            title = title.ifEmpty { catName ?: courseShort },
                            category = catName,
                            score = rawScore,
                            maxScore = maxScore,
                            weightPercent = weight,
                            gradedAt = gradedAt,
                        )
                    }
                }
            }
        }

        val items = kept.map { r ->
            val kind = Classify.kind(r.item.modname, r.item.title, keywords, r.gradeCategory)
            r.item.copy(
                kind = kind,
                dueAt = r.dueAt,
                status = r.status,
                weightPercent = r.weightPercent,
                gradeCategory = r.gradeCategory,
            )
        }.filterNot { it.status == "submitted" && it.dueAt != null && it.dueAt < now }
        return Snapshot(fetchedAt = now, items = items, errors = errors, grades = collectedGrades)
    }
}
