package app.homeworkwidget.widget

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import app.homeworkwidget.R
import app.homeworkwidget.core.Strings
import app.homeworkwidget.core.WidgetModel
import app.homeworkwidget.core.WidgetRow
import app.homeworkwidget.core.widgetModel
import app.homeworkwidget.data.AppGraph
import app.homeworkwidget.data.RefreshWorker
import app.homeworkwidget.ui.MainActivity
import app.homeworkwidget.ui.Palette
import app.homeworkwidget.ui.strings
import java.time.ZoneId

object HomeworkWidgets {
    /** Bumped on every refresh. The content reads it, so update() really recomposes each placed widget. */
    val VERSION = longPreferencesKey("version")

    suspend fun updateAll(context: Context) {
        val manager = GlanceAppWidgetManager(context)
        val allWidgets = listOf(
            HomeworkWidget(),
            NextDueWidget(),
            StripWidget(),
            LargeListWidget(),
            ExamsWidget(),
            MiniCountdownWidget(),
            SplitCountdownWidget(),
            WeekTimelineWidget(),
            GradeTrendWidget(),
        )
        for (widget in allWidgets) {
            for (id in manager.getGlanceIds(widget.javaClass)) {
                updateAppWidgetState(context, id) { it[VERSION] = (it[VERSION] ?: 0L) + 1 }
                widget.update(context, id)
            }
        }
    }

    /** Read on every composition, so updateAll always shows what the last refresh stored. */
    fun model(context: Context): WidgetModel {
        val store = AppGraph.store(context)
        return widgetModel(
            store.getToken() != null, store.loadState(), store.loadSnapshot(),
            AppGraph.now(), ZoneId.systemDefault(), context.strings(), store.getSettings(),
        )
    }

    /** Number of placed instances of a widget kind. */
    fun placedCount(context: Context, kind: String): Int {
        val receiver = when (kind) {
            "next" -> NextDueWidgetReceiver::class.java
            "strip" -> StripWidgetReceiver::class.java
            "large" -> LargeListWidgetReceiver::class.java
            "exams" -> ExamsWidgetReceiver::class.java
            "mini" -> MiniCountdownWidgetReceiver::class.java
            "split" -> SplitCountdownWidgetReceiver::class.java
            "timeline" -> WeekTimelineWidgetReceiver::class.java
            "grade_trend" -> GradeTrendWidgetReceiver::class.java
            else -> HomeworkWidgetReceiver::class.java
        }
        return runCatching {
            AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, receiver)).size
        }.getOrDefault(0)
    }

    fun totalPlacedCount(context: Context): Int =
        listOf("list", "next", "strip", "large", "exams", "mini", "split", "timeline", "grade_trend").sumOf { placedCount(context, it) }
}

class WidgetPinnedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Toast.makeText(context, context.strings().widgetPinnedToast, Toast.LENGTH_SHORT).show()
    }
}

class RefreshCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        RefreshWorker.runNow(context)
    }
}

private fun cp(light: Color, dark: Color) = ColorProvider(day = light, night = dark)
private val bg = cp(Palette.CardLight, Palette.CardDark)
private val subtleTile = cp(Palette.TileLight, Palette.TileDark)
private val dividerColor = cp(Palette.DividerLight, Palette.DividerDark)
private val ink = cp(Palette.TextLight, Palette.TextDark)
private val muted = cp(Palette.MutedLight, Palette.MutedDark)
private val primary = cp(Palette.Primary, Palette.PrimaryOnDark)
private val primarySoftBg = cp(Color(0xFFE8F0FE), Color(0xFF1D2C44))
private val red = cp(Palette.Red, Palette.RedOnDark)
private val redSoftBg = cp(Color(0xFFFCE8E6), Color(0xFF471E1D))
private val greenFg = cp(Palette.Green, Palette.GreenOnDark)
private val greenSoftBg = cp(Color(0xFFE6F4EA), Color(0xFF1B3524))
private val purpleFg = cp(Palette.Purple, Palette.PurpleOnDark)
private val purpleBg = cp(Color(0xFFF3E8FD), Color(0xFF322347))
private val purpleTrack = cp(Color(0xFFDDC6F7), Color(0xFF4A3566))
private val calmBg = cp(Color(0xFFE8F0FE), Color(0xFF1D2C44))
private val calmFg = cp(Color(0xFF1967D2), Color(0xFF8AB4F8))
private val calmTrack = cp(Color(0xFFC6DAFC), Color(0xFF2D4366))

/** Always open our own app (never jump straight to browser/Moodle); optional itemId opens that item's detail dialog. */
private fun openApp(context: Context, settings: Boolean = false, itemId: String? = null) = actionStartActivity(
    Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        if (settings) putExtra(MainActivity.EXTRA_SCREEN, MainActivity.SCREEN_SETTINGS)
        if (!itemId.isNullOrBlank()) putExtra(MainActivity.EXTRA_ITEM_ID, itemId)
    },
)

