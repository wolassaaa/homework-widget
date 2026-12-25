package app.homeworkwidget.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class ViewModelsTest {
    private val hk = ZoneId.of("Asia/Hong_Kong")
    private fun item(id: String, dt: Long?, status: String = "not_submitted", kind: String = "assignment", course: String = "COMP3015") =
        Item(id, "assign", kind, "T$id", course, "$course name", dt?.let { NOW + it }, status, "$SITE/mod/assign/view.php?id=1")
    private fun snap(vararg items: Item, at: Long = NOW) = Snapshot(at, items.toList())

    @Test fun linksOnlyAllowMoodle() {
        assertTrue(Links.isAllowed("$SITE/mod/assign/view.php?id=1"))
        assertFalse(Links.isAllowed("http://buelearning.hkbu.edu.hk/mod/assign/view.php?id=1"))
        assertFalse(Links.isAllowed("https://buelearning.hkbu.edu.hk.evil.com/"))
        assertFalse(Links.isAllowed("https://example.com/"))
        assertFalse(Links.isAllowed(null))
    }

    @Test fun listModelGroupsByCourseAndHandlesEmpty() {
        assertEquals(emptyList<CourseGroup>(), listModel(null))
        val groups = listModel(snap(item("a", 9 * D, course = "X"), item("b", D, "submitted", course = "Y"), item("c", 2 * D, course = "Y")))
        assertEquals(listOf("Y", "X"), groups.map { it.course })
        assertEquals(listOf("c", "b"), groups[0].items.map { it.id })
    }

    @Test fun allDoneIsEmptyPendingCount() {
        val groups = listModel(snap(item("a", D, "submitted"), item("b", 2 * D, "submitted")))
        assertTrue(groups.all { it.pending == 0 })
    }

    @Test fun noTokenState() = assertEquals(WidgetModel.NoToken, widgetModel(false, StoredState("no_token", null), null, NOW, hk))

    @Test fun tokenInvalidState() =
        assertEquals(WidgetModel.TokenInvalid, widgetModel(true, StoredState("token_invalid", null), snap(item("a", D)), NOW, hk))

    @Test fun loadingBeforeTheFirstSnapshot() =
        assertEquals(WidgetModel.Loading, widgetModel(true, StoredState("no_token", null), null, NOW, hk))

    @Test fun allDoneState() {
        val m = widgetModel(true, StoredState("ok", null), snap(item("a", D, "submitted")), NOW, hk)
        assertEquals(WidgetModel.AllDone, m)
    }

    @Test fun rowsArePendingByDueWithWords() {
        val m = widgetModel(true, StoredState("ok", null), snap(
            item("late", 9 * D), item("exam", 3 * D + H, kind = "exam"), item("soon", 4 * H),
            item("unk", 2 * D + 23 * H, status = "unknown"), item("done", H, "submitted"),
        ), NOW, hk) as WidgetModel.Items
        assertEquals(4, m.pending)
        assertEquals(listOf("Tsoon", "Tunk", "Texam", "Tlate"), m.rows.map { it.title })
        val first = m.rows[0]
        assertEquals("Tsoon", first.title)
        assertEquals("COMP3015", first.meta)
        assertEquals("4 小时", first.remaining)
        assertEquals("red", first.urgency)
        assertEquals("assignment", first.kind)
        assertEquals("not_submitted", first.status)
        assertEquals("$SITE/mod/assign/view.php?id=1", first.url)
        assertEquals("4", first.countdownNumber)
        assertEquals("小时", first.countdownUnit)
        assertEquals(5, first.countdownSegments)
        assertEquals("COMP3015 · 状态未知", m.rows[1].meta)
        assertEquals("amber", m.rows[1].urgency)
        assertEquals("COMP3015 · 考试", m.rows[2].meta)
        assertNull(m.staleLabel)
    }

    @Test fun staleLabelAfterAnHour() {
        val fetched = NOW
        val fresh = widgetModel(true, StoredState("ok", null), snap(item("a", D), at = fetched), fetched + 59 * 60, hk) as WidgetModel.Items
        assertNull(fresh.staleLabel)
        val old = widgetModel(true, StoredState("stale", fetched), snap(item("a", D), at = fetched), fetched + 61 * 60, hk) as WidgetModel.Items
        val hhmm = java.time.Instant.ofEpochSecond(fetched).atZone(hk).toLocalTime().toString().take(5)
        assertEquals("$hhmm 的数据", old.staleLabel)
        val yesterday = widgetModel(true, StoredState("stale", fetched), snap(item("a", 3 * D), at = fetched), fetched + 30 * H, hk) as WidgetModel.Items
        assertTrue(yesterday.staleLabel!!.contains("/"))
    }

    @Test fun allDoneShowsNextItemIfAny() {
        val m = widgetModel(true, StoredState("ok", null), snap(item("a", D, "submitted")), NOW, hk)
        assertTrue(m is WidgetModel.AllDone)
    }

    @Test fun itemWithoutDueDateSaysSo() {
        val m = widgetModel(true, StoredState("ok", null), snap(item("a", null)), NOW, hk) as WidgetModel.Items
        assertEquals("未定", m.rows[0].remaining)
    }
}
