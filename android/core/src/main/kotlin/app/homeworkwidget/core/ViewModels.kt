package app.homeworkwidget.core

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

const val MOODLE_SITE = "https://buelearning.hkbu.edu.hk"

object Links {
    /** Only pages of the school's Moodle may be opened from the app or a widget. */
    fun isAllowed(url: String?): Boolean = url != null && url.startsWith("$MOODLE_SITE/")
}

/** Filter tabs on the app's list page. */
enum class ListFilter { ALL, PENDING, SUBMITTED, HIDDEN }

data class ListCounts(val all: Int, val pending: Int, val submitted: Int, val hidden: Int)

data class ListViewState(val groups: List<CourseGroup>, val counts: ListCounts)

/**
 * The app's list page: applies manual overrides / late-submission hiding, filters by status and search query,
 * then groups into one card per course (courses with the nearest open work first).
 */
fun listViewState(
    snapshot: Snapshot?,
    settings: Settings = Settings(),
    filter: ListFilter = ListFilter.ALL,
    query: String = "",
): ListViewState {
    val resolved = Present.applySettings(snapshot?.items.orEmpty(), settings)
    val hiddenItems = resolved.filter { it.status == "hidden" }
    val visibleItems = resolved.filter { it.status != "hidden" }
    val submittedItems = visibleItems.filter { it.status == "submitted" }
    val pendingItems = visibleItems.filter(Present::isPending)
    val counts = ListCounts(
        all = visibleItems.size,
        pending = pendingItems.size,
        submitted = submittedItems.size,
        hidden = hiddenItems.size,
    )
    val pool = when (filter) {
        ListFilter.ALL -> visibleItems
        ListFilter.PENDING -> pendingItems
        ListFilter.SUBMITTED -> submittedItems
        ListFilter.HIDDEN -> hiddenItems
    }
    val q = query.trim()
    val filtered = if (q.isEmpty()) pool else pool.filter { item ->
        item.title.contains(q, ignoreCase = true) ||
            item.course.contains(q, ignoreCase = true) ||
            item.courseName.contains(q, ignoreCase = true)
    }
    return ListViewState(Present.groupByCourse(filtered), counts)
}

/** Backwards-compatible helper: visible items grouped by course. */
fun listModel(snapshot: Snapshot?, settings: Settings = Settings()): List<CourseGroup> =
    listViewState(snapshot, settings, ListFilter.ALL, "").groups

data class WidgetRow(
    val title: String,
    val meta: String,
    val remaining: String,
    val urgency: String,
    val kind: String,
    val status: String,
    val url: String,
    val weightLabel: String? = null,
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

fun widgetModel(
    hasToken: Boolean,
    state: StoredState,
    snapshot: Snapshot?,
    now: Long,
    zone: ZoneId,
    s: Strings = Strings.CHINESE,
    settings: Settings = Settings(),
): WidgetModel {
    if (!hasToken) return WidgetModel.NoToken
    if (state.state == "token_invalid") return WidgetModel.TokenInvalid
    if (snapshot == null) return WidgetModel.Loading
    val pending = Present.sortItems(Present.applySettings(snapshot.items, settings).filter(Present::isPending))
    if (pending.isEmpty()) return WidgetModel.AllDone
    val rows = pending.map { i ->
        val weight = Present.formatWeight(i.weightPercent)
        val parts = buildList {
            if (i.course.isNotBlank()) add(i.course)
            if (weight != null) add(weight)
            when {
                i.kind == "exam" -> add(s.exam)
                i.status == "unknown" -> add(s.statusUnknown)
            }
        }
        WidgetRow(
            title = i.title, meta = parts.joinToString(" · "),
            remaining = i.dueAt?.let { Present.formatRemaining(it, now, s) } ?: s.noDate,
            urgency = Present.urgency(i, now), kind = i.kind, status = i.status, url = i.url,
            weightLabel = weight,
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
