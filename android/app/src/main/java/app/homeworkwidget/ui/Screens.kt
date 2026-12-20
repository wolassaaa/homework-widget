package app.homeworkwidget.ui

import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.homeworkwidget.core.CourseGroup
import app.homeworkwidget.core.Item
import app.homeworkwidget.core.Present
import app.homeworkwidget.core.Strings
import app.homeworkwidget.core.listModel
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
private fun Page(content: @Composable () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.safeDrawingPadding()) { content() }
    }
}

@Composable
private fun Header(title: String, action: String, onAction: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
        TextButton(onClick = onAction) { Text(action, fontSize = 15.sp) }
    }
}

@Composable
private fun Note(text: String?) {
    if (text == null) return
    Text(
        text, Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListScreen(ui: UiState, actions: ScreenActions) = Page {
    val s = ui.text
    Column(Modifier.fillMaxSize()) {
        Header(s.appName, s.settings, actions::openSettings)
        val fetched = ui.snapshot?.fetchedAt?.let {
            s.fetchedAt(Instant.ofEpochSecond(it).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("M/d HH:mm")))
        }
        Note(listOfNotNull(ui.message, fetched).joinToString("  ·  ").ifEmpty { null })
        PullToRefreshBox(isRefreshing = ui.refreshing, onRefresh = actions::refresh, modifier = Modifier.weight(1f)) {
            val groups = listModel(ui.snapshot)
            when {
                !ui.hasToken -> Empty(s.notConnected, s.goToSettings, actions::openSettings)
                ui.snapshot == null -> Empty(if (ui.refreshing) s.loading else s.noDataPull, null) {}
                groups.isEmpty() -> Empty(s.nothingSoon, null) {}
                else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(groups, key = { it.course }) { CourseCard(it, ui.now, s, actions) }
                }
            }
        }
    }
}

@Composable
private fun Empty(text: String, button: String?, onClick: () -> Unit) {
    // Scrollable so pull-to-refresh works; at least one screen tall so Center really centres.
    BoxWithConstraints(Modifier.fillMaxSize()) {
    val screen = maxHeight
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).heightIn(min = screen).padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Text(text, fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (button != null) {
            Spacer(Modifier.height(16.dp))
            Button(onClick = onClick) { Text(button) }
        }
    }
    }
}

@Composable
private fun CourseCard(group: CourseGroup, now: Long, s: Strings, actions: ScreenActions) {
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 12.dp)) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(group.course, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    Text(group.courseName, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(
                    if (group.pending > 0) s.leftCount(group.pending) else s.allHandedIn, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                    color = if (group.pending > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(4.dp))
            group.items.forEach { ItemRow(it, now, s, actions) }
        }
    }
}

