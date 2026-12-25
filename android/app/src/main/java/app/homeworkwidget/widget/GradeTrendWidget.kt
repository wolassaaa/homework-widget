package app.homeworkwidget.widget

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.homeworkwidget.R
import app.homeworkwidget.core.GpaAnalytics
import app.homeworkwidget.core.GpaScale
import app.homeworkwidget.core.GradeTrendPoint
import app.homeworkwidget.core.Strings
import app.homeworkwidget.data.AppGraph
import app.homeworkwidget.data.RefreshWorker
import app.homeworkwidget.ui.MainActivity
import app.homeworkwidget.ui.Palette
import app.homeworkwidget.ui.strings
import kotlin.math.roundToInt

/** 4×2 Material Design 3 grade trend line chart & estimated HKBU GPA widget. */
class GradeTrendWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            currentState(HomeworkWidgets.VERSION)
            GradeTrendWidgetContent(context, context.strings())
        }
    }
}

class GradeTrendWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GradeTrendWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        RefreshWorker.schedule(context)
    }
}

private fun openAnalytics(context: Context) = actionStartActivity(
    Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        putExtra(MainActivity.EXTRA_SCREEN, MainActivity.SCREEN_ANALYTICS)
    },
)

private val gtBg = ColorProvider(day = Palette.CardLight, night = Palette.CardDark)
private val gtInk = ColorProvider(day = Palette.TextLight, night = Palette.TextDark)
private val gtMuted = ColorProvider(day = Palette.MutedLight, night = Palette.MutedDark)
private val gtPrimary = ColorProvider(day = Palette.Primary, night = Palette.PrimaryOnDark)
private val gtPrimarySoft = ColorProvider(day = Color(0xFFE8F0FE), night = Color(0xFF1D2C44))
private val gtGreenFg = ColorProvider(day = Palette.Green, night = Palette.GreenOnDark)
private val gtGreenSoft = ColorProvider(day = Color(0xFFE6F4EA), night = Color(0xFF1B3524))

@Composable
internal fun GradeTrendWidgetContent(context: Context, s: Strings) {
    val store = AppGraph.store(context)
    val hasToken = store.getToken() != null
    val snapshot = store.loadSnapshot()
    val settings = store.getSettings()
    val scale = GpaScale.fromCode(settings.gpaScale)
    val hiddenSet = settings.hiddenGradeCourses.toSet()
    val visibleGrades = snapshot?.grades.orEmpty().filterNot { it.course in hiddenSet }
    val summary = GpaAnalytics.summarize(visibleGrades, scale)
    val dark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    if (!settings.showGrades) {
        Box(
            GlanceModifier
                .fillMaxSize()
                .background(gtBg)
                .cornerRadius(24.dp)
                .padding(16.dp)
                .clickable(openAnalytics(context)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                s.gradesHiddenWidget,
                style = TextStyle(color = gtMuted, fontSize = 13.sp, fontWeight = FontWeight.Medium),
                maxLines = 2,
            )
        }
        return
    }

    Column(
        GlanceModifier
            .fillMaxSize()
            .background(gtBg)
            .cornerRadius(24.dp)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .clickable(openAnalytics(context)),
    ) {
        // Header: Estimated GPA + Letter badge + Range + Refresh
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(GlanceModifier.defaultWeight(), verticalAlignment = Alignment.Bottom) {
                Text(
                    GpaAnalytics.formatGpa(summary.estimatedGpa),
                    style = TextStyle(color = gtPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                )
                Spacer(GlanceModifier.width(4.dp))
                Text(
                    "GPA",
                    modifier = GlanceModifier.padding(bottom = 4.dp),
                    style = TextStyle(color = gtMuted, fontSize = 11.sp, fontWeight = FontWeight.Medium),
                    maxLines = 1,
                )
                Spacer(GlanceModifier.width(8.dp))
                Box(
                    GlanceModifier
                        .background(if (summary.overallLetter.startsWith("A")) gtGreenSoft else gtPrimarySoft)
                        .cornerRadius(99.dp)
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Text(
                        summary.overallLetter,
                        style = TextStyle(
                            color = if (summary.overallLetter.startsWith("A")) gtGreenFg else gtPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 1,
                    )
                }
            }
            if (summary.conservativeGpa != null && summary.optimisticGpa != null) {
                Text(
                    "${GpaAnalytics.formatGpa(summary.conservativeGpa)}–${GpaAnalytics.formatGpa(summary.optimisticGpa)}",
                    style = TextStyle(color = gtMuted, fontSize = 11.sp),
                    maxLines = 1,
                )
                Spacer(GlanceModifier.width(6.dp))
            }
            if (hasToken) {
                Image(
                    ImageProvider(R.drawable.ic_refresh),
                    contentDescription = s.refresh,
                    colorFilter = ColorFilter.tint(gtMuted),
                    modifier = GlanceModifier.size(26.dp).padding(3.dp).clickable(actionRunCallback<RefreshCallback>()),
                )
            }
        }
        Spacer(GlanceModifier.height(4.dp))
        if (!hasToken) {
            Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(s.widgetNoToken, style = TextStyle(color = gtMuted, fontSize = 13.sp), maxLines = 1)
            }
        } else if (summary.trend.isEmpty()) {
            Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(s.gradeTrendEmpty, style = TextStyle(color = gtMuted, fontSize = 13.sp), maxLines = 2)
            }
        } else {
            val chartBitmap = renderGradeChartBitmap(summary.trend, scale.aThreshold, dark)
            Image(
                provider = ImageProvider(chartBitmap),
                contentDescription = s.gradeTrendTitle,
                contentScale = ContentScale.FillBounds,
                modifier = GlanceModifier.fillMaxWidth().defaultWeight(),
            )
            Spacer(GlanceModifier.height(2.dp))
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    s.gpaAvgLine(GpaAnalytics.formatPercent(summary.averagePercent), summary.gradedItemCount),
                    modifier = GlanceModifier.defaultWeight(),
                    style = TextStyle(color = gtMuted, fontSize = 11.sp),
                    maxLines = 1,
                )
                Text(
                    if (scale == GpaScale.HKBU_85) s.gpaScale85 else s.gpaScale90,
                    style = TextStyle(color = gtInk, fontSize = 10.sp, fontWeight = FontWeight.Medium),
                    maxLines = 1,
                )
            }
        }
    }
}

