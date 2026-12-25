package app.homeworkwidget.core

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** Spec §7: what kind an activity is, and whether it was handed in. Same rules as the C# and JS versions. */
object Classify {
    val DEFAULT_EXAM_KEYWORDS = listOf("exam", "midterm", "mid-term", "final", "test", "考试", "考試", "期中", "期末")
    private val QUIZ_CATEGORY_KEYWORDS = listOf("quiz", "quizzes", "测验", "測驗", "小测", "小測")

    fun kind(
        modname: String,
        title: String,
        keywords: List<String> = DEFAULT_EXAM_KEYWORDS,
        gradeCategory: String? = null,
    ): String {
        val cat = gradeCategory?.lowercase().orEmpty()
        if (cat.isNotEmpty() && keywords.any { it.isNotEmpty() && cat.contains(it.lowercase()) }) return "exam"
        val name = title.lowercase()
        if (keywords.any { it.isNotEmpty() && name.contains(it.lowercase()) }) return "exam"
        if (cat.isNotEmpty() && QUIZ_CATEGORY_KEYWORDS.any { cat.contains(it) }) return "quiz"
        return if (modname == "quiz") "quiz" else "assignment"
    }

    fun assignStatus(response: JsonElement?): String {
        if (response !is JsonObject) return "unknown"
        val attempt = response.field("lastattempt") ?: return "not_submitted"
        if (attempt !is JsonObject) return "unknown"
        val submission = attempt.field("submission") ?: return "not_submitted"
        if (submission !is JsonObject) return "unknown"
        return when (submission.field("status").str()?.lowercase()) {
            "submitted" -> "submitted"
            "draft", "new", "reopened" -> "not_submitted"
            else -> "unknown"
        }
    }

    fun quizStatus(response: JsonElement?): String {
        if (response !is JsonObject) return "unknown"
        val attempts = response.field("attempts").arr() ?: return "unknown"
        if (attempts.isEmpty()) return "not_submitted"
        val states = attempts.mapNotNull { it.field("state").str() }.toSet()
        return when {
            "finished" in states -> "submitted"
            "inprogress" in states || "overdue" in states -> "not_submitted"
            else -> "unknown"
        }
    }
}
