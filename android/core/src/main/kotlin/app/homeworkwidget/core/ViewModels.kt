package app.homeworkwidget.core

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

const val MOODLE_SITE = "https://buelearning.hkbu.edu.hk"

object Links {
    /** Only pages of the school's Moodle may be opened from the app or a widget. */
    fun isAllowed(url: String?): Boolean = url != null && url.startsWith("$MOODLE_SITE/")
}

/** The app's list page: one card per course, courses with the nearest open work first. */
fun listModel(snapshot: Snapshot?): List<CourseGroup> = Present.groupByCourse(snapshot?.items.orEmpty())

data class WidgetRow(
    val title: String,
    val meta: String,
    val remaining: String,
    val urgency: String,
    val kind: String,
    val status: String,
    val url: String,
)

/** Everything a home-screen widget shows, decided without Android so it can be tested. */
sealed interface WidgetModel {
    data object NoToken : WidgetModel
    data object TokenInvalid : WidgetModel
    data object Loading : WidgetModel
    data object AllDone : WidgetModel
    data class Items(val pending: Int, val rows: List<WidgetRow>, val staleLabel: String?) : WidgetModel
}

private const val STALE_AFTER_SECONDS = 3600L

fun widgetModel(hasToken: Boolean, state: StoredState, snapshot: Snapshot?, now: Long, zone: ZoneId, s: Strings = Strings.CHINESE): WidgetModel {
    if (!hasToken) return WidgetModel.NoToken
    if (state.state == "token_invalid") return WidgetModel.TokenInvalid
    if (snapshot == null) return WidgetModel.Loading
    val pending = Present.sortItems(snapshot.items.filter(Present::isPending))
    if (pending.isEmpty()) return WidgetModel.AllDone
    val rows = pending.map { i ->
        val extra = when {
            i.kind == "exam" -> " · " + s.exam
            i.status == "unknown" -> " · " + s.statusUnknown
            else -> ""
        }
        WidgetRow(
            title = i.title, meta = i.course + extra,
            remaining = i.dueAt?.let { Present.formatRemaining(it, now, s) } ?: s.noDate,
            urgency = Present.urgency(i, now), kind = i.kind, status = i.status, url = i.url,
        )
    }
    return WidgetModel.Items(pending.size, rows, staleLabel(snapshot.fetchedAt, now, zone, s))
}

private fun staleLabel(fetchedAt: Long, now: Long, zone: ZoneId, s: Strings): String? {
    if (now - fetchedAt <= STALE_AFTER_SECONDS) return null
    val at = Instant.ofEpochSecond(fetchedAt).atZone(zone)
    val sameDay = at.toLocalDate() == Instant.ofEpochSecond(now).atZone(zone).toLocalDate()
    return s.dataFrom(at.format(DateTimeFormatter.ofPattern(if (sameDay) "HH:mm" else "M/d HH:mm")))
}