private fun renderGradeChartBitmap(
    points: List<GradeTrendPoint>,
    aThreshold: Double,
    dark: Boolean,
): Bitmap {
    val width = 640
    val height = 180
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)

    val padL = 28f
    val padR = 28f
    val padT = 32f
    val padB = 20f
    val w = width - padL - padR
    val h = height - padT - padB
    val minY = 50.0
    val maxY = 100.0

    fun yFor(pct: Double): Float {
        val c = pct.coerceIn(minY, maxY)
        return padT + h * (1.0 - (c - minY) / (maxY - minY)).toFloat()
    }

    // Mid-tone Google Blue & soft translucent grid stay crisp on BOTH light & dark widget surfaces
    val lineArgb = if (dark) 0xFF669DF6.toInt() else 0xFF1A73E8.toInt()
    val fillTopArgb = if (dark) 0x50669DF6 else 0x3D1A73E8
    val gridArgb = 0x3880868B
    val refArgb = 0xAA34A853.toInt()
    val dotFillArgb = if (dark) 0xFF1E222B.toInt() else 0xFFFFFFFF.toInt()
    val labelArgb = 0xFF4285F4.toInt()

    val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = gridArgb
        strokeWidth = 2f
    }
    for (lvl in listOf(60.0, 75.0, 100.0)) {
        val y = yFor(lvl)
        canvas.drawLine(padL, y, padL + w, y, gridPaint)
    }

    // Dashed A-threshold reference line
    val refPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = refArgb
        strokeWidth = 2.5f
        style = Paint.Style.STROKE
        pathEffect = DashPathEffect(floatArrayOf(12f, 10f), 0f)
    }
    val aY = yFor(aThreshold)
    canvas.drawLine(padL, aY, padL + w, aY, refPaint)

    val xs = points.indices.map { i ->
        if (points.size == 1) padL + w / 2f else padL + w * i / (points.size - 1).toFloat()
    }
    val ys = points.map { yFor(it.percent) }

    if (points.size >= 2) {
        val linePath = Path().apply {
            moveTo(xs[0], ys[0])
            for (i in 1 until points.size) {
                val midX = (xs[i - 1] + xs[i]) / 2f
                cubicTo(midX, ys[i - 1], midX, ys[i], xs[i], ys[i])
            }
        }
        val fillPath = Path(linePath).apply {
            lineTo(xs.last(), padT + h)
            lineTo(xs.first(), padT + h)
            close()
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            shader = LinearGradient(0f, padT, 0f, padT + h, fillTopArgb, 0x00000000, Shader.TileMode.CLAMP)
        }
        canvas.drawPath(fillPath, fillPaint)

        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = lineArgb
            strokeWidth = 6f
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        canvas.drawPath(linePath, linePaint)
    }

    val dotOuter = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = lineArgb; style = Paint.Style.FILL }
    val dotInner = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = dotFillArgb; style = Paint.Style.FILL }
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = labelArgb
        textSize = 22f
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    for (i in points.indices) {
        canvas.drawCircle(xs[i], ys[i], 9f, dotOuter)
        canvas.drawCircle(xs[i], ys[i], 4.5f, dotInner)
        canvas.drawText("${points[i].percent.roundToInt()}", xs[i], (ys[i] - 14f).coerceAtLeast(22f), textPaint)
    }

    return bmp
}
