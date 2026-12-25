package app.homeworkwidget.widget

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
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
import app.homeworkwidget.core.Links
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

    /** Number of placed instances of a widget kind ("list" | "next" | "strip" | "large" | "exams" | "mini"). */
    fun placedCount(context: Context, kind: String): Int {
        val receiver = when (kind) {
            "next" -> NextDueWidgetReceiver::class.java
            "strip" -> StripWidgetReceiver::class.java
            "large" -> LargeListWidgetReceiver::class.java
            "exams" -> ExamsWidgetReceiver::class.java
            "mini" -> MiniCountdownWidgetReceiver::class.java
            else -> HomeworkWidgetReceiver::class.java
        }
        return runCatching {
            AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, receiver)).size
        }.getOrDefault(0)
    }

    fun totalPlacedCount(context: Context): Int =
        listOf("list", "next", "strip", "large", "exams", "mini").sumOf { placedCount(context, it) }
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
private val subtleTile = cp(Color(0xFFF4EFE8), Color(0xFF2B2724))
private val dividerColor = cp(Color(0xFFE7E0D6), Color(0xFF332F2B))
private val ink = cp(Palette.TextLight, Palette.TextDark)
private val muted = cp(Palette.MutedLight, Palette.MutedDark)
private val red = cp(Palette.Red, Palette.RedOnDark)
private val redSoftBg = cp(Color(0xFFFCECEC), Color(0xFF3A1E1E))
private val purpleFg = cp(Palette.Purple, Palette.PurpleOnDark)
private val purpleBg = cp(Color(0xFFEFEDF8), Color(0xFF28243D))
private val purpleTrack = cp(Color(0xFFD9D3F0), Color(0xFF3E3859))

private fun openApp(context: Context, settings: Boolean = false) = actionStartActivity(
    Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK
        if (settings) putExtra(MainActivity.EXTRA_SCREEN, MainActivity.SCREEN_SETTINGS)
    },
)

private fun openMoodle(url: String) =
    if (Links.isAllowed(url)) actionStartActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) else null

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
            if (i < total - 1) Spacer(GlanceModifier.width(2.dp))
        }
    }
}

@Composable
private fun StatusMark(row: WidgetRow) {
    Box(GlanceModifier.width(18.dp), contentAlignment = Alignment.CenterStart) {
        if (row.kind != "exam" && row.status == "unknown") {
            Text("?", style = TextStyle(color = muted, fontSize = 15.sp, fontWeight = FontWeight.Bold))
        } else {
            val color = if (row.kind == "exam") purpleFg else red
            Image(ImageProvider(R.drawable.ic_ring), contentDescription = null, modifier = GlanceModifier.size(14.dp), colorFilter = ColorFilter.tint(color))
        }
    }
}

@Composable
private fun Pill(row: WidgetRow) {
    val (light, _) = Palette.pill(row.urgency, false)
    val (dark, _) = Palette.pill(row.urgency, true)
    val text = cp(Palette.pill(row.urgency, false).second, Palette.pill(row.urgency, true).second)
    Box(GlanceModifier.background(cp(light, dark)).cornerRadius(99.dp).padding(horizontal = 10.dp, vertical = 3.dp)) {
        Text(row.remaining, style = TextStyle(color = text, fontSize = 12.sp, fontWeight = FontWeight.Bold), maxLines = 1)
    }
}

@Composable
private fun ItemRow(row: WidgetRow, cardStyle: Boolean = false) {
    val click = openMoodle(row.url)
    val baseMod = if (cardStyle) {
        GlanceModifier.fillMaxWidth().background(subtleTile).cornerRadius(14.dp).padding(horizontal = 10.dp, vertical = 7.dp)
    } else {
        GlanceModifier.fillMaxWidth().padding(vertical = 5.dp)
    }
    Row(
        if (click != null) baseMod.clickable(click) else baseMod,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusMark(row)
        Column(GlanceModifier.defaultWeight()) {
            Text(row.title, style = TextStyle(color = ink, fontSize = 14.sp, fontWeight = FontWeight.Medium), maxLines = 1)
            Text(row.meta, style = TextStyle(color = muted, fontSize = 11.sp), maxLines = 1)
        }
        Spacer(GlanceModifier.width(8.dp))
        Pill(row)
    }
}

