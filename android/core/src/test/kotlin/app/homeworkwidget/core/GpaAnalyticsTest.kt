package app.homeworkwidget.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset

class GpaAnalyticsTest {
    @Test
    fun hkbu85And90ScalesMapThresholdsAccurately() {
        assertEquals(GradeBand("A", 4.00), GpaAnalytics.letterAndGpa(86.0, GpaScale.HKBU_85))
        assertEquals(GradeBand("A-", 3.67), GpaAnalytics.letterAndGpa(86.0, GpaScale.HKBU_90))
        assertEquals(GradeBand("A", 4.00), GpaAnalytics.letterAndGpa(91.0, GpaScale.HKBU_90))
        assertEquals(GradeBand("B+", 3.33), GpaAnalytics.letterAndGpa(78.0, GpaScale.HKBU_85))
        assertEquals(GradeBand("F", 0.00), GpaAnalytics.letterAndGpa(35.0, GpaScale.HKBU_85))
    }

    @Test
    fun summarizeComputesWeightedGpaSpreadAndWhatIfSimulation() {
        val records = listOf(
            GradeRecord("g1", "COMP3015", "Database Systems", "Quiz 1", "Quizzes", 80.0, 100.0, 20.0, 1000L),
            GradeRecord("g2", "COMP3015", "Database Systems", "Lab 1", "Assignments", 90.0, 100.0, 20.0, 2000L),
            GradeRecord("g3", "COMP3015", "Database Systems", "Final Exam", "Examinations", null, 100.0, 60.0, null),
            GradeRecord("g4", "MATH2205", "Linear Algebra", "HW 1", "Coursework", 75.0, 100.0, 25.0, 1500L),
        )
        // Base: COMP3015 weighted avg = 85.0 -> A (4.00), MATH2205 = 75.0 -> B+ (3.33)
        val base = GpaAnalytics.summarize(records, GpaScale.HKBU_85)
        assertEquals(3, base.gradedItemCount)
        assertEquals(2, base.courses.size)
        assertNotNull(base.estimatedGpa)
        assertEquals(3.665, base.estimatedGpa!!, 0.01)
        assertTrue(base.optimisticGpa!! >= base.estimatedGpa!!)
        assertTrue(base.conservativeGpa!! <= base.estimatedGpa!!)
        // Trend sorted by gradedAt: Quiz 1 (1000) -> HW 1 (1500) -> Lab 1 (2000)
        assertEquals(listOf("Quiz 1", "HW 1", "Lab 1"), base.trend.map { it.label })

        // What-if: assume 95% on remaining 60% of COMP3015 -> (85*40 + 95*60)/100 = 91.0 -> A even on HKBU_90
        val sim90 = GpaAnalytics.summarize(records, GpaScale.HKBU_90, hypotheticalRemainingPercent = 95.0)
        val comp = sim90.courses.first { it.course == "COMP3015" }
        assertEquals(91.0, comp.projectedPercent!!, 0.01)
        assertEquals("A", comp.letter)
        assertEquals(4.00, comp.gpa!!, 0.001)
    }

    @Test
    fun deadlineLoadSeriesCountsUpcomingDaysAndExams() {
        val now = 1_700_000_000L
        val items = listOf(
            Item("a:1", "assign", "assignment", "HW 1", "COMP3015", "DB", now + 3600, "not_submitted", "https://x", 10.0),
            Item("q:2", "quiz", "exam", "Midterm", "MATH2205", "LA", now + 2 * 86400, "not_submitted", "https://x", 30.0),
            Item("a:3", "assign", "assignment", "Done HW", "COMP3015", "DB", now + 3600, "submitted", "https://x", 10.0),
        )
        val series = GpaAnalytics.deadlineLoadSeries(items, Settings(), now, days = 14, zone = ZoneOffset.UTC)
        assertEquals(14, series.size)
        assertEquals(1, series[0].count)
        assertEquals(1, series[2].count)
        assertTrue(series[2].hasExam)
        assertEquals(30.0, series[2].weightSum, 0.01)
    }

    @Test
    fun courseWeightImpactAndMoodlePermissionsParsingWork() {
        val records = listOf(
            GradeRecord("g1", "COMP3015", "DB", "Quiz 1", "Quizzes", 80.0, 100.0, 20.0, 1000L),
            GradeRecord("g2", "COMP3015", "DB", "Lab 1", "Assignments", 90.0, 100.0, 20.0, 2000L),
            GradeRecord("g3", "COMP3015", "DB", "Final", "Examinations", null, 100.0, 60.0, null),
        )
        val summary = GpaAnalytics.summarize(records, GpaScale.HKBU_85)
        val comp = summary.courses.single()
        // Earned = 20*0.8 + 20*0.9 = 34.0; Lost = 40.0 - 34.0 = 6.0; Needed for 85 on remaining 60% = (85-34)/60*100 = 85.0
        assertEquals(34.0, comp.earnedPoints, 0.01)
        assertEquals(6.0, comp.lostPoints, 0.01)
        assertEquals(85.0, comp.neededForAPercent!!, 0.01)
        assertEquals("Lab 1", comp.impacts.first().record.title)

        val json = kotlinx.serialization.json.Json.parseToJsonElement(
            """{"sitename":"HKBU","functions":[{"name":"gradereport_user_get_grade_items"},{"name":"gradereport_overview_get_course_grades"},{"name":"mod_assign_save_submission"}]}""",
        )
        val perm = MoodlePermissions.parse(json)
        assertEquals(3, perm.totalFunctions)
        assertEquals(2, perm.readOnlyTotal)
        val gradesGroup = perm.groups.first { it.id == "grades" }
        assertEquals(2, gradesGroup.readOnlyFunctions.size)
        assertEquals(
            listOf("gradereport_overview_get_course_grades", "gradereport_user_get_grade_items"),
            gradesGroup.usedByApp,
        )

        assertEquals("Line 1\nLine 2 & more", Collector.stripHtml("<p>Line 1<br>Line 2 &amp; more</p>"))
    }
}