private fun cardColors(urgency: String, kind: String): Triple<androidx.glance.unit.ColorProvider, androidx.glance.unit.ColorProvider, androidx.glance.unit.ColorProvider> = when {
    kind == "exam" -> Triple(purpleBg, purpleFg, purpleTrack)
    urgency == "red" -> Triple(
        cp(Palette.pill("red", false).first, Palette.pill("red", true).first),
        cp(Palette.pill("red", false).second, Palette.pill("red", true).second),
        cp(Color(0xFFF3C6C6), Color(0xFF562828)),
    )
    urgency == "amber" -> Triple(
        cp(Palette.pill("amber", false).first, Palette.pill("amber", true).first),
        cp(Palette.pill("amber", false).second, Palette.pill("amber", true).second),
        cp(Color(0xFFECD5B4), Color(0xFF523C1E)),
    )
    else -> Triple(calmBg, calmFg, calmTrack)
}

private fun countdownIconRes(urgency: String, kind: String): Int = when {
    kind == "exam" -> R.drawable.ic_exam
    urgency == "red" -> R.drawable.ic_urgent
    else -> R.drawable.ic_clock
}

/** A single message in place of the list (no token, token invalid, loading, all done). */
@Composable
private fun Message(text: String, color: androidx.glance.unit.ColorProvider, onClick: androidx.glance.action.Action) {
    Box(GlanceModifier.fillMaxSize().clickable(onClick), contentAlignment = Alignment.Center) {
        Text(text, style = TextStyle(color = color, fontSize = 15.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center))
    }
}

/** 5-segment rounded countdown meter: fills from left to right as the deadline gets closer. */
@Composable
private fun CountdownBar(
    filled: Int,
    filledColor: androidx.glance.unit.ColorProvider,
    trackColor: androidx.glance.unit.ColorProvider,
    total: Int = 5,
) {
    Row(GlanceModifier.fillMaxWidth().height(5.dp), verticalAlignment = Alignment.CenterVertically) {
        for (i in 0 until total) {
            Box(
                GlanceModifier.defaultWeight().height(5.dp).cornerRadius(99.dp)
                    .background(if (i < filled) filledColor else trackColor),
            ) {}
            if (i < total - 1) Spacer(GlanceModifier.width(3.dp))
        }
    }
}

@Composable
private fun StatusMark(row: WidgetRow) {
    Box(GlanceModifier.width(20.dp), contentAlignment = Alignment.CenterStart) {
        when {
            row.kind == "exam" -> Image(
                ImageProvider(R.drawable.ic_exam), contentDescription = null,
                modifier = GlanceModifier.size(15.dp), colorFilter = ColorFilter.tint(purpleFg),
            )
            row.status == "unknown" -> Text("?", style = TextStyle(color = muted, fontSize = 15.sp, fontWeight = FontWeight.Bold))
            row.urgency == "red" -> Image(
                ImageProvider(R.drawable.ic_urgent), contentDescription = null,
                modifier = GlanceModifier.size(15.dp), colorFilter = ColorFilter.tint(red),
            )
            else -> Image(
                ImageProvider(R.drawable.ic_ring), contentDescription = null,
                modifier = GlanceModifier.size(14.dp), colorFilter = ColorFilter.tint(red),
            )
        }
    }
}

@Composable
private fun Pill(row: WidgetRow, showClock: Boolean = false) {
    val (light, fgLight) = Palette.pill(row.urgency, false)
    val (dark, fgDark) = Palette.pill(row.urgency, true)
    val text = cp(fgLight, fgDark)
    Row(
        GlanceModifier.background(cp(light, dark)).cornerRadius(99.dp).padding(horizontal = 9.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showClock) {
            Image(
                ImageProvider(countdownIconRes(row.urgency, row.kind)),
                contentDescription = null,
                modifier = GlanceModifier.size(12.dp),
                colorFilter = ColorFilter.tint(text),
            )
            Spacer(GlanceModifier.width(4.dp))
        }
        Text(row.remaining, style = TextStyle(color = text, fontSize = 12.sp, fontWeight = FontWeight.Bold), maxLines = 1)
    }
}

@Composable
private fun ItemRow(context: Context, row: WidgetRow, cardStyle: Boolean = false) {
    val baseMod = if (cardStyle) {
        GlanceModifier.fillMaxWidth().background(subtleTile).cornerRadius(14.dp).padding(horizontal = 10.dp, vertical = 7.dp)
    } else {
        GlanceModifier.fillMaxWidth().padding(vertical = 5.dp)
    }
    Row(
        baseMod.clickable(openApp(context, itemId = row.id)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusMark(row)
        Column(GlanceModifier.defaultWeight()) {
            Text(row.title, style = TextStyle(color = ink, fontSize = 14.sp, fontWeight = FontWeight.Medium), maxLines = 1)
            Text(row.meta, style = TextStyle(color = muted, fontSize = 11.sp), maxLines = 1)
        }
        Spacer(GlanceModifier.width(8.dp))
        Pill(row, showClock = cardStyle && row.urgency == "red")
    }
}

private fun urgencyAccent(urgency: String, kind: String): androidx.glance.unit.ColorProvider = when {
    kind == "exam" -> purpleFg
    urgency == "red" -> red
    urgency == "amber" -> cp(Palette.Amber, Palette.AmberOnDark)
    else -> calmFg
}

/** 4×2 and larger: "N 项没交" badge + open items, nearest first. */
class HomeworkWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            currentState(HomeworkWidgets.VERSION)
            ListWidgetContent(context, HomeworkWidgets.model(context), context.strings())
        }
    }
}