@Composable
private fun ItemRow(item: Item, now: Long, s: Strings, actions: ScreenActions) {
    val dark = isSystemInDarkTheme()
    val urgency = Present.urgency(item, now)
    val done = item.status == "submitted"
    val (mark, markColor) = when {
        done -> "✓" to if (dark) Palette.GreenOnDark else Palette.Green
        item.status == "unknown" -> "?" to MaterialTheme.colorScheme.onSurfaceVariant
        item.kind == "exam" -> "○" to if (dark) Palette.PurpleOnDark else Palette.Purple
        else -> "○" to MaterialTheme.colorScheme.primary
    }
    val textColor = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.fillMaxWidth().clickable { actions.open(item.url) }.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (mark == "○") {
            // A drawn ring: phone fonts lack "○" and fall back to a tiny CJK glyph.
            Box(Modifier.width(24.dp), contentAlignment = Alignment.CenterStart) {
                Canvas(Modifier.size(14.dp)) { drawCircle(markColor, radius = size.minDimension / 2 - 0.9.dp.toPx(), style = Stroke(1.8.dp.toPx())) }
            }
        } else {
            Text(mark, Modifier.width(24.dp), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = markColor)
        }
        Column(Modifier.weight(1f)) {
            Text(item.title, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = textColor, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val meta = when {
                done -> s.submitted
                item.status == "unknown" && item.kind != "exam" -> s.statusUnknownLong
                else -> s.kind(item.kind)
            }
            Text(meta, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        val (bg, fg) = Palette.pill(urgency, dark)
        Text(
            item.dueAt?.let { Present.formatRemaining(it, now, s) } ?: s.noDate,
            Modifier.background(bg, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 3.dp),
            fontSize = 13.sp, fontWeight = FontWeight.Medium, color = fg, maxLines = 1,
        )
    }
}

@Composable
fun SettingsScreen(ui: UiState, actions: ScreenActions) = Page {
    val token = rememberTextFieldState()
    var keywords by remember(ui.settings.keywords) { mutableStateOf(ui.settings.keywords.joinToString(", ")) }
    val s = ui.text
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Header(s.settings, if (ui.hasToken) s.done else "", if (ui.hasToken) actions::openList else ({}))
        Note(ui.message)
        Section(s.connectHeading) {
            Text(s.connectHelp, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(12.dp))
            Button(onClick = actions::schoolLogin, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Text(if (ui.loginPending) s.schoolLoginReopen else s.schoolLogin, fontSize = 15.sp)
            }
            if (ui.loginPending) {
                Spacer(Modifier.height(8.dp))
                Text(s.loginNoReturnHelp, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(16.dp))
            Text(s.pasteHeading, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
            Text(
                s.pasteHelp,
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedSecureTextField(token, Modifier.fillMaxWidth(), placeholder = { Text(s.pastePlaceholder) })
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { actions.saveToken(token.text.toString()); token.clearText() }, modifier = Modifier.fillMaxWidth()) { Text(s.saveAndRefresh) }
        }
        Section(s.widgetHeading) {
            Text(s.widgetHelp, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            Text(s.widgetStatus(ui.listWidgetCount, ui.nextWidgetCount), fontSize = 13.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { actions.addWidget("list") }, modifier = Modifier.fillMaxWidth()) { Text(s.addListWidget) }
            OutlinedButton(onClick = { actions.addWidget("next") }, modifier = Modifier.fillMaxWidth()) { Text(s.addNextWidget) }
            ui.widgetPinNote?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
            }
            TextButton(onClick = actions::openWidgetGuide, modifier = Modifier.fillMaxWidth()) { Text(s.widgetGuideButton) }
        }
        Section(s.keywordsHeading) {
            Text(s.keywordsHelp, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(keywords, { keywords = it }, Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { actions.saveKeywords(keywords) }, modifier = Modifier.fillMaxWidth()) { Text(s.saveKeywords) }
        }
        Section(s.backgroundHeading) {
            Text(
                s.backgroundHelp,
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = actions::openAppSettings, modifier = Modifier.fillMaxWidth()) { Text(s.openSystemSettings) }
        }
        Section(s.tokenLogHeading) {
            val fmt = { t: Long? -> t?.let { Instant.ofEpochSecond(it).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("M/d HH:mm")) } ?: "—" }
            Text(
                s.tokenLog(fmt(ui.tokenLog.setAt), fmt(ui.tokenLog.lastOkAt), ui.tokenLog.invalidAt?.let(fmt)),
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (ui.showDemo) Section(s.developerHeading) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(s.useDemoData, Modifier.weight(1f), fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
                Switch(ui.settings.demo, actions::setDemo)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
    if (ui.showWidgetGuide) {
        AlertDialog(
            onDismissRequest = actions::dismissWidgetGuide,
            title = { Text(s.widgetGuideTitle) },
            text = {
                Text(
                    s.widgetGuideSteps,
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    fontSize = 14.sp,
                )
            },
            confirmButton = {
                TextButton(onClick = { actions.dismissWidgetGuide(); actions.openAppSettings() }) {
                    Text(s.openSystemSettings)
                }
            },
            dismissButton = {
                TextButton(onClick = actions::dismissWidgetGuide) { Text(s.gotIt) }
            },
        )
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
        Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(8.dp))
                content()
            }
        }
    }
}
