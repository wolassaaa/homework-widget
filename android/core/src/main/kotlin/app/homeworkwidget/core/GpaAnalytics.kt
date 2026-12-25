package app.homeworkwidget.core

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/** HKBU 4.0 GPA scale variants: A starts at 85 (standard) or 90 (strict). */
enum class GpaScale(val code: String, val aThreshold: Double) {
    HKBU_85("hkbu_85", 85.0),
    HKBU_90("hkbu_90", 90.0);

    companion object {
        fun fromCode(code: String?): GpaScale = entries.firstOrNull { it.code == code } ?: HKBU_85
    }
}

data class GradeBand(val letter: String, val gpa: Double)

data class WeightedItemImpact(
    val record: GradeRecord,
    val percent: Double?,
    val weightPercent: Double,
    val earnedPoints: Double,
    val lostPoints: Double,
    val deltaFromCourseAvg: Double?,
)

data class CourseGpaEstimate(
    val course: String,
    val courseName: String,
    val gradedCount: Int,
    val totalCount: Int,
    val gradedWeightPercent: Double,
    val remainingWeightPercent: Double,
    val earnedPoints: Double,
    val lostPoints: Double,
    val neededForAPercent: Double?,
    val currentPercent: Double?,
    val projectedPercent: Double?,
    val letter: String,
    val gpa: Double?,
    val optimisticGpa: Double?,
    val conservativeGpa: Double?,
    val records: List<GradeRecord>,
    val impacts: List<WeightedItemImpact>,
)

data class GradeTrendPoint(
    val label: String,
    val course: String,
    val percent: Double,
    val weightPercent: Double?,
    val gradedAt: Long?,
)

data class DeadlineLoadPoint(
    val dayOffset: Int,
    val dateLabel: String,
    val count: Int,
    val weightSum: Double,
    val hasExam: Boolean,
)

data class GpaSummary(
    val scale: GpaScale,
    val estimatedGpa: Double?,
    val optimisticGpa: Double?,
    val conservativeGpa: Double?,
    val averagePercent: Double?,
    val overallLetter: String,
    val gradedItemCount: Int,
    val courses: List<CourseGpaEstimate>,
    val trend: List<GradeTrendPoint>,
)

object GpaAnalytics {
    fun letterAndGpa(percent: Double, scale: GpaScale): GradeBand = when (scale) {
        GpaScale.HKBU_85 -> when {
            percent >= 85.0 -> GradeBand("A", 4.00)
            percent >= 80.0 -> GradeBand("A-", 3.67)
            percent >= 75.0 -> GradeBand("B+", 3.33)
            percent >= 70.0 -> GradeBand("B", 3.00)
            percent >= 65.0 -> GradeBand("B-", 2.67)
            percent >= 60.0 -> GradeBand("C+", 2.33)
            percent >= 55.0 -> GradeBand("C", 2.00)
            percent >= 50.0 -> GradeBand("C-", 1.67)
            percent >= 40.0 -> GradeBand("D", 1.00)
            else -> GradeBand("F", 0.00)
        }
        GpaScale.HKBU_90 -> when {
            percent >= 90.0 -> GradeBand("A", 4.00)
            percent >= 85.0 -> GradeBand("A-", 3.67)
            percent >= 80.0 -> GradeBand("B+", 3.33)
            percent >= 76.0 -> GradeBand("B", 3.00)
            percent >= 72.0 -> GradeBand("B-", 2.67)
            percent >= 68.0 -> GradeBand("C+", 2.33)
            percent >= 64.0 -> GradeBand("C", 2.00)
            percent >= 60.0 -> GradeBand("C-", 1.67)
            percent >= 50.0 -> GradeBand("D", 1.00)
            else -> GradeBand("F", 0.00)
        }
    }