@Composable
internal fun ListWidgetContent(context: Context, model: WidgetModel, s: Strings) {
    val cardBg = if (model == WidgetModel.AllDone) greenSoftBg else bg
    Column(GlanceModifier.fillMaxSize().background(cardBg).cornerRadius(24.dp).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(GlanceModifier.defaultWeight().clickable(openApp(context)), verticalAlignment = Alignment.CenterVertically) {
                val count = (model as? WidgetModel.Items)?.pending
                if (count != null) {
                    Box(GlanceModifier.background(redSoftBg).cornerRadius(10.dp).padding(horizontal = 9.dp, vertical = 2.dp)) {
                        Text("$count", style = TextStyle(color = red, fontSize = 22.sp, fontWeight = FontWeight.Bold))
                    }
                    Spacer(GlanceModifier.width(8.dp))
                    Text(s.toHandIn, style = TextStyle(color = ink, fontSize = 15.sp, fontWeight = FontWeight.Medium))
                } else {
                    Text(s.widgetTitle, style = TextStyle(color = ink, fontSize = 17.sp, fontWeight = FontWeight.Bold))
                }
                (model as? WidgetModel.Items)?.staleLabel?.let {
                    Spacer(GlanceModifier.width(8.dp))
                    Text(it, style = TextStyle(color = muted, fontSize = 11.sp), maxLines = 1)
                }
            }
            if (model != WidgetModel.NoToken) Image(
                ImageProvider(R.drawable.ic_refresh), contentDescription = s.refresh, colorFilter = ColorFilter.tint(muted),
                modifier = GlanceModifier.size(30.dp).padding(4.dp).clickable(actionRunCallback<RefreshCallback>()),
            )
        }
        Spacer(GlanceModifier.height(6.dp))
        Box(GlanceModifier.fillMaxWidth().height(1.dp).background(dividerColor)) {}
        Spacer(GlanceModifier.height(4.dp))
        when (model) {
            WidgetModel.NoToken -> Message(s.widgetNoToken, muted, openApp(context, settings = true))
            WidgetModel.TokenInvalid -> Message(s.widgetTokenInvalid, red, openApp(context, settings = true))
            WidgetModel.Loading -> Message(s.loading, muted, openApp(context))
            WidgetModel.AllDone -> Message(s.widgetAllDone, greenFg, openApp(context))
            is WidgetModel.Items -> LazyColumn(GlanceModifier.fillMaxWidth().defaultWeight()) {
                items(model.rows) { ItemRow(context, it) }
            }
        }
    }
}

/** 2×2 hero countdown card: clock/alarm icon + dynamic 4-tier color + oversized number + 5-bar meter + due clock. */
class NextDueWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            currentState(HomeworkWidgets.VERSION)
            NextDueContent(context, HomeworkWidgets.model(context), context.strings())
        }
    }
}

