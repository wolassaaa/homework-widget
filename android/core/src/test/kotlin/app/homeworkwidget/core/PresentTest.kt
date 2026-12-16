package app.homeworkwidget.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

class PresentTest {
    private val hk = ZoneId.of("Asia/Hong_Kong")

    private fun it(id: String = "x", course: String = "X", dt: Long?, status: String = "not_submitted") =
        Item(id, "assign", "assignment", id, course, course, dt?.let { NOW + it }, status, "$SITE/mod/assign/view.php?id=1")

    @Test
    fun remainingText() {
        assertEquals("45 分钟", Present.formatRemaining(NOW + 45 * 60, NOW))
        assertEquals("5 小时", Present.formatRemaining(NOW + 5 * H, NOW))
        assertEquals("1 天 6 时", Present.formatRemaining(NOW + D + 6 * H, NOW))
        assertEquals("2 天", Present.formatRemaining(NOW + 2 * D, NOW))
        assertEquals("4 天", Present.formatRemaining(NOW + 4 * D + 3 * H, NOW))
        assertEquals("已过期 2 小时", Present.formatRemaining(NOW - 2 * H, NOW))
        assertEquals("已过期 3 天", Present.formatRemaining(NOW - 3 * D, NOW))
        assertEquals("已过期 10 分钟", Present.formatRemaining(NOW - 10 * 60, NOW))
    }

    @Test
    fun urgencyThresholds() {
        assertEquals("red", Present.urgency(it(dt = 23 * H), NOW))
        assertEquals("red", Present.urgency(it(dt = -1 * H), NOW))
        assertEquals("amber", Present.urgency(it(dt = 71 * H), NOW))
        assertEquals("normal", Present.urgency(it(dt = 73 * H), NOW))
        assertEquals("done", Present.urgency(it(dt = 5 * H, status = "submitted"), NOW))
        assertEquals("normal", Present.urgency(it(dt = null), NOW))
    }

    @Test
    fun lateEveningDeadlineStillCountsAsToday() {
        val tenPm = LocalDateTime.of(2026, 12, 16, 22, 0).atZone(hk).toEpochSecond()
        assertEquals("today", Present.bucket(tenPm + 90 * 60, tenPm, hk))
        assertEquals("1 小时", Present.formatRemaining(tenPm + 90 * 60, tenPm))
        assertEquals("week", Present.bucket(tenPm + 3 * H, tenPm, hk))
        assertEquals("later", Present.bucket(tenPm + 8 * D, tenPm, hk))
        assertEquals("overdue", Present.bucket(tenPm - H, tenPm, hk))
    }

    @Test
    fun bucketUsesLocalZone() {
        val now = LocalDateTime.of(2026, 12, 17, 0, 10).atZone(hk).toEpochSecond()
        val due = LocalDateTime.of(2026, 12, 17, 23, 30).atZone(hk).toEpochSecond()
        assertEquals("today", Present.bucket(due, now, hk))
        assertEquals("week", Present.bucket(due, now, ZoneOffset.UTC))
    }

    @Test
    fun sortAndGroup() {
        val items = listOf(
            it("a", "X", 9 * D),
            it("b", "Y", 1 * D, "submitted"),
            it("c", "Y", 2 * D, "unknown"),
            it("d", "Z", 1 * D, "submitted"),
        )
        assertEquals(listOf("c", "a", "b", "d"), Present.sortItems(items).map { it.id })
        val groups = Present.groupByCourse(items)
        assertEquals(listOf("Y", "X", "Z"), groups.map { it.course })
        assertEquals(listOf("c", "b"), groups[0].items.map { it.id })
        assertEquals(listOf(1, 1, 0), groups.map { it.pending })
    }

    @Test
    fun itemsWithoutADueDateSortAfterDatedOnes() {
        val items = listOf(it("n", dt = null), it("a", dt = D))
        assertEquals(listOf("a", "n"), Present.sortItems(items).map { it.id })
    }
}