    /**
     * Estimates per-course and overall GPA from Moodle gradebook records.
     *
     * @param hypotheticalRemainingPercent If non-null (0..100), simulates scoring this percentage
     * on all ungraded/remaining course weight (e.g. final exam "what-if" slider).
     */
    fun summarize(
        grades: List<GradeRecord>,
        scale: GpaScale,
        hypotheticalRemainingPercent: Double? = null,
    ): GpaSummary {
        val byCourse = grades.groupBy { it.course.ifBlank { it.courseName.ifBlank { "Course" } } }
        val courseEstimates = byCourse.map { (courseKey, records) ->
            val graded = records.filter { it.percent != null }
            val hasWeights = graded.any { (it.weightPercent ?: 0.0) > 0.0 }
            val currentPercent = if (graded.isEmpty()) {
                null
            } else if (hasWeights) {
                val wSum = graded.sumOf { (it.weightPercent ?: 0.0).coerceAtLeast(0.0) }
                if (wSum > 0.0) {
                    graded.sumOf { (it.percent ?: 0.0) * (it.weightPercent ?: 0.0).coerceAtLeast(0.0) } / wSum
                } else {
                    graded.mapNotNull { it.percent }.average()
                }
            } else {
                graded.mapNotNull { it.percent }.average()
            }

            val gradedWeight = graded.sumOf { (it.weightPercent ?: 0.0).coerceAtLeast(0.0) }.coerceIn(0.0, 100.0)
            val remainingWeight = (100.0 - gradedWeight).coerceAtLeast(0.0)

            val earnedPoints = graded.sumOf { r ->
                val w = (r.weightPercent ?: 0.0).coerceAtLeast(0.0)
                val p = (r.percent ?: 0.0).coerceIn(0.0, 100.0)
                w * p / 100.0
            }.coerceIn(0.0, 100.0)
            val lostPoints = (gradedWeight - earnedPoints).coerceAtLeast(0.0)
            val neededForA = if (remainingWeight > 0.0 && gradedWeight > 0.0) {
                ((scale.aThreshold - earnedPoints) / remainingWeight * 100.0)
            } else null

            val impacts = records.map { r ->
                val w = (r.weightPercent ?: 0.0).coerceAtLeast(0.0)
                val p = r.percent
                val earned = if (p != null) w * p / 100.0 else 0.0
                val lost = if (p != null) (w - earned).coerceAtLeast(0.0) else 0.0
                val delta = if (p != null && currentPercent != null) p - currentPercent else null
                WeightedItemImpact(
                    record = r,
                    percent = p,
                    weightPercent = w,
                    earnedPoints = earned,
                    lostPoints = lost,
                    deltaFromCourseAvg = delta,
                )
            }.sortedWith(
                compareByDescending<WeightedItemImpact> { it.percent != null }
                    .thenByDescending { it.percent ?: -1.0 }
                    .thenByDescending { it.weightPercent },
            )

            val projectedPercent = when {
                hypotheticalRemainingPercent != null && remainingWeight > 0.0 && gradedWeight > 0.0 && currentPercent != null ->
                    (currentPercent * gradedWeight + hypotheticalRemainingPercent * remainingWeight) / 100.0
                hypotheticalRemainingPercent != null && currentPercent == null ->
                    hypotheticalRemainingPercent
                else -> currentPercent
            }

            val baseBand = projectedPercent?.let { letterAndGpa(it, scale) }
            // Estimate distribution spread (+/- 8 pts on remaining ungraded portion)
            val spreadDelta = if (remainingWeight > 0.0) 8.0 * (remainingWeight / 100.0) else 0.0
            val optBand = projectedPercent?.let { letterAndGpa((it + spreadDelta).coerceAtMost(100.0), scale) }
            val conBand = projectedPercent?.let { letterAndGpa((it - spreadDelta).coerceAtLeast(0.0), scale) }

            CourseGpaEstimate(
                course = courseKey,
                courseName = records.firstOrNull { it.courseName.isNotBlank() }?.courseName ?: courseKey,
                gradedCount = graded.size,
                totalCount = records.size,
                gradedWeightPercent = gradedWeight,
                remainingWeightPercent = remainingWeight,
                earnedPoints = earnedPoints,
                lostPoints = lostPoints,
                neededForAPercent = neededForA,
                currentPercent = currentPercent,
                projectedPercent = projectedPercent,
                letter = baseBand?.letter ?: "—",
                gpa = baseBand?.gpa,
                optimisticGpa = optBand?.gpa,
                conservativeGpa = conBand?.gpa,
                records = records.sortedWith(compareBy<GradeRecord> { it.gradedAt ?: Long.MAX_VALUE }.thenBy { it.title }),
                impacts = impacts,
            )
        }.sortedBy { it.course }

        val validCourses = courseEstimates.filter { it.gpa != null }
        val estGpa = validCourses.takeIf { it.isNotEmpty() }?.mapNotNull { it.gpa }?.average()
        val optGpa = validCourses.takeIf { it.isNotEmpty() }?.mapNotNull { it.optimisticGpa }?.average()
        val conGpa = validCourses.takeIf { it.isNotEmpty() }?.mapNotNull { it.conservativeGpa }?.average()
        val avgPct = validCourses.takeIf { it.isNotEmpty() }?.mapNotNull { it.projectedPercent }?.average()
        val overallLetter = avgPct?.let { letterAndGpa(it, scale).letter } ?: "—"

        val trend = grades
            .filter { it.percent != null }
            .sortedWith(compareBy<GradeRecord> { it.gradedAt ?: Long.MAX_VALUE }.thenBy { it.id })
            .map { r ->
                GradeTrendPoint(
                    label = r.title,
                    course = r.course,
                    percent = r.percent!!,
                    weightPercent = r.weightPercent,
                    gradedAt = r.gradedAt,
                )
            }

        return GpaSummary(
            scale = scale,
            estimatedGpa = estGpa,
            optimisticGpa = optGpa,
            conservativeGpa = conGpa,
            averagePercent = avgPct,
            overallLetter = overallLetter,
            gradedItemCount = trend.size,
            courses = courseEstimates,
            trend = trend,
        )
    }

    /** Builds a 14-day daily deadline load series (today .. today+13) for the workload line chart. */
    fun deadlineLoadSeries(
        items: List<Item>,
        settings: Settings,
        now: Long,
        days: Int = 14,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<DeadlineLoadPoint> {
        val visible = Present.applySettings(items, settings).filter { it.status != "submitted" && it.status != "hidden" }
        val today = Instant.ofEpochSecond(now).atZone(zone).toLocalDate()
        val fmt = DateTimeFormatter.ofPattern("M/d")
        val byDay = mutableMapOf<Int, MutableList<Item>>()
        for (item in visible) {
            val due = item.dueAt ?: continue
            val dueDate = Instant.ofEpochSecond(due).atZone(zone).toLocalDate()
            val offset = (dueDate.toEpochDay() - today.toEpochDay()).toInt()
            if (offset in 0 until days) {
                byDay.getOrPut(offset) { mutableListOf() }.add(item)
            }
        }
        return (0 until days).map { offset ->
            val dayItems = byDay[offset].orEmpty()
            DeadlineLoadPoint(
                dayOffset = offset,
                dateLabel = today.plusDays(offset.toLong()).format(fmt),
                count = dayItems.size,
                weightSum = dayItems.sumOf { it.weightPercent ?: 0.0 },
                hasExam = dayItems.any { it.kind == "exam" },
            )
        }
    }

    fun formatGpa(gpa: Double?): String = if (gpa == null) "—" else String.format(java.util.Locale.US, "%.2f", gpa)
    fun formatPercent(pct: Double?): String = if (pct == null) "—" else "${pct.roundToInt()}%"
}