@Composable
internal fun NextDueContent(context: Context, model: WidgetModel, s: Strings) {
    val first = (model as? WidgetModel.Items)?.rows?.firstOrNull()
    val (cardBg, fg, track) = when {
        model == WidgetModel.AllDone -> Triple(greenSoftBg, greenFg, calmTrack)
        first == null -> Triple(bg, muted, dividerColor)
        else -> cardColors(first.urgency, first.kind)
    }
    Column(GlanceModifier.fillMaxSize().background(cardBg).cornerRadius(24.dp).padding(14.dp).clickable(
        when (model) {
            WidgetModel.NoToken, WidgetModel.TokenInvalid -> openApp(context, settings = true)
            else -> openApp(context, itemId = first?.id)
        },
    )) {
        val notice: Pair<String, androidx.glance.unit.ColorProvider>? = when {
            model == WidgetModel.NoToken -> s.widgetNoToken to muted
            model == WidgetModel.TokenInvalid -> s.widgetTokenInvalidShort to red
            model == WidgetModel.AllDone -> s.widgetAllDone to greenFg
            first == null -> s.loading to muted
            else -> null
        }
        when {
            notice != null -> Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    notice.first,
                    style = TextStyle(color = notice.second, fontSize = if (model == WidgetModel.AllDone) 20.sp else 15.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center),
                )
            }
            first != null -> {
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        ImageProvider(countdownIconRes(first.urgency, first.kind)),
                        contentDescription = null,
                        modifier = GlanceModifier.size(15.dp),
                        colorFilter = ColorFilter.tint(fg),
                    )
                    Spacer(GlanceModifier.width(5.dp))
                    Text(s.dueNext, modifier = GlanceModifier.defaultWeight(), style = TextStyle(color = fg, fontSize = 12.sp, fontWeight = FontWeight.Medium), maxLines = 1)
                    first.weightLabel?.let { w ->
                        Box(GlanceModifier.background(track).cornerRadius(99.dp).padding(horizontal = 7.dp, vertical = 1.dp)) {
                            Text(w, style = TextStyle(color = fg, fontSize = 11.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                        }
                    }
                }
                Spacer(GlanceModifier.height(2.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(first.countdownNumber, style = TextStyle(color = fg, fontSize = 36.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                    Spacer(GlanceModifier.width(4.dp))
                    Text(first.countdownUnit, modifier = GlanceModifier.padding(bottom = 5.dp), style = TextStyle(color = fg, fontSize = 13.sp, fontWeight = FontWeight.Medium), maxLines = 1)
                }
                Spacer(GlanceModifier.height(4.dp))
                CountdownBar(first.countdownSegments, fg, track)
                Spacer(GlanceModifier.height(8.dp))
                Text(first.title, style = TextStyle(color = fg, fontSize = 13.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                Spacer(GlanceModifier.defaultWeight())
                val rest = model.pending - 1
                val footer = listOfNotNull(
                    first.dueClock,
                    model.staleLabel ?: if (rest > 0) s.moreLeft(rest) else s.onlyThisOne,
                ).joinToString(" · ")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(ImageProvider(R.drawable.ic_clock), contentDescription = null, modifier = GlanceModifier.size(11.dp), colorFilter = ColorFilter.tint(fg))
                    Spacer(GlanceModifier.width(4.dp))
                    Text(footer, style = TextStyle(color = fg, fontSize = 11.sp), maxLines = 1)
                }
            }
        }
    }
}

/** 4×1 compact single-row strip with left urgency accent bar + count badge + clock countdown pill. */
class StripWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            currentState(HomeworkWidgets.VERSION)
            StripWidgetContent(context, HomeworkWidgets.model(context), context.strings())
        }
    }
}

@Composable
internal fun StripWidgetContent(context: Context, model: WidgetModel, s: Strings) {
    val cardBg = if (model == WidgetModel.AllDone) greenSoftBg else bg
    Row(
        GlanceModifier.fillMaxSize().background(cardBg).cornerRadius(20.dp).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (model) {
            WidgetModel.NoToken -> Box(GlanceModifier.defaultWeight().clickable(openApp(context, settings = true))) {
                Text(s.widgetNoToken, style = TextStyle(color = muted, fontSize = 14.sp), maxLines = 1)
            }
            WidgetModel.TokenInvalid -> Box(GlanceModifier.defaultWeight().clickable(openApp(context, settings = true))) {
                Text(s.widgetTokenInvalid, style = TextStyle(color = red, fontSize = 14.sp, fontWeight = FontWeight.Medium), maxLines = 1)
            }
            WidgetModel.Loading -> Box(GlanceModifier.defaultWeight().clickable(openApp(context))) {
                Text(s.loading, style = TextStyle(color = muted, fontSize = 14.sp), maxLines = 1)
            }
            WidgetModel.AllDone -> Box(GlanceModifier.defaultWeight().clickable(openApp(context))) {
                Text(s.widgetAllDone, style = TextStyle(color = greenFg, fontSize = 15.sp, fontWeight = FontWeight.Medium), maxLines = 1)
            }
            is WidgetModel.Items -> {
                val first = model.rows.first()
                Box(GlanceModifier.width(4.dp).height(28.dp).cornerRadius(99.dp).background(urgencyAccent(first.urgency, first.kind))) {}
                Spacer(GlanceModifier.width(8.dp))
                Box(
                    GlanceModifier.background(redSoftBg).cornerRadius(10.dp).padding(horizontal = 8.dp, vertical = 2.dp)
                        .clickable(openApp(context)),
                ) {
                    Text("${model.pending}", style = TextStyle(color = red, fontSize = 18.sp, fontWeight = FontWeight.Bold))
                }
                Spacer(GlanceModifier.width(10.dp))
                Column(GlanceModifier.defaultWeight().clickable(openApp(context, itemId = first.id))) {
                    Text(first.title, style = TextStyle(color = ink, fontSize = 14.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                    val sub = listOfNotNull(first.meta.takeIf { it.isNotBlank() }, first.dueClock).joinToString(" · ")
                    Text(sub, style = TextStyle(color = muted, fontSize = 11.sp), maxLines = 1)
                }
                Spacer(GlanceModifier.width(8.dp))
                Box(GlanceModifier.clickable(openApp(context, itemId = first.id))) {
                    Pill(first, showClock = true)
                }
            }
        }
        if (model != WidgetModel.NoToken) {
            Spacer(GlanceModifier.width(4.dp))
            Image(
                ImageProvider(R.drawable.ic_refresh), contentDescription = s.refresh, colorFilter = ColorFilter.tint(muted),
                modifier = GlanceModifier.size(28.dp).padding(4.dp).clickable(actionRunCallback<RefreshCallback>()),
            )
        }
    }
}

/** 4×4 dashboard overview card: dual KPI header cards (pending count + clock countdown) + rounded item cards. */
class LargeListWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            currentState(HomeworkWidgets.VERSION)
            LargeListWidgetContent(context, HomeworkWidgets.model(context), context.strings())
        }
    }
}

