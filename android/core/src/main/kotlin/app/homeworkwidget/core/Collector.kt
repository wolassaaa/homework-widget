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
    private val HTML_TAG_REGEX = Regex("""<[^>]+>""")
    private val MULTI_SPACE_REGEX = Regex("""[ \t\u00A0]+""")
    private val MULTI_NL_REGEX = Regex("""\n{3,}""")

    internal fun stripHtml(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw
            .replace(Regex("""(?i)<br\s*/?>"""), "\n")
            .replace(Regex("""(?i)</p>|</div>|</li>"""), "\n")
            .replace(HTML_TAG_REGEX, "")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .lines()
            .joinToString("\n") { it.replace(MULTI_SPACE_REGEX, " ").trim() }
            .replace(MULTI_NL_REGEX, "\n\n")
            .trim()
        return cleaned.takeIf { it.isNotEmpty() }
    }

    private fun parsePercentNumber(raw: String?): Double? {
        if (raw.isNullOrBlank()) return null
        val num = WEIGHT_NUMBER_REGEX.find(raw)?.groupValues?.get(1)?.toDoubleOrNull() ?: return null
        return num.takeIf { it in 0.0..100.0 }
    }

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
                        val feedback = stripHtml(gi.field("feedback").str())
                        val letter = gi.field("lettergradeformatted").str()?.trim()?.takeIf { it.isNotEmpty() && it != "-" }
                        val avgPct = parsePercentNumber(gi.field("averageformatted").str())
                            ?: gi.field("average").dbl()?.let { a -> if (maxScore > 0.0 && a <= maxScore) (a / maxScore * 100.0).coerceIn(0.0, 100.0) else null }
                        val contribPct = parsePercentNumber(gi.field("contributiontocoursetotal").str())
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
                            feedback = feedback,
                            letterGrade = letter,
                            classAveragePercent = avgPct,
                            contributionPercent = contribPct,
                        )
                    }
                }
            }
        }

        // Best-effort read-only fetch of recent course announcements (news forums); never fails refresh.
        val announcements = mutableListOf<CourseAnnouncement>()
        if (courseIds.isNotEmpty()) {
            val (forumsEl, _) = tryRead("mod_forum_get_forums_by_courses", mapOf("courseids" to courseIds))
            val newsForums = forumsEl.arr().orEmpty().filter { it.field("type").str() == "news" }
            val discResponses = inParallel(newsForums.map { f ->
                val fid = f.field("id").long()
                suspend {
                    if (fid != null) tryRead("mod_forum_get_forum_discussions", mapOf("forumid" to fid, "perpage" to 3))
                    else null to false
                }
            })
            val cutoff = now - 30 * DAY
            for ((idx, forum) in newsForums.withIndex()) {
                val cid = forum.field("course").long()
                val cEl = cid?.let { courseById[it] }
                val cShort = cEl.field("shortname").str() ?: ""
                val cFull = cEl.field("fullname").str() ?: ""
                val discBody = discResponses.getOrNull(idx)?.first ?: continue
                for (d in discBody.field("discussions").arr().orEmpty()) {
                    val posted = validTimestamp(d.field("timemodified")) ?: validTimestamp(d.field("created")) ?: continue
                    if (posted < cutoff) continue
                    val did = d.field("discussion").long() ?: d.field("id").long() ?: continue
                    val subject = d.field("subject").str()?.trim().orEmpty().ifEmpty { d.field("name").str()?.trim().orEmpty() }
                    if (subject.isEmpty()) continue
                    val msg = stripHtml(d.field("message").str()) ?: ""
                    val author = d.field("userfullname").str()?.trim()?.takeIf { it.isNotEmpty() }
                    announcements += CourseAnnouncement(
                        id = "ann:$did",
                        course = cShort,
                        courseName = cFull,
                        title = subject,
                        message = msg,
                        author = author,
                        postedAt = posted,
                        url = "$site/mod/forum/discuss.php?d=$did",
                    )
                }
            }
        }
        val sortedAnnouncements = announcements.distinctBy { it.id }.sortedByDescending { it.postedAt }.take(12)

        // Best-effort read-only official course total grades (gradereport_overview_get_course_grades).
        val officialGrades = linkedMapOf<String, String>()
        if (userId != null) {
            val (overviewEl, _) = tryRead("gradereport_overview_get_course_grades", mapOf("userid" to userId))
            for (g in overviewEl.field("grades").arr().orEmpty()) {
                val cid = g.field("courseid").long() ?: continue
                val cShort = courseById[cid].field("shortname").str()?.takeIf { it.isNotBlank() } ?: continue
                val gradeStr = g.field("grade").str()?.trim()?.takeIf { it.isNotEmpty() && it != "-" } ?: continue
                officialGrades[cShort] = gradeStr
            }
        }

        // Best-effort read-only activity completion status to resolve "unknown" non-assign/quiz activities.
        if (userId != null && courseIds.isNotEmpty() && kept.any { it.status == "unknown" }) {
            val compResponses = inParallel(courseIds.map { cid ->
                suspend { tryRead("core_completion_get_activities_completion_status", mapOf("courseid" to cid, "userid" to userId)) }
            })
            val completedCmids = mutableSetOf<Long>()
            for ((body, _) in compResponses) {
                for (st in body.field("statuses").arr().orEmpty()) {
                    val state = st.field("state").long() ?: continue
                    if (state == 1L || state == 2L) {
                        st.field("cmid").long()?.let { completedCmids += it }
                    }
                }
            }
            if (completedCmids.isNotEmpty()) {
                for (r in kept) {
                    if (r.status == "unknown") {
                        val cmid = r.item.id.substringAfter(':', "").toLongOrNull()
                        if (cmid != null && cmid in completedCmids) r.status = "submitted"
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
        return Snapshot(
            fetchedAt = now,
            items = items,
            errors = errors,
            grades = collectedGrades,
            announcements = sortedAnnouncements,
            courseOfficialGrades = officialGrades,
        )
    }
}
