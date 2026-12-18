package app.homeworkwidget.core

import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CollectorTest {
    private suspend fun run(c: FixtureCaller, now: Long = NOW) = Collector.collect(c, SITE, now, Classify.DEFAULT_EXAM_KEYWORDS)

    @Test
    fun mergesSourcesDedupesAndFiltersToWindow() = runTest {
        val snap = run(fakeCaller())
        assertEquals(listOf("assign:101", "assign:102", "quiz:201", "turnitintooltwo:301", "workshop:302"), snap.items.map { it.id }.sorted())
        assertEquals(NOW, snap.fetchedAt)
    }

    @Test
    fun fillsKindStatusCourseAndUrl() = runTest {
        val by = run(fakeCaller()).items.associateBy { it.id }
        assertEquals("submitted", by.getValue("assign:101").status)
        assertEquals("not_submitted", by.getValue("assign:102").status)
        assertEquals("exam", by.getValue("quiz:201").kind)
        assertEquals("not_submitted", by.getValue("quiz:201").status)
        assertEquals("unknown", by.getValue("turnitintooltwo:301").status)
        assertEquals(NOW + 6 * D, by.getValue("turnitintooltwo:301").dueAt)
        assertEquals("COMP3015", by.getValue("assign:102").course)
        assertEquals("Database Systems", by.getValue("assign:102").courseName)
        assertEquals("$SITE/mod/assign/view.php?id=102", by.getValue("assign:102").url)
        assertEquals("数据库作业 3", by.getValue("assign:102").title)
    }

    @Test
    fun actionEventsFillAMissingDueDate() = runTest {
        val by = run(fakeCaller()).items.associateBy { it.id }
        assertEquals(NOW + 3 * D, by.getValue("workshop:302").dueAt)
        assertEquals("unknown", by.getValue("workshop:302").status)
    }

    @Test
    fun oneFailedStatusCallMarksOnlyThatItemUnknown() = runTest {
        val c = fakeCaller()
        c.overrides["mod_assign_get_submission_status"] = { p ->
            if (p["assignid"].toString() == "1002") throw MoodleException("mod_assign_get_submission_status", "network")
            c.fixture("mod_assign_get_submission_status", p)
        }
        val snap = run(c)
        val by = snap.items.associateBy { it.id }
        assertEquals("unknown", by.getValue("assign:102").status)
        assertEquals("submitted", by.getValue("assign:101").status)
        assertTrue(snap.errors.isNotEmpty())
    }

    @Test
    fun submittedLeaveAfterDueUnsubmittedStaySevenDays() = runTest {
        val ids = run(fakeCaller(), NOW + 2 * D + 3600).items.map { it.id }
        assertFalse("assign:101" in ids)
        assertTrue("assign:102" in ids)
        val ids2 = run(fakeCaller(), NOW + 8 * D).items.map { it.id }
        assertFalse("assign:102" in ids2)
        assertTrue("quiz:201" in ids2)
    }

    @Test
    fun failedCourseContentsKeepOtherSources() = runTest {
        val c = fakeCaller()
        c.overrides["core_course_get_contents"] = { p ->
            if (p["courseid"].toString() == "9") throw MoodleException("core_course_get_contents", "network")
            c.fixture("core_course_get_contents", p)
        }
        val snap = run(c)
        assertTrue("quiz:201" in snap.items.map { it.id })
        assertTrue("contents:9" in snap.errors)
    }

    @Test
    fun tokenInvalidPropagates() = runTest {
        val c = fakeCaller()
        c.overrides["core_webservice_get_site_info"] = { throw TokenInvalidException() }
        try { run(c); throw AssertionError("nothing thrown") } catch (e: TokenInvalidException) { }
        val c2 = fakeCaller()
        c2.overrides["mod_assign_get_submission_status"] = { throw TokenInvalidException() }
        try { run(c2); throw AssertionError("nothing thrown") } catch (e: TokenInvalidException) { }
    }

    @Test
    fun moduleDueNeedsOneUnambiguousDueLabel() {
        fun m(vararg dates: Pair<String, Long>) = kotlinx.serialization.json.Json.parseToJsonElement(
            """{"dates":[${dates.joinToString(",") { """{"label":"${it.first}","timestamp":${it.second}}""" }}]}""")
        assertEquals(100L, Collector.moduleDue(m("Due:" to 100L, "Opened:" to 50L)))
        assertEquals(100L, Collector.moduleDue(m("截止日期：" to 100L)))
        assertEquals(null, Collector.moduleDue(m("Due" to 100L, "Closes" to 200L)))
        assertEquals(null, Collector.moduleDue(m("Opened" to 100L)))
    }

    private class SlowCaller : MoodleCaller {
        private val inner = fakeCaller()
        private val random = java.util.Random(7)
        private var inFlight = 0
        var maxInFlight = 0
        override suspend fun call(fn: String, params: Map<String, Any?>): JsonElement {
            inFlight++
            maxInFlight = maxOf(maxInFlight, inFlight)
            try {
                delay(20L + random.nextInt(40))
                return inner.call(fn, params)
            } finally { inFlight-- }
        }
    }

    @Test
    fun readsCoursesAndStatusesSeveralAtATimeButNeverMoreThanFour() = runTest {
        val slow = SlowCaller()
        Collector.collect(slow, SITE, NOW, Classify.DEFAULT_EXAM_KEYWORDS)
        assertEquals(4, Collector.MAX_CONCURRENT)
        assertTrue("max in flight ${slow.maxInFlight}", slow.maxInFlight in 2..Collector.MAX_CONCURRENT)
    }

    @Test
    fun slowAndOutOfOrderRepliesGiveTheSameSnapshot() = runTest {
        val quick = run(fakeCaller())
        val slow = Collector.collect(SlowCaller(), SITE, NOW, Classify.DEFAULT_EXAM_KEYWORDS)
        assertEquals(quick.items, slow.items)
        assertEquals(quick.errors, slow.errors)
    }
}