@Composable
internal fun LargeListWidgetContent(context: Context, model: WidgetModel, s: Strings) {
    val cardBg = if (model == WidgetModel.AllDone) greenSoftBg else bg
    Column(GlanceModifier.fillMaxSize().background(cardBg).cornerRadius(24.dp).padding(horizontal = 14.dp, vertical = 14.dp)) {
        val itemsModel = model as? WidgetModel.Items
        if (itemsModel != null) {
            val first = itemsModel.rows.first()
            val examCount = itemsModel.rows.count { it.kind == "exam" }
            val otherCount = itemsModel.pending - examCount
            val (dueBg, dueFg, dueTrack) = cardColors(first.urgency, first.kind)
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(
                    GlanceModifier.defaultWeight().background(subtleTile).cornerRadius(16.dp)
                        .padding(horizontal = 12.dp, vertical = 10.dp).clickable(openApp(context)),
                ) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("${itemsModel.pending}", style = TextStyle(color = red, fontSize = 28.sp, fontWeight = FontWeight.Bold))
                        Spacer(GlanceModifier.width(4.dp))
                        Text(s.toHandIn, modifier = GlanceModifier.padding(bottom = 4.dp), style = TextStyle(color = ink, fontSize = 13.sp, fontWeight = FontWeight.Medium))
                    }
                    Spacer(GlanceModifier.height(4.dp))
                    Text(s.summaryBreakdown(examCount, otherCount), style = TextStyle(color = muted, fontSize = 11.sp), maxLines = 1)
                }
                Spacer(GlanceModifier.width(8.dp))
                Column(
                    GlanceModifier.defaultWeight().background(dueBg).cornerRadius(16.dp)
                        .padding(horizontal = 12.dp, vertical = 10.dp).clickable(openApp(context, itemId = first.id)),
                ) {
                    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            ImageProvider(countdownIconRes(first.urgency, first.kind)),
                            contentDescription = null,
                            modifier = GlanceModifier.size(13.dp),
                            colorFilter = ColorFilter.tint(dueFg),
                        )
                        Spacer(GlanceModifier.width(4.dp))
                        Text(s.dueNext, modifier = GlanceModifier.defaultWeight(), style = TextStyle(color = dueFg, fontSize = 11.sp, fontWeight = FontWeight.Medium), maxLines = 1)
                        Image(
                            ImageProvider(R.drawable.ic_refresh), contentDescription = s.refresh, colorFilter = ColorFilter.tint(dueFg),
                            modifier = GlanceModifier.size(18.dp).clickable(actionRunCallback<RefreshCallback>()),
                        )
                    }
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(first.countdownNumber, style = TextStyle(color = dueFg, fontSize = 24.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                        Spacer(GlanceModifier.width(3.dp))
                        Text(first.countdownUnit, modifier = GlanceModifier.padding(bottom = 3.dp), style = TextStyle(color = dueFg, fontSize = 11.sp, fontWeight = FontWeight.Medium), maxLines = 1)
                    }
                    Spacer(GlanceModifier.height(3.dp))
                    CountdownBar(first.countdownSegments, dueFg, dueTrack)
                    Spacer(GlanceModifier.height(3.dp))
                    Text(first.dueClock ?: first.course, style = TextStyle(color = dueFg, fontSize = 10.sp), maxLines = 1)
                }
            }
            Spacer(GlanceModifier.height(10.dp))
            LazyColumn(GlanceModifier.fillMaxWidth().defaultWeight()) {
                items(itemsModel.rows) { row ->
                    Column(GlanceModifier.fillMaxWidth()) {
                        ItemRow(context, row, cardStyle = true)
                        Spacer(GlanceModifier.height(6.dp))
                    }
                }
            }
        } else {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(s.widgetTitle, modifier = GlanceModifier.defaultWeight().clickable(openApp(context)), style = TextStyle(color = ink, fontSize = 18.sp, fontWeight = FontWeight.Bold))
                if (model != WidgetModel.NoToken) Image(
                    ImageProvider(R.drawable.ic_refresh), contentDescription = s.refresh, colorFilter = ColorFilter.tint(muted),
                    modifier = GlanceModifier.size(32.dp).padding(4.dp).clickable(actionRunCallback<RefreshCallback>()),
                )
            }
            Spacer(GlanceModifier.height(8.dp))
            when (model) {
                WidgetModel.NoToken -> Message(s.widgetNoToken, muted, openApp(context, settings = true))
                WidgetModel.TokenInvalid -> Message(s.widgetTokenInvalid, red, openApp(context, settings = true))
                WidgetModel.Loading -> Message(s.loading, muted, openApp(context))
                WidgetModel.AllDone -> Message(s.widgetAllDone, greenFg, openApp(context))
                else -> Unit
            }
        }
    }
}