private fun urgencyAccent(urgency: String, kind: String): androidx.glance.unit.ColorProvider = when {
    kind == "exam" -> purpleFg
    urgency == "red" -> red
    urgency == "amber" -> cp(Palette.Amber, Palette.AmberOnDark)
    else -> muted
}

private fun urgencyTrack(urgency: String): androidx.glance.unit.ColorProvider = when (urgency) {
    "red" -> cp(Color(0xFFF3C6C6), Color(0xFF562828))
    "amber" -> cp(Color(0xFFECD5B4), Color(0xFF523C1E))
    else -> cp(Color(0xFFDDD6CC), Color(0xFF3E3A35))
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
    Column(GlanceModifier.fillMaxSize().background(bg).cornerRadius(24.dp).padding(horizontal = 16.dp, vertical = 12.dp)) {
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
            WidgetModel.AllDone -> Message(s.widgetAllDone, cp(Palette.Green, Palette.GreenOnDark), openApp(context))
            is WidgetModel.Items -> LazyColumn(GlanceModifier.fillMaxWidth().defaultWeight()) {
                items(model.rows) { ItemRow(it) }
            }
        }
    }
}

/** 2×2 hero countdown card: oversized number + 10-segment urgency bar + exact due clock + weight badge. */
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
    val urgency = first?.urgency ?: "normal"
    val (bgLight, fgLight) = Palette.pill(urgency, false)
    val (bgDark, fgDark) = Palette.pill(urgency, true)
    val fg = cp(fgLight, fgDark)
    val card = if (first == null) bg else cp(bgLight, bgDark)
    val badgeBg = urgencyTrack(urgency)
    Column(GlanceModifier.fillMaxSize().background(card).cornerRadius(24.dp).padding(14.dp).clickable(
        when (model) {
            WidgetModel.NoToken, WidgetModel.TokenInvalid -> openApp(context, settings = true)
            else -> first?.let { openMoodle(it.url) } ?: openApp(context)
        },
    )) {
        val notice: Pair<String, androidx.glance.unit.ColorProvider>? = when {
            model == WidgetModel.NoToken -> s.widgetNoToken to muted
            model == WidgetModel.TokenInvalid -> s.widgetTokenInvalidShort to red
            model == WidgetModel.AllDone -> s.widgetAllDone to cp(Palette.Green, Palette.GreenOnDark)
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
                    Text(s.dueNext, modifier = GlanceModifier.defaultWeight(), style = TextStyle(color = fg, fontSize = 12.sp, fontWeight = FontWeight.Medium), maxLines = 1)
                    first.weightLabel?.let { w ->
                        Box(GlanceModifier.background(badgeBg).cornerRadius(99.dp).padding(horizontal = 7.dp, vertical = 1.dp)) {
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
                CountdownBar(first.countdownSegments, fg, badgeBg)
                Spacer(GlanceModifier.height(8.dp))
                Text(first.title, style = TextStyle(color = fg, fontSize = 13.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                Spacer(GlanceModifier.defaultWeight())
                val rest = model.pending - 1
                val footer = listOfNotNull(
                    first.dueClock,
                    model.staleLabel ?: if (rest > 0) s.moreLeft(rest) else s.onlyThisOne,
                ).joinToString(" · ")
                Text(footer, style = TextStyle(color = fg, fontSize = 11.sp), maxLines = 1)
            }
        }
    }
}

/** 4×1 compact single-row strip with left urgency accent bar + count badge + countdown pill. */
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
    Row(
        GlanceModifier.fillMaxSize().background(bg).cornerRadius(20.dp).padding(horizontal = 12.dp, vertical = 8.dp),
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
                Text(s.widgetAllDone, style = TextStyle(color = cp(Palette.Green, Palette.GreenOnDark), fontSize = 15.sp, fontWeight = FontWeight.Medium), maxLines = 1)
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
                Column(GlanceModifier.defaultWeight().clickable(openMoodle(first.url) ?: openApp(context))) {
                    Text(first.title, style = TextStyle(color = ink, fontSize = 14.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                    val sub = listOfNotNull(first.meta.takeIf { it.isNotBlank() }, first.dueClock).joinToString(" · ")
                    Text(sub, style = TextStyle(color = muted, fontSize = 11.sp), maxLines = 1)
                }
                Spacer(GlanceModifier.width(8.dp))
                Pill(first)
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

/** 4×4 dashboard overview card: dual KPI header cards (pending count + nearest countdown) + rounded item cards. */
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
    Column(GlanceModifier.fillMaxSize().background(bg).cornerRadius(24.dp).padding(horizontal = 14.dp, vertical = 14.dp)) {
        val itemsModel = model as? WidgetModel.Items
        if (itemsModel != null) {
            val first = itemsModel.rows.first()
            val examCount = itemsModel.rows.count { it.kind == "exam" }
            val otherCount = itemsModel.pending - examCount
            val (dueBgL, dueFgL) = Palette.pill(first.urgency, false)
            val (dueBgD, dueFgD) = Palette.pill(first.urgency, true)
            val dueBg = cp(dueBgL, dueBgD)
            val dueFg = cp(dueFgL, dueFgD)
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
                    Text(s.summaryBreakdown(examCount, otherCount), style = TextStyle(color = muted, fontSize = 11.sp), maxLines = 1)
                }
                Spacer(GlanceModifier.width(8.dp))
                Column(
                    GlanceModifier.defaultWeight().background(dueBg).cornerRadius(16.dp)
                        .padding(horizontal = 12.dp, vertical = 10.dp).clickable(openMoodle(first.url) ?: openApp(context)),
                ) {
                    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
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
                    Text(first.dueClock ?: first.course, style = TextStyle(color = dueFg, fontSize = 11.sp), maxLines = 1)
                }
            }
            Spacer(GlanceModifier.height(10.dp))
            LazyColumn(GlanceModifier.fillMaxWidth().defaultWeight()) {
                items(itemsModel.rows) { row ->
                    Column(GlanceModifier.fillMaxWidth()) {
                        ItemRow(row, cardStyle = true)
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
                WidgetModel.AllDone -> Message(s.widgetAllDone, cp(Palette.Green, Palette.GreenOnDark), openApp(context))
                else -> Unit
            }
        }
    }
}

/** 2×2 exams-only hero countdown card in exam purple with 10-segment progress bar and weight badge. */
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
            else -> first?.let { openMoodle(it.url) } ?: openApp(context)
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
                Text(footer, style = TextStyle(color = purpleFg, fontSize = 11.sp), maxLines = 1)
            }
        }
    }
}

