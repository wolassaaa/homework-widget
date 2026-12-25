package app.homeworkwidget.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.homeworkwidget.core.CourseGpaEstimate
import app.homeworkwidget.core.DeadlineLoadPoint
import app.homeworkwidget.core.GpaAnalytics
import app.homeworkwidget.core.GpaScale
import app.homeworkwidget.core.GradeRecord
import app.homeworkwidget.core.GradeTrendPoint
import app.homeworkwidget.core.Present
import app.homeworkwidget.core.Strings
import kotlin.math.roundToInt

@Composable
fun AnalyticsScreen(ui: UiState, actions: ScreenActions) {
    val s = ui.text
    val dark = isSystemInDarkTheme()
    val scale = GpaScale.fromCode(ui.settings.gpaScale)
    var simulateOn by remember { mutableStateOf(false) }
    var simulatedScore by remember { mutableFloatStateOf(85f) }
    var selectedGrade by remember { mutableStateOf<GradeRecord?>(null) }

    val allGrades = ui.snapshot?.grades.orEmpty()
    val hiddenSet = ui.settings.hiddenGradeCourses.toSet()
    val grades = remember(allGrades, hiddenSet) {
        allGrades.filterNot { it.course in hiddenSet }
    }
    val summary = remember(grades, scale, simulateOn, simulatedScore) {
        GpaAnalytics.summarize(
            grades = grades,
            scale = scale,
            hypotheticalRemainingPercent = if (simulateOn) simulatedScore.toDouble() else null,
        )
    }
    val workload = remember(ui.snapshot, ui.settings, ui.now) {
        GpaAnalytics.deadlineLoadSeries(ui.snapshot?.items.orEmpty(), ui.settings, ui.now, days = 14)
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
        ) {
            // Top bar (bottom NavigationBar handles tab switching)
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    s.gradesNav,
                    Modifier.weight(1f),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                TextButton(onClick = { actions.setShowGrades(false) }) { Text(s.hideCourseAction, fontSize = 14.sp) }
            }

            // 1. Estimated GPA Hero Card
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            ) {
                Column(Modifier.padding(18.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            s.gpaEstimateTitle,
                            Modifier.weight(1f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Box(
                            Modifier
                                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(99.dp))
                                .padding(horizontal = 10.dp, vertical = 3.dp),
                        ) {
                            Text(
                                summary.overallLetter,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            GpaAnalytics.formatGpa(summary.estimatedGpa),
                            fontSize = 42.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "/ 4.00",
                            Modifier.padding(bottom = 7.dp),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
                        )
                    }
                    if (summary.conservativeGpa != null && summary.optimisticGpa != null) {
                        Text(
                            s.gpaRange(
                                GpaAnalytics.formatGpa(summary.conservativeGpa),
                                GpaAnalytics.formatGpa(summary.optimisticGpa),
                            ),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        s.gpaAvgLine(GpaAnalytics.formatPercent(summary.averagePercent), summary.gradedItemCount),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = scale == GpaScale.HKBU_85,
                            onClick = { actions.setGpaScale(GpaScale.HKBU_85.code) },
                            label = { Text(s.gpaScale85) },
                        )
                        FilterChip(
                            selected = scale == GpaScale.HKBU_90,
                            onClick = { actions.setGpaScale(GpaScale.HKBU_90.code) },
                            label = { Text(s.gpaScale90) },
                        )
                    }
                }
            }

            // 2. Grade Trend Line Chart Card
            AnalyticsCard(title = s.gradeTrendTitle) {
                if (summary.trend.isEmpty()) {
                    Text(
                        s.gradeTrendEmpty,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    GradeTrendChart(
                        points = summary.trend,
                        aThreshold = scale.aThreshold,
                        dark = dark,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        val shown = when {
                            summary.trend.size <= 3 -> summary.trend
                            else -> listOf(
                                summary.trend.first(),
                                summary.trend[summary.trend.size / 2],
                                summary.trend.last(),
                            )
                        }
                        for (pt in shown) {
                            Text(
                                "${pt.label.take(8)} ${pt.percent.roundToInt()}%",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            // 3. What-If Final Simulator Card
            AnalyticsCard(title = s.whatIfTitle) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        s.whatIfToggle,
                        Modifier.weight(1f),
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Switch(checked = simulateOn, onCheckedChange = { simulateOn = it })
                }
                if (simulateOn) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        s.whatIfScoreLabel(simulatedScore.roundToInt()),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Slider(
                        value = simulatedScore,
                        onValueChange = { simulatedScore = it },
                        valueRange = 50f..100f,
                        steps = 49,
                    )
                }
            }

            // 4. Course Breakdown Card
            if (summary.courses.isNotEmpty() || ui.settings.hiddenGradeCourses.isNotEmpty()) {
                AnalyticsCard(title = s.courseGpaHeading) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        val officialGrades = ui.snapshot?.courseOfficialGrades.orEmpty()
                        for (course in summary.courses) {
                            CourseGpaRow(
                                course = course,
                                officialGrade = officialGrades[course.course],
                                aTargetPct = scale.aThreshold.roundToInt(),
                                s = s,
                                dark = dark,
                                onHide = { actions.toggleHideGradeCourse(course.course) },
                                onSelectGrade = { selectedGrade = it },
                            )
                        }
                        if (ui.settings.hiddenGradeCourses.isNotEmpty()) {
                            Text(
                                s.hiddenCoursesHeading,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                for (hiddenCourse in ui.settings.hiddenGradeCourses) {
                                    FilterChip(
                                        selected = false,
                                        onClick = { actions.toggleHideGradeCourse(hiddenCourse) },
                                        label = { Text(hiddenCourse) },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 5. 14-Day Deadline Workload Line Chart Card
            AnalyticsCard(title = s.workloadTitle) {
                val peak = workload.maxByOrNull { it.count }
                Text(
                    if (peak != null && peak.count > 0) s.workloadPeak(peak.dateLabel, peak.count) else s.workloadCalm,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                WorkloadLineChart(points = workload, dark = dark)
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    selectedGrade?.let { rec ->
        GradeDetailDialog(rec = rec, s = s, onDismiss = { selectedGrade = null })
    }
}

@Composable
private fun GradeDetailDialog(rec: GradeRecord, s: Strings, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(rec.title, fontSize = 17.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${s.detailCourse}: ${rec.course} ${rec.courseName}".trim(), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                rec.percent?.let { pct ->
                    val rawStr = if (rec.score != null) "${String.format(java.util.Locale.US, "%.1f", rec.score)} / ${String.format(java.util.Locale.US, "%.0f", rec.maxScore)} (${pct.roundToInt()}%)" else "${pct.roundToInt()}%"
                    Text("${s.gradeDetailScore}: $rawStr", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                }
                Present.formatWeight(rec.weightPercent)?.let { w ->
                    Text("${s.detailWeight}: $w", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                }
                rec.contributionPercent?.let { c ->
                    Text("${s.gradeDetailContrib}: ${String.format(java.util.Locale.US, "%.1f%%", c)}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                }
                rec.letterGrade?.let { l ->
                    Text("${s.gradeDetailLetter}: $l", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary)
                }
                rec.classAveragePercent?.let { avg ->
                    val vs = rec.percent?.let { p -> " (${s.gradeVsAvg((p - avg).roundToInt())})" } ?: ""
                    Text("${s.gradeDetailAvg}: ${avg.roundToInt()}%$vs", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.height(4.dp))
                Text(s.gradeDetailFeedback, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    rec.feedback ?: s.gradeDetailNoFeedback,
                    fontSize = 13.sp,
                    color = if (rec.feedback != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(s.close) }
        },
    )
}

@Composable
private fun AnalyticsCard(title: String, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun CourseGpaRow(
    course: CourseGpaEstimate,
    officialGrade: String?,
    aTargetPct: Int,
    s: Strings,
    dark: Boolean,
    onHide: () -> Unit,
    onSelectGrade: (GradeRecord) -> Unit,
) {
    val tileBg = if (dark) Palette.TileDark else Palette.TileLight
    val earnedColor = if (dark) Color(0xFF81C995) else Color(0xFF137333)
    val lostColor = if (dark) Color(0xFFF28B82) else Color(0xFFC5221F)
    val remColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    val pillColors = when {
        course.letter == "—" -> if (dark) Color(0xFF2B303A) to Palette.MutedDark else Color(0xFFE8ECF2) to Palette.MutedLight
        course.letter.startsWith("A") -> if (dark) Color(0xFF173624) to Color(0xFF81C995) else Color(0xFFE6F4EA) to Color(0xFF137333)
        course.letter.startsWith("B") -> if (dark) Color(0xFF1D2C44) to Color(0xFF8AB4F8) else Color(0xFFE8F0FE) to Color(0xFF1A73E8)
        course.letter.startsWith("C") -> if (dark) Color(0xFF3E3012) to Color(0xFFFDD663) else Color(0xFFFEF7E0) to Color(0xFFB06000)
        else -> if (dark) Color(0xFF441B19) to Color(0xFFF28B82) else Color(0xFFFCE8E6) to Color(0xFFC5221F)
    }
    Column(
        Modifier
            .fillMaxWidth()
            .background(tileBg, RoundedCornerShape(14.dp))
            .padding(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    course.course,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                officialGrade?.let { og ->
                    Text(
                        "${s.officialTotalLabel}: $og",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Text(
                    s.weightEarnedLost(
                        String.format(java.util.Locale.US, "%.1f", course.earnedPoints),
                        String.format(java.util.Locale.US, "%.1f", course.lostPoints),
                        course.remainingWeightPercent.roundToInt(),
                    ),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                GpaAnalytics.formatPercent(course.projectedPercent),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.width(6.dp))
            Box(
                Modifier
                    .background(pillColors.first, RoundedCornerShape(99.dp))
                    .padding(horizontal = 9.dp, vertical = 3.dp),
            ) {
                Text(
                    "${course.letter} · ${GpaAnalytics.formatGpa(course.gpa)}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = pillColors.second,
                )
            }
            TextButton(onClick = onHide) {
                Text(s.hideCourseAction, fontSize = 12.sp)
            }
        }
        Spacer(Modifier.height(6.dp))
        // 3-segment stacked weight bar: green (earned) + red (lost) + gray (remaining)
        Row(
            Modifier
                .fillMaxWidth()
                .height(8.dp)
                .background(remColor, RoundedCornerShape(99.dp)),
        ) {
            val earnedW = (course.earnedPoints / 100.0).toFloat().coerceIn(0f, 1f)
            val lostW = (course.lostPoints / 100.0).toFloat().coerceIn(0f, (1f - earnedW).coerceAtLeast(0f))
            val remW = (1f - earnedW - lostW).coerceAtLeast(0f)
            if (earnedW > 0.005f) {
                Box(Modifier.weight(earnedW).height(8.dp).background(earnedColor, RoundedCornerShape(topStart = 99.dp, bottomStart = 99.dp)))
            }
            if (lostW > 0.005f) {
                Box(Modifier.weight(lostW).height(8.dp).background(lostColor))
            }
            if (remW > 0.005f) {
                Spacer(Modifier.weight(remW))
            }
        }
        course.neededForAPercent?.let { needed ->
            Spacer(Modifier.height(5.dp))
            Text(
                s.needForA(aTargetPct, needed.roundToInt()),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = if (needed <= 85.0) earnedColor else if (needed <= 100.0) MaterialTheme.colorScheme.primary else lostColor,
            )
        }
        if (course.impacts.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            for (imp in course.impacts) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onSelectGrade(imp.record) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        imp.record.title,
                        Modifier.weight(1f),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val pct = imp.percent
                    if (pct != null) {
                        val delta = imp.deltaFromCourseAvg ?: 0.0
                        val badgeColor = when {
                            delta >= 2.0 -> earnedColor
                            delta <= -2.0 -> lostColor
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        val tag = when {
                            delta >= 2.0 -> "↑${s.itemImpactHigh}"
                            delta <= -2.0 -> "↓${s.itemImpactLow}"
                            else -> ""
                        }
                        if (tag.isNotEmpty()) {
                            Text(tag, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = badgeColor)
                            Spacer(Modifier.width(5.dp))
                        }
                        val w = Present.formatWeight(imp.record.weightPercent)?.let { " · $it" } ?: ""
                        val lostStr = if (imp.lostPoints >= 0.5) " (-${String.format(java.util.Locale.US, "%.1f", imp.lostPoints)})" else ""
                        Text(
                            "${pct.roundToInt()}%$w$lostStr",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    } else {
                        val w = Present.formatWeight(imp.record.weightPercent)?.let { "$it · " } ?: ""
                        Text(
                            "$w${s.itemUngraded}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GradeTrendChart(
    points: List<GradeTrendPoint>,
    aThreshold: Double,
    dark: Boolean,
) {
    val lineColor = if (dark) Palette.PrimaryOnDark else Palette.Primary
    val gridColor = if (dark) Color(0xFF333945) else Color(0xFFE0E5EE)
    val refColor = if (dark) Color(0xFF81C995) else Color(0xFF137333)
    val dotCenter = if (dark) Palette.CardDark else Palette.CardLight

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(148.dp),
    ) {
        val padL = 16.dp.toPx()
        val padR = 16.dp.toPx()
        val padT = 14.dp.toPx()
        val padB = 14.dp.toPx()
        val w = (size.width - padL - padR).coerceAtLeast(1f)
        val h = (size.height - padT - padB).coerceAtLeast(1f)

        val minY = 50.0
        val maxY = 100.0
        fun yFor(pct: Double): Float {
            val clamped = pct.coerceIn(minY, maxY)
            return padT + h * (1.0 - (clamped - minY) / (maxY - minY)).toFloat()
        }

        // Subtle horizontal grid lines at 60, 75, 100
        for (lvl in listOf(60.0, 75.0, 100.0)) {
            val y = yFor(lvl)
            drawLine(gridColor, Offset(padL, y), Offset(padL + w, y), strokeWidth = 1.dp.toPx())
        }

        // Dashed A-threshold reference line
        val aY = yFor(aThreshold)
        drawLine(
            color = refColor.copy(alpha = 0.7f),
            start = Offset(padL, aY),
            end = Offset(padL + w, aY),
            strokeWidth = 1.5.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f),
        )

        val coords = points.mapIndexed { idx, pt ->
            val x = if (points.size == 1) padL + w / 2f else padL + w * idx / (points.size - 1).toFloat()
            Offset(x, yFor(pt.percent))
        }

        if (coords.size >= 2) {
            val linePath = Path().apply {
                moveTo(coords.first().x, coords.first().y)
                for (i in 1 until coords.size) {
                    val prev = coords[i - 1]
                    val curr = coords[i]
                    val midX = (prev.x + curr.x) / 2f
                    cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                }
            }
            val fillPath = Path().apply {
                addPath(linePath)
                lineTo(coords.last().x, padT + h)
                lineTo(coords.first().x, padT + h)
                close()
            }
            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(lineColor.copy(alpha = 0.28f), lineColor.copy(alpha = 0.0f)),
                    startY = padT,
                    endY = padT + h,
                ),
            )
            drawPath(
                path = linePath,
                color = lineColor,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }

        for (c in coords) {
            drawCircle(color = lineColor, radius = 5.5.dp.toPx(), center = c)
            drawCircle(color = dotCenter, radius = 2.5.dp.toPx(), center = c)
        }
    }
}

@Composable
private fun WorkloadLineChart(
    points: List<DeadlineLoadPoint>,
    dark: Boolean,
) {
    val lineColor = if (dark) Color(0xFFFDD663) else Color(0xFFB06000)
    val examColor = if (dark) Color(0xFFD7AEFB) else Color(0xFF7B1FA2)
    val gridColor = if (dark) Color(0xFF333945) else Color(0xFFE0E5EE)
    val maxCount = (points.maxOfOrNull { it.count } ?: 1).coerceAtLeast(2)

    Column {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp),
        ) {
            val padL = 12.dp.toPx()
            val padR = 12.dp.toPx()
            val padT = 12.dp.toPx()
            val padB = 10.dp.toPx()
            val w = (size.width - padL - padR).coerceAtLeast(1f)
            val h = (size.height - padT - padB).coerceAtLeast(1f)

            fun yFor(c: Int): Float = padT + h * (1f - c.toFloat() / maxCount.toFloat())

            drawLine(gridColor, Offset(padL, padT + h), Offset(padL + w, padT + h), strokeWidth = 1.dp.toPx())
            drawLine(gridColor, Offset(padL, padT + h / 2f), Offset(padL + w, padT + h / 2f), strokeWidth = 1.dp.toPx())

            val coords = points.mapIndexed { idx, pt ->
                val x = if (points.size <= 1) padL + w / 2f else padL + w * idx / (points.size - 1).toFloat()
                Offset(x, yFor(pt.count))
            }

            if (coords.size >= 2) {
                val path = Path().apply {
                    moveTo(coords.first().x, coords.first().y)
                    for (i in 1 until coords.size) lineTo(coords[i].x, coords[i].y)
                }
                val fill = Path().apply {
                    addPath(path)
                    lineTo(coords.last().x, padT + h)
                    lineTo(coords.first().x, padT + h)
                    close()
                }
                drawPath(
                    path = fill,
                    brush = Brush.verticalGradient(
                        colors = listOf(lineColor.copy(alpha = 0.25f), lineColor.copy(alpha = 0.0f)),
                        startY = padT,
                        endY = padT + h,
                    ),
                )
                drawPath(
                    path = path,
                    color = lineColor,
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
            }
            points.forEachIndexed { idx, pt ->
                if (pt.count > 0) {
                    drawCircle(
                        color = if (pt.hasExam) examColor else lineColor,
                        radius = if (pt.hasExam) 5.5.dp.toPx() else 4.dp.toPx(),
                        center = coords[idx],
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            if (points.isNotEmpty()) {
                Text(points.first().dateLabel, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(points[points.size / 2].dateLabel, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(points.last().dateLabel, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