/** 2×2 exams-only hero countdown card in exam purple with exam icon, 5-bar meter, weight badge, and due clock. */
class ExamsWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            currentState(HomeworkWidgets.VERSION)
            ExamsWidgetContent(context, HomeworkWidgets.model(context), context.strings())
        }
    }
}

@Composable
internal fun ExamsWidgetContent(context: Context, model: WidgetModel, s: Strings) {
    val exams = (model as? WidgetModel.Items)?.rows?.filter { it.kind == "exam" }.orEmpty()
    val first = exams.firstOrNull()
    val card = if (first == null) bg else purpleBg
    Column(GlanceModifier.fillMaxSize().background(card).cornerRadius(24.dp).padding(14.dp).clickable(
        when (model) {
            WidgetModel.NoToken, WidgetModel.TokenInvalid -> openApp(context, settings = true)
            else -> openApp(context, itemId = first?.id)
        },
    )) {
        val notice: Pair<String, androidx.glance.unit.ColorProvider>? = when {
            model == WidgetModel.NoToken -> s.widgetNoToken to muted
            model == WidgetModel.TokenInvalid -> s.widgetTokenInvalidShort to red
            model == WidgetModel.Loading -> s.loading to muted
            first == null -> s.noExams to purpleFg
            else -> null
        }
        when {
            notice != null -> Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    notice.first,
                    style = TextStyle(color = notice.second, fontSize = if (first == null && model is WidgetModel.Items) 17.sp else 15.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center),
                )
            }
            first != null -> {
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Image(ImageProvider(R.drawable.ic_exam), contentDescription = null, modifier = GlanceModifier.size(15.dp), colorFilter = ColorFilter.tint(purpleFg))
                    Spacer(GlanceModifier.width(5.dp))
                    Text(s.examsHeading, modifier = GlanceModifier.defaultWeight(), style = TextStyle(color = purpleFg, fontSize = 12.sp, fontWeight = FontWeight.Medium), maxLines = 1)
                    first.weightLabel?.let { w ->
                        Box(GlanceModifier.background(purpleTrack).cornerRadius(99.dp).padding(horizontal = 7.dp, vertical = 1.dp)) {
                            Text(w, style = TextStyle(color = purpleFg, fontSize = 11.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                        }
                    }
                }
                Spacer(GlanceModifier.height(2.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(first.countdownNumber, style = TextStyle(color = purpleFg, fontSize = 36.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                    Spacer(GlanceModifier.width(4.dp))
                    Text(first.countdownUnit, modifier = GlanceModifier.padding(bottom = 5.dp), style = TextStyle(color = purpleFg, fontSize = 13.sp, fontWeight = FontWeight.Medium), maxLines = 1)
                }
                Spacer(GlanceModifier.height(4.dp))
                CountdownBar(first.countdownSegments, purpleFg, purpleTrack)
                Spacer(GlanceModifier.height(8.dp))
                Text(first.title, style = TextStyle(color = purpleFg, fontSize = 13.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                Spacer(GlanceModifier.defaultWeight())
                val footer = if (exams.size > 1) s.moreExams(exams.size - 1)
                else listOfNotNull(first.course.takeIf { it.isNotBlank() }, first.dueClock).joinToString(" · ")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(ImageProvider(R.drawable.ic_clock), contentDescription = null, modifier = GlanceModifier.size(11.dp), colorFilter = ColorFilter.tint(purpleFg))
                    Spacer(GlanceModifier.width(4.dp))
                    Text(footer, style = TextStyle(color = purpleFg, fontSize = 11.sp), maxLines = 1)
                }
            }
        }
    }
}

/** 2×1 mini countdown pill: dynamic urgency color + clock/alarm icon + hero countdown + 2-line course/title. */
class MiniCountdownWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            currentState(HomeworkWidgets.VERSION)
            MiniCountdownContent(context, HomeworkWidgets.model(context), context.strings())
        }
    }
}