/** 2×1 mini countdown pill: urgency-colored compact capsule with hero countdown + 2-line course/title. */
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
    val urgency = first?.urgency ?: "normal"
    val (bgLight, fgLight) = Palette.pill(urgency, false)
    val (bgDark, fgDark) = Palette.pill(urgency, true)
    val fg = cp(fgLight, fgDark)
    val card = when {
        first == null -> bg
        first.kind == "exam" -> purpleBg
        else -> cp(bgLight, bgDark)
    }
    val textColor = if (first?.kind == "exam") purpleFg else fg
    Row(
        GlanceModifier.fillMaxSize().background(card).cornerRadius(20.dp).padding(horizontal = 12.dp, vertical = 8.dp)
            .clickable(
                when (model) {
                    WidgetModel.NoToken, WidgetModel.TokenInvalid -> openApp(context, settings = true)
                    else -> first?.let { openMoodle(it.url) } ?: openApp(context)
                },
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            model == WidgetModel.NoToken -> Text(s.widgetNoToken, style = TextStyle(color = muted, fontSize = 12.sp), maxLines = 2)
            model == WidgetModel.TokenInvalid -> Text(s.widgetTokenInvalid, style = TextStyle(color = red, fontSize = 12.sp), maxLines = 2)
            model == WidgetModel.AllDone -> Text(s.widgetAllDone, style = TextStyle(color = cp(Palette.Green, Palette.GreenOnDark), fontSize = 14.sp, fontWeight = FontWeight.Bold), maxLines = 1)
            first == null -> Text(s.loading, style = TextStyle(color = muted, fontSize = 13.sp), maxLines = 1)
            else -> {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(first.countdownNumber, style = TextStyle(color = textColor, fontSize = 26.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                    Spacer(GlanceModifier.width(2.dp))
                    Text(first.countdownUnit, modifier = GlanceModifier.padding(bottom = 3.dp), style = TextStyle(color = textColor, fontSize = 11.sp, fontWeight = FontWeight.Medium), maxLines = 1)
                }
                Spacer(GlanceModifier.width(10.dp))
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
