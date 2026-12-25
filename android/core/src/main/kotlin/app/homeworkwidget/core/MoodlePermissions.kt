package app.homeworkwidget.core

import kotlinx.serialization.json.JsonElement

data class PermissionGroup(
    val id: String,
    val readOnlyFunctions: List<String>,
    val usedByApp: List<String>,
)

data class PermissionReport(
    val siteName: String,
    val totalFunctions: Int,
    val readOnlyTotal: Int,
    val groups: List<PermissionGroup>,
) {
    /** Safe summary text (contains ONLY function names, never tokens or user IDs). */
    fun toSummaryText(): String = buildString {
        appendLine("Moodle Site: $siteName")
        appendLine("Total functions: $totalFunctions (read-only: $readOnlyTotal)")
        for (g in groups) {
            if (g.readOnlyFunctions.isEmpty()) continue
            appendLine("\n[${g.id}] (${g.readOnlyFunctions.size} read-only, ${g.usedByApp.size} used)")
            for (fn in g.readOnlyFunctions) {
                val mark = if (fn in g.usedByApp) "*" else "-"
                appendLine("  $mark $fn")
            }
        }
    }.trim()
}

object MoodlePermissions {
    private val READ_PATTERNS = listOf("_get_", "_view_", "_search_", "_list_", "_fetch_", "_check_", "_can_")

    fun isReadOnlyFunction(name: String): Boolean {
        val lower = name.lowercase()
        return READ_PATTERNS.any { it in lower }
    }

    private fun groupOf(fn: String): String = when {
        fn.startsWith("gradereport_") || fn.startsWith("core_grades_") -> "grades"
        fn.startsWith("mod_assign_") || fn.startsWith("mod_quiz_") || fn.startsWith("mod_workshop_") ||
            fn.startsWith("mod_lesson_") || fn.startsWith("mod_turnitin") -> "assessments"
        fn.startsWith("core_course_") || fn.startsWith("core_enrol_") || fn.startsWith("core_completion_") -> "courses"
        fn.startsWith("core_calendar_") || fn.startsWith("mod_forum_") || fn.startsWith("message_") -> "notices"
        else -> "other"
    }

    fun parse(siteInfo: JsonElement): PermissionReport {
        val siteName = siteInfo.field("sitename").str()?.ifBlank { "Moodle" } ?: "Moodle"
        val allNames = siteInfo.field("functions").arr().orEmpty()
            .mapNotNull { it.field("name").str()?.trim()?.takeIf { n -> n.isNotEmpty() } }
            .distinct()
            .sorted()

        val readOnly = allNames.filter { isReadOnlyFunction(it) }
        val order = listOf("grades", "assessments", "courses", "notices", "other")
        val grouped = readOnly.groupBy { groupOf(it) }
        val groups = order.map { id ->
            val fns = grouped[id].orEmpty()
            val used = fns.filter { it in MoodleClient.ALLOWED_FUNCTIONS }
            PermissionGroup(id = id, readOnlyFunctions = fns, usedByApp = used)
        }

        return PermissionReport(
            siteName = siteName,
            totalFunctions = allNames.size,
            readOnlyTotal = readOnly.size,
            groups = groups,
        )
    }
}
