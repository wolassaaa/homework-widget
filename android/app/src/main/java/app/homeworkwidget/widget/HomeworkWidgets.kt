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
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.ColorFilter
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.currentState
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.glance.background
import androidx.glance.color.ColorProvider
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
import androidx.glance.text.TextAlign
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.homeworkwidget.core.Strings
import app.homeworkwidget.ui.strings
import app.homeworkwidget.core.Links
import app.homeworkwidget.core.WidgetModel
import app.homeworkwidget.core.WidgetRow
import app.homeworkwidget.core.widgetModel
import app.homeworkwidget.data.AppGraph
import app.homeworkwidget.data.RefreshWorker
import app.homeworkwidget.R
import app.homeworkwidget.ui.MainActivity
import app.homeworkwidget.ui.Palette
import java.time.ZoneId

object HomeworkWidgets {
    /** Bumped on every refresh. The content reads it, so update() really recomposes each placed widget. */
    val VERSION = longPreferencesKey("version")

    suspend fun updateAll(context: Context) {
        val manager = GlanceAppWidgetManager(context)
        for (widget in listOf(HomeworkWidget(), NextDueWidget())) {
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

    /** Number of placed instances of the "list" (4×2) or "next" (2×2) widget on the home screen. */
    fun placedCount(context: Context, kind: String): Int {
        val receiver = if (kind == "next") NextDueWidgetReceiver::class.java else HomeworkWidgetReceiver::class.java
        return runCatching {
            AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, receiver)).size
        }.getOrDefault(0)
    }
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
private val ink = cp(Palette.TextLight, Palette.TextDark)
private val muted = cp(Palette.MutedLight, Palette.MutedDark)
private val red = cp(Palette.Red, Palette.RedOnDark)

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
        Text(text, style = TextStyle(color = color, fontSize = 15.sp, fontWeight = FontWeight.Medium))
    }
}

@Composable
private fun StatusMark(row: WidgetRow) {
    // A drawn ring, not the "○" character: phone fonts lack it and fall back to a tiny CJK glyph.
    Box(GlanceModifier.width(18.dp), contentAlignment = Alignment.CenterStart) {
        if (row.kind != "exam" && row.status == "unknown") {
            Text("?", style = TextStyle(color = muted, fontSize = 15.sp, fontWeight = FontWeight.Bold))
        } else {
            val color = if (row.kind == "exam") cp(Palette.Purple, Palette.PurpleOnDark) else red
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
        Text(row.remaining, style = TextStyle(color = text, fontSize = 13.sp, fontWeight = FontWeight.Medium), maxLines = 1)
    }
}

@Composable
private fun ItemRow(row: WidgetRow) {
    val click = openMoodle(row.url)
    Row(
        (if (click != null) GlanceModifier.clickable(click) else GlanceModifier).fillMaxWidth().padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusMark(row)
        Column(GlanceModifier.defaultWeight()) {
            Text(row.title, style = TextStyle(color = ink, fontSize = 15.sp, fontWeight = FontWeight.Medium), maxLines = 1)
            Text(row.meta, style = TextStyle(color = muted, fontSize = 12.sp), maxLines = 1)
        }
        Spacer(GlanceModifier.width(8.dp))
        Pill(row)
    }
}

/** 4×2 and larger: "N 项没交" and the open items, nearest first (scrolls when taller). */
class HomeworkWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            currentState(HomeworkWidgets.VERSION) // a state read: recompose when a refresh bumps it
            ListWidgetContent(context, HomeworkWidgets.model(context), context.strings())
        }
    }
}

@Composable
internal fun ListWidgetContent(context: Context, model: WidgetModel, s: Strings) {
    Column(GlanceModifier.fillMaxSize().background(bg).cornerRadius(24.dp).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(GlanceModifier.defaultWeight().clickable(openApp(context)), verticalAlignment = Alignment.Bottom) {
                val count = (model as? WidgetModel.Items)?.pending
                if (count != null) {
                    Text("$count", style = TextStyle(color = red, fontSize = 28.sp, fontWeight = FontWeight.Bold))
                    Spacer(GlanceModifier.width(6.dp))
                    Text(s.toHandIn, modifier = GlanceModifier.padding(bottom = 4.dp), style = TextStyle(color = ink, fontSize = 15.sp))
                } else {
                    Text(s.widgetTitle, style = TextStyle(color = ink, fontSize = 17.sp, fontWeight = FontWeight.Bold))
                }
                (model as? WidgetModel.Items)?.staleLabel?.let {
                    Spacer(GlanceModifier.width(8.dp))
                    Text(it, modifier = GlanceModifier.padding(bottom = 5.dp), style = TextStyle(color = muted, fontSize = 12.sp), maxLines = 1)
                }
            }
            if (model != WidgetModel.NoToken) Image(
                ImageProvider(R.drawable.ic_refresh), contentDescription = s.refresh, colorFilter = ColorFilter.tint(muted),
                modifier = GlanceModifier.size(32.dp).padding(4.dp).clickable(actionRunCallback<RefreshCallback>()),
            )
        }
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

/** 2×2: only the nearest deadline; the card's colour follows its urgency. */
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
                Text(s.dueNext, style = TextStyle(color = fg, fontSize = 13.sp))
                Text(first.remaining, style = TextStyle(color = fg, fontSize = 26.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                Text(first.title, style = TextStyle(color = fg, fontSize = 14.sp, fontWeight = FontWeight.Medium), maxLines = 2)
                Spacer(GlanceModifier.defaultWeight())
                val rest = model.pending - 1
                Text(
                    model.staleLabel ?: if (rest > 0) s.moreLeft(rest) else s.onlyThisOne,
                    style = TextStyle(color = fg, fontSize = 12.sp), maxLines = 1,
                )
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
