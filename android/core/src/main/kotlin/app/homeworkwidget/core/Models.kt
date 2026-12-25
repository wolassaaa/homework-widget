package app.homeworkwidget.core

import kotlinx.serialization.Serializable

/** One assignment, quiz or exam. Times are Unix seconds, as Moodle sends them. */
@Serializable
data class Item(
    val id: String,
    val modname: String,
    val kind: String,
    val title: String,
    val course: String,
    val courseName: String,
    val dueAt: Long?,
    val status: String,
    val url: String,
    /** Percentage weight in the course gradebook (0..100), if configured by the teacher. */
    val weightPercent: Double? = null,
    /** Gradebook category name (e.g. "Examinations", "Quizzes", "Assignments"), if available. */
    val gradeCategory: String? = null,
)

@Serializable
data class GradeRecord(
    val id: String,
    val course: String,
    val courseName: String,
    val title: String,
    val category: String? = null,
    val score: Double? = null,
    val maxScore: Double = 100.0,
    val weightPercent: Double? = null,
    val gradedAt: Long? = null,
    /** Teacher's written feedback (plain text, HTML stripped), if provided. */
    val feedback: String? = null,
    /** Official letter grade from Moodle (e.g. "A-"), if configured. */
    val letterGrade: String? = null,
    /** Class average percentage (0..100), if enabled by the teacher. */
    val classAveragePercent: Double? = null,
    /** Official contribution to course total percentage, if provided by Moodle. */
    val contributionPercent: Double? = null,
) {
    val percent: Double?
        get() = if (score != null && maxScore > 0.0) (score / maxScore * 100.0).coerceIn(0.0, 100.0) else null
}

@Serializable
data class CourseAnnouncement(
    val id: String,
    val course: String,
    val courseName: String,
    val title: String,
    val message: String,
    val author: String? = null,
    val postedAt: Long,
    val url: String,
)

@Serializable
data class Snapshot(
    val fetchedAt: Long,
    val items: List<Item>,
    val errors: List<String> = emptyList(),
    val grades: List<GradeRecord> = emptyList(),
    val announcements: List<CourseAnnouncement> = emptyList(),
    /** Official course-level total grade from gradereport_overview_get_course_grades (course shortname -> formatted grade). */
    val courseOfficialGrades: Map<String, String> = emptyMap(),
)