@Composable
internal fun MiniCountdownContent(context: Context, model: WidgetModel, s: Strings) {
    val first = (model as? WidgetModel.Items)?.rows?.firstOrNull()
    val (cardBg, textColor, _) = when {
        model == WidgetModel.AllDone -> Triple(greenSoftBg, greenFg, calmTrack)
        first == null -> Triple(bg, muted, dividerColor)
        else -> cardColors(first.urgency, first.kind)
    }
    Row(
        GlanceModifier.fillMaxSize().background(cardBg).cornerRadius(20.dp).padding(horizontal = 12.dp, vertical = 8.dp)
            .clickable(
                when (model) {
                    WidgetModel.NoToken, WidgetModel.TokenInvalid -> openApp(context, settings = true)
                    else -> openApp(context, itemId = first?.id)
                },
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            model == WidgetModel.NoToken -> Text(s.widgetNoToken, style = TextStyle(color = muted, fontSize = 12.sp), maxLines = 2)
            model == WidgetModel.TokenInvalid -> Text(s.widgetTokenInvalid, style = TextStyle(color = red, fontSize = 12.sp), maxLines = 2)
            model == WidgetModel.AllDone -> Text(s.widgetAllDone, style = TextStyle(color = greenFg, fontSize = 14.sp, fontWeight = FontWeight.Bold), maxLines = 1)
            first == null -> Text(s.loading, style = TextStyle(color = muted, fontSize = 13.sp), maxLines = 1)
            else -> {
                Image(
                    ImageProvider(countdownIconRes(first.urgency, first.kind)),
                    contentDescription = null,
                    modifier = GlanceModifier.size(18.dp),
                    colorFilter = ColorFilter.tint(textColor),
                )
                Spacer(GlanceModifier.width(6.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(first.countdownNumber, style = TextStyle(color = textColor, fontSize = 24.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                    Spacer(GlanceModifier.width(2.dp))
                    Text(first.countdownUnit, modifier = GlanceModifier.padding(bottom = 3.dp), style = TextStyle(color = textColor, fontSize = 11.sp, fontWeight = FontWeight.Medium), maxLines = 1)
                }
                Spacer(GlanceModifier.width(8.dp))
                Column(GlanceModifier.defaultWeight()) {
                    Text(first.title, style = TextStyle(color = textColor, fontSize = 13.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                    val sub = listOfNotNull(first.course.takeIf { it.isNotBlank() }, first.weightLabel).joinToString(" · ")
                    Text(sub, style = TextStyle(color = textColor, fontSize = 11.sp), maxLines = 1)
                }
            }
        }
    }
}

class HomeworkWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = HomeworkWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        RefreshWorker.schedule(context)
    }
}

class NextDueWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NextDueWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        RefreshWorker.schedule(context)
    }
}

class StripWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = StripWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        RefreshWorker.schedule(context)
    }
}

class LargeListWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = LargeListWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        RefreshWorker.schedule(context)
    }
}

class ExamsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ExamsWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        RefreshWorker.schedule(context)
    }
}

class MiniCountdownWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MiniCountdownWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        RefreshWorker.schedule(context)
    }
}

/** 4×2 classic Material dual countdown cards: left = nearest task, right = next exam (or 2nd task). */
class SplitCountdownWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            currentState(HomeworkWidgets.VERSION)
            SplitCountdownContent(context, HomeworkWidgets.model(context), context.strings())
        }
    }
}

@Composable
private fun HalfCountdownTile(
    context: Context,
    modifier: GlanceModifier,
    label: String,
    row: WidgetRow,
) {
    val (tileBg, fg, track) = cardColors(row.urgency, row.kind)
    Column(
        modifier.fillMaxHeight().background(tileBg).cornerRadius(20.dp).padding(12.dp)
            .clickable(openApp(context, itemId = row.id)),
    ) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Image(ImageProvider(countdownIconRes(row.urgency, row.kind)), contentDescription = null, modifier = GlanceModifier.size(14.dp), colorFilter = ColorFilter.tint(fg))
            Spacer(GlanceModifier.width(4.dp))
            Text(label, modifier = GlanceModifier.defaultWeight(), style = TextStyle(color = fg, fontSize = 11.sp, fontWeight = FontWeight.Medium), maxLines = 1)
            row.weightLabel?.let { w ->
                Box(GlanceModifier.background(track).cornerRadius(99.dp).padding(horizontal = 6.dp, vertical = 1.dp)) {
                    Text(w, style = TextStyle(color = fg, fontSize = 10.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                }
            }
        }
        Spacer(GlanceModifier.height(4.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(row.countdownNumber, style = TextStyle(color = fg, fontSize = 30.sp, fontWeight = FontWeight.Bold), maxLines = 1)
            Spacer(GlanceModifier.width(3.dp))
            Text(row.countdownUnit, modifier = GlanceModifier.padding(bottom = 4.dp), style = TextStyle(color = fg, fontSize = 12.sp, fontWeight = FontWeight.Medium), maxLines = 1)
        }
        Spacer(GlanceModifier.height(4.dp))
        CountdownBar(row.countdownSegments, fg, track)
        Spacer(GlanceModifier.height(6.dp))
        Text(row.title, style = TextStyle(color = fg, fontSize = 12.sp, fontWeight = FontWeight.Bold), maxLines = 1)
        Spacer(GlanceModifier.defaultWeight())
        Text(listOfNotNull(row.course.takeIf { it.isNotBlank() }, row.dueClock).joinToString(" · "), style = TextStyle(color = fg, fontSize = 10.sp), maxLines = 1)
    }
}

@Composable
internal fun SplitCountdownContent(context: Context, model: WidgetModel, s: Strings) {
    val cardBg = if (model == WidgetModel.AllDone) greenSoftBg else bg
    Box(GlanceModifier.fillMaxSize().background(cardBg).cornerRadius(24.dp).padding(10.dp)) {
        when (model) {
            WidgetModel.NoToken -> Message(s.widgetNoToken, muted, openApp(context, settings = true))
            WidgetModel.TokenInvalid -> Message(s.widgetTokenInvalid, red, openApp(context, settings = true))
            WidgetModel.Loading -> Message(s.loading, muted, openApp(context))
            WidgetModel.AllDone -> Message(s.widgetAllDone, greenFg, openApp(context))
            is WidgetModel.Items -> {
                val left = model.rows.first()
                val right = model.rows.firstOrNull { it.kind == "exam" && it.id != left.id }
                    ?: model.rows.getOrNull(1)
                Row(GlanceModifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    HalfCountdownTile(context, GlanceModifier.defaultWeight(), s.dueNext, left)
                    Spacer(GlanceModifier.width(8.dp))
                    if (right != null) {
                        val rightLabel = if (right.kind == "exam") s.examsHeading else s.dueNext
                        HalfCountdownTile(context, GlanceModifier.defaultWeight(), rightLabel, right)
                    } else {
                        Column(
                            GlanceModifier.defaultWeight().fillMaxSize().background(subtleTile).cornerRadius(20.dp)
                                .padding(12.dp).clickable(openApp(context)),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Image(ImageProvider(R.drawable.ic_exam), contentDescription = null, modifier = GlanceModifier.size(20.dp), colorFilter = ColorFilter.tint(muted))
                            Spacer(GlanceModifier.height(4.dp))
                            Text(s.onlyThisOne, style = TextStyle(color = muted, fontSize = 12.sp, textAlign = TextAlign.Center))
                        }
                    }
                }
            }
        }
    }
}

/** 4×2 classic Material Calendar-style schedule timeline with rounded date chips on the left. */
class WeekTimelineWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            currentState(HomeworkWidgets.VERSION)
            WeekTimelineContent(context, HomeworkWidgets.model(context), context.strings())
        }
    }
}

