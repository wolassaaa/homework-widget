package app.homeworkwidget.core

import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs

data class CourseGroup(val course: String, val courseName: String, val pending: Int, val items: List<Item>)

/** Spec §5: remaining-time text, urgency colour, day buckets, sorting and course groups. Same rules as Windows. */
object Present {
    private const val MIN = 60L
    private const val HOUR = 3600L
    private const val DAY = 86400L

    fun formatRemaining(dueAt: Long, now: Long, s: Strings = Strings.CHINESE): String {
        val diff = dueAt - now
        val a = abs(diff)
        if (diff < 0) return s.overdue(
            when {
                a < HOUR -> s.minutes(a / MIN)
                a < DAY -> s.hours(a / HOUR)
                else -> s.days(a / DAY)
            },
        )
        if (diff < HOUR) return s.minutes(diff / MIN)
        if (diff < DAY) return s.hours(diff / HOUR)
        val days = diff / DAY
        val hours = diff % DAY / HOUR
        return if (diff < 3 * DAY && hours > 0) s.daysHours(days, hours) else s.days(days)
    }

    private val LATE_SUBMISSION_REGEX = Regex("""\b(late\s+submission|late\s+submit)\b|迟交""", RegexOption.IGNORE_CASE)
    private val PAREN_NOTE_REGEX = Regex("""\([^)]*\)""")
    private val STRIP_SUFFIX_REGEX = Regex("""\b(late\s+submission|late\s+submit|submission|dropbox)\b|迟交""", RegexOption.IGNORE_CASE)
    private val WHITESPACE_REGEX = Regex("""\s+""")

    /** Decodes common HTML entities returned by Moodle titles (e.g. "&amp;" -> "&"). */
    fun decodeHtmlEntities(text: String): String = text
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")

    fun isLateSubmission(title: String): Boolean = LATE_SUBMISSION_REGEX.containsMatchIn(decodeHtmlEntities(title))

    /** Normalizes a title so "Case Study 1 Report Late Submission (will be penalised)" matches "Case Study 1 Report Submission". */
    fun baseTitleForLateMatch(title: String): String = decodeHtmlEntities(title)
        .replace(PAREN_NOTE_REGEX, " ")
        .replace(STRIP_SUFFIX_REGEX, " ")
        .replace(WHITESPACE_REGEX, " ")
        .trim()
        .lowercase()

    /**
     * Resolves an item's effective status:
     * 1. Manual override ("submitted" | "not_submitted" | "hidden") wins.
     * 2. For "Late Submission" items: if a matching regular item in the same course is submitted,
     *    or if [settings.hideLateSubmissions] is enabled, return "hidden".
     * 3. Otherwise keep Moodle's status.
     */
    fun effectiveStatus(item: Item, settings: Settings, allItems: List<Item>): String {
        settings.overrides[item.id]?.let { if (it in setOf("submitted", "not_submitted", "hidden")) return it }
        if (isLateSubmission(item.title)) {
            val base = baseTitleForLateMatch(item.title)
            val matchedSubmitted = base.isNotEmpty() && allItems.any { other ->
                other.id != item.id &&
                    other.course == item.course &&
                    !isLateSubmission(other.title) &&
                    baseTitleForLateMatch(other.title) == base &&
                    (settings.overrides[other.id] ?: other.status) == "submitted"
            }
            if (matchedSubmitted || settings.hideLateSubmissions) return "hidden"
        }
        return item.status
    }

    /** Returns items with HTML entities decoded and effective status applied. */
    fun applySettings(items: List<Item>, settings: Settings): List<Item> = items.map { item ->
        val cleanTitle = decodeHtmlEntities(item.title)
        val eff = effectiveStatus(item, settings, items)
        if (cleanTitle == item.title && eff == item.status) item else item.copy(title = cleanTitle, status = eff)
    }

    /** Formats a gradebook weight like 20.0 -> "20%", 12.5 -> "12.5%". Null when missing or non-positive. */
    fun formatWeight(weightPercent: Double?): String? {
        if (weightPercent == null || weightPercent <= 0.0 || weightPercent > 100.0) return null
        val rounded = kotlin.math.round(weightPercent * 10.0) / 10.0
        val text = if (rounded % 1.0 == 0.0) rounded.toInt().toString() else rounded.toString()
        return "$text%"
    }

    /** Splits remaining time into (bigNumber, unitLabel) for hero countdown widgets. */
    fun countdownParts(dueAt: Long?, now: Long, s: Strings = Strings.CHINESE): Pair<String, String> {
        if (dueAt == null) return "—" to s.noDate
        val diff = dueAt - now
        val a = abs(diff)
        if (diff < 0) {
            return when {
                a < HOUR -> "${a / MIN}" to s.overdueUnit(s.unitMin)
                a < DAY -> "${a / HOUR}" to s.overdueUnit(s.unitHour)
                else -> "${a / DAY}" to s.overdueUnit(s.unitDay)
            }
        }
        return when {
            diff < HOUR -> "${diff / MIN}" to s.unitMin
            diff < DAY -> "${diff / HOUR}" to s.unitHour
            else -> {
                val days = diff / DAY
                val hours = diff % DAY / HOUR
                if (diff < 3 * DAY && hours > 0) "$days" to s.unitDayPlusHours(hours)
                else "$days" to s.unitDay
            }
        }
    }

    /** Urgency progress in 1..total segments (higher = closer to deadline). */
    fun countdownSegments(dueAt: Long?, now: Long, total: Int = 5): Int {
        if (dueAt == null) return 1
        val diff = dueAt - now
        if (diff <= 0) return total
        val window = 7.0 * DAY
        val ratio = (1.0 - (diff.toDouble() / window).coerceIn(0.0, 0.92)).coerceIn(0.1, 1.0)
        return kotlin.math.ceil(ratio * total).toInt().coerceIn(1, total)
    }

    fun isPending(i: Item): Boolean = i.status != "submitted" && i.status != "hidden"

    /** "red" | "amber" | "normal" | "done" */
    fun urgency(i: Item, now: Long): String {
        if (!isPending(i)) return "done"
        val due = i.dueAt ?: return "normal"
        return when {
            due - now < DAY -> "red"
            due - now < 3 * DAY -> "amber"
            else -> "normal"
        }
    }

    /** "overdue" | "today" | "week" | "later", by calendar day in the phone's own zone. */
    fun bucket(dueAt: Long, now: Long, zone: ZoneId): String {
        if (dueAt < now) return "overdue"
        val day = { t: Long -> Instant.ofEpochSecond(t).atZone(zone).toLocalDate() }
        if (day(dueAt) == day(now)) return "today"
        if (dueAt - now <= 7 * DAY) return "week"
        return "later"
    }

    private fun dueKey(i: Item) = i.dueAt ?: Long.MAX_VALUE

    fun sortItems(items: List<Item>): List<Item> =
        items.withIndex().sortedWith(compareBy({ if (isPending(it.value)) 0 else 1 }, { dueKey(it.value) }, { it.index })).map { it.value }

    fun groupByCourse(items: List<Item>): List<CourseGroup> {
        val groups = linkedMapOf<String, MutableList<Item>>()
        for (i in sortItems(items)) groups.getOrPut(i.course) { mutableListOf() } += i
        return groups.values.withIndex().sortedWith(compareBy(
            { if (it.value.any(::isPending)) 0 else 1 },
            { g -> (g.value.filter(::isPending).ifEmpty { g.value }).minOf(::dueKey) },
            { it.index },
        )).map { (_, list) -> CourseGroup(list[0].course, list[0].courseName, list.count(::isPending), list) }
    }
}
