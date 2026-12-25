package app.homeworkwidget.core

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ClassifyTest {
    private fun j(s: String) = Json.parseToJsonElement(s)

    @Test
    fun examKeywordWinsOverModname() {
        assertEquals("exam", Classify.kind("quiz", "Midterm Exam"))
        assertEquals("exam", Classify.kind("assign", "COMP3015 期末项目"))
        assertEquals("quiz", Classify.kind("quiz", "Weekly quiz 4"))
        assertEquals("assignment", Classify.kind("assign", "Essay draft"))
        assertEquals("exam", Classify.kind("turnitintooltwo", "Final report"))
        assertEquals("assignment", Classify.kind("workshop", "Peer review"))
    }

    @Test
    fun keywordsAreCaseInsensitiveAndOverridable() {
        assertEquals("exam", Classify.kind("assign", "MIDTERM"))
        assertEquals("assignment", Classify.kind("assign", "Midterm", listOf("quizzz")))
        assertTrue("期中" in Classify.DEFAULT_EXAM_KEYWORDS)
    }

    @Test
    fun assignStatusMapping() {
        assertEquals("submitted", Classify.assignStatus(j("""{"lastattempt":{"submission":{"status":"submitted"}}}""")))
        for (s in listOf("draft", "new", "reopened"))
            assertEquals("not_submitted", Classify.assignStatus(j("""{"lastattempt":{"submission":{"status":"$s"}}}""")))
        assertEquals("not_submitted", Classify.assignStatus(j("""{"lastattempt":null}""")))
        assertEquals("unknown", Classify.assignStatus(j("""{"lastattempt":{"submission":{"status":"weird"}}}""")))
        assertEquals("unknown", Classify.assignStatus(null))
    }

    @Test
    fun quizStatusMapping() {
        assertEquals("submitted", Classify.quizStatus(j("""{"attempts":[{"state":"finished"}]}""")))
        assertEquals("not_submitted", Classify.quizStatus(j("""{"attempts":[{"state":"inprogress"}]}""")))
        assertEquals("not_submitted", Classify.quizStatus(j("""{"attempts":[{"state":"overdue"}]}""")))
        assertEquals("not_submitted", Classify.quizStatus(j("""{"attempts":[]}""")))
        assertEquals("unknown", Classify.quizStatus(j("""{"attempts":[{"state":"abandoned"}]}""")))
        assertEquals("unknown", Classify.quizStatus(j("{}")))
        assertEquals("unknown", Classify.quizStatus(null))
    }

    @Test
    fun gradeCategoryDrivesClassificationAndWeightFormatting() {
        assertEquals("exam", Classify.kind("assign", "Assessment 1", gradeCategory = "Examinations"))
        assertEquals("quiz", Classify.kind("assign", "Week 3 Check", gradeCategory = "Online Quizzes"))
        assertEquals("assignment", Classify.kind("assign", "Lab 2", gradeCategory = "Assignments"))
        assertEquals("20%", Present.formatWeight(20.0))
        assertEquals("12.5%", Present.formatWeight(12.5))
        assertEquals(null, Present.formatWeight(0.0))
        assertEquals(null, Present.formatWeight(null))
    }
}