@Composable
internal fun WeekTimelineContent(context: Context, model: WidgetModel, s: Strings) {
    val cardBg = if (model == WidgetModel.AllDone) greenSoftBg else bg
    Column(GlanceModifier.fillMaxSize().background(cardBg).cornerRadius(24.dp).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(GlanceModifier.defaultWeight().clickable(openApp(context)), verticalAlignment = Alignment.CenterVertically) {
                Box(GlanceModifier.background(primarySoftBg).cornerRadius(8.dp).padding(horizontal = 7.dp, vertical = 2.dp)) {
                    Text(s.timelineHeading, style = TextStyle(color = primary, fontSize = 12.sp, fontWeight = FontWeight.Bold))
                }
                (model as? WidgetModel.Items)?.let { items ->
                    Spacer(GlanceModifier.width(8.dp))
                    Text("${items.pending} ${s.toHandIn}", style = TextStyle(color = muted, fontSize = 12.sp), maxLines = 1)
                }
            }
            if (model != WidgetModel.NoToken) Image(
                ImageProvider(R.drawable.ic_refresh), contentDescription = s.refresh, colorFilter = ColorFilter.tint(muted),
                modifier = GlanceModifier.size(28.dp).padding(4.dp).clickable(actionRunCallback<RefreshCallback>()),
            )
        }
        Spacer(GlanceModifier.height(6.dp))
        when (model) {
            WidgetModel.NoToken -> Message(s.widgetNoToken, muted, openApp(context, settings = true))
            WidgetModel.TokenInvalid -> Message(s.widgetTokenInvalid, red, openApp(context, settings = true))
            WidgetModel.Loading -> Message(s.loading, muted, openApp(context))
            WidgetModel.AllDone -> Message(s.widgetAllDone, greenFg, openApp(context))
            is WidgetModel.Items -> LazyColumn(GlanceModifier.fillMaxWidth().defaultWeight()) {
                items(model.rows) { row ->
                    val (chipBg, chipFg, _) = cardColors(row.urgency, row.kind)
                    Column(GlanceModifier.fillMaxWidth()) {
                        Row(
                            GlanceModifier.fillMaxWidth().background(subtleTile).cornerRadius(14.dp)
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                .clickable(openApp(context, itemId = row.id)),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                GlanceModifier.width(50.dp).background(chipBg).cornerRadius(10.dp).padding(vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(row.dateDay, style = TextStyle(color = chipFg, fontSize = 11.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                                if (row.dateTime.isNotBlank()) {
                                    Text(row.dateTime, style = TextStyle(color = chipFg, fontSize = 10.sp), maxLines = 1)
                                }
                            }
                            Spacer(GlanceModifier.width(10.dp))
                            Column(GlanceModifier.defaultWeight()) {
                                Text(row.title, style = TextStyle(color = ink, fontSize = 13.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                                Text(row.meta, style = TextStyle(color = muted, fontSize = 11.sp), maxLines = 1)
                            }
                            Spacer(GlanceModifier.width(6.dp))
                            Pill(row, showClock = row.urgency == "red")
                        }
                        Spacer(GlanceModifier.height(5.dp))
                    }
                }
            }
        }
    }
}

class SplitCountdownWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SplitCountdownWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        RefreshWorker.schedule(context)
    }
}

class WeekTimelineWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WeekTimelineWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        RefreshWorker.schedule(context)
    }
}
