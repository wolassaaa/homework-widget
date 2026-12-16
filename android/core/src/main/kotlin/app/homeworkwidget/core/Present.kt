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

    fun formatRemaining(dueAt: Long, now: Long): String {
        val diff = dueAt - now
        val a = abs(diff)
        if (diff < 0) return when {
            a < HOUR -> "已过期 ${a / MIN} 分钟"
            a < DAY -> "已过期 ${a / HOUR} 小时"
            else -> "已过期 ${a / DAY} 天"
        }
        if (diff < HOUR) return "${diff / MIN} 分钟"
        if (diff < DAY) return "${diff / HOUR} 小时"
        val days = diff / DAY
        val hours = diff % DAY / HOUR
        return if (diff < 3 * DAY && hours > 0) "$days 天 $hours 时" else "$days 天"
    }

    fun isPending(i: Item): Boolean = i.status != "submitted"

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
