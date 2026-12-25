package app.homeworkwidget.ui

import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.FilterChip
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
import app.homeworkwidget.core.CourseAnnouncement
import app.homeworkwidget.core.CourseGroup
import app.homeworkwidget.core.Item
import app.homeworkwidget.core.ListFilter
import app.homeworkwidget.core.Present
import app.homeworkwidget.core.Strings
import app.homeworkwidget.core.listViewState
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
private fun Page(content: @Composable () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize()) { content() }
    }
}

@Composable
private fun Header(
    title: String,
    action: String,
    onAction: () -> Unit,
    secondaryAction: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
        if (secondaryAction != null && onSecondaryAction != null) {
            TextButton(onClick = onSecondaryAction) { Text(secondaryAction, fontSize = 15.sp) }
        }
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
    var selectedAnnouncement by remember { mutableStateOf<CourseAnnouncement?>(null) }
    var sortByDue by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        Header(
            title = s.appName,
            action = "",
            onAction = {},
        )
        val fetched = ui.snapshot?.fetchedAt?.let {
            s.fetchedAt(Instant.ofEpochSecond(it).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("M/d HH:mm")))
        }
        Note(listOfNotNull(ui.message, fetched).joinToString("  ·  ").ifEmpty { null })
        val viewState = listViewState(ui.snapshot, ui.settings, ui.filter, ui.searchQuery)
        if (ui.hasToken && ui.snapshot != null) {
            OutlinedTextField(
                value = ui.searchQuery,
                onValueChange = actions::setSearch,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                placeholder = { Text(s.searchPlaceholder) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                trailingIcon = {
                    if (ui.searchQuery.isNotEmpty()) {
                        TextButton(onClick = { actions.setSearch("") }) { Text(s.clearSearch, fontSize = 13.sp) }
                    }
                },
            )
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = ui.filter == ListFilter.ALL,
                    onClick = { actions.setFilter(ListFilter.ALL) },
                    label = { Text(s.filterAll(viewState.counts.all)) },
                )
                FilterChip(
                    selected = ui.filter == ListFilter.PENDING,
                    onClick = { actions.setFilter(ListFilter.PENDING) },
                    label = { Text(s.filterPending(viewState.counts.pending)) },
                )
                FilterChip(
                    selected = ui.filter == ListFilter.SUBMITTED,
                    onClick = { actions.setFilter(ListFilter.SUBMITTED) },
                    label = { Text(s.filterSubmitted(viewState.counts.submitted)) },
                )
                FilterChip(
                    selected = ui.filter == ListFilter.HIDDEN,
                    onClick = { actions.setFilter(ListFilter.HIDDEN) },
                    label = { Text(s.filterHidden(viewState.counts.hidden)) },
                )
                FilterChip(
                    selected = sortByDue,
                    onClick = { sortByDue = !sortByDue },
                    label = { Text(if (sortByDue) s.sortByDue else s.sortByCourse) },
                )
            }
        }
        PullToRefreshBox(isRefreshing = ui.refreshing, onRefresh = actions::refresh, modifier = Modifier.weight(1f)) {
            val groups = viewState.groups
            when {
                !ui.hasToken -> Empty(s.notConnected, s.goToSettings, actions::openSettings)
                ui.snapshot == null -> Empty(if (ui.refreshing) s.loading else s.noDataPull, null) {}
                groups.isEmpty() -> Empty(
                    if (ui.searchQuery.isNotBlank() || ui.filter != ListFilter.ALL) s.noMatches else s.nothingSoon,
                    null,
                ) {}
                else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val announcements = ui.snapshot?.announcements.orEmpty()
                    if (announcements.isNotEmpty() && ui.searchQuery.isBlank() && ui.filter != ListFilter.HIDDEN) {
                        item(key = "announcements_card") {
                            AnnouncementsCard(
                                announcements = announcements.take(3),
                                s = s,
                                onSelect = { selectedAnnouncement = it },
                            )
                        }
                    }
                    if (sortByDue) {
                        val flatItems = groups.flatMap { it.items }.sortedWith(
                            compareBy<Item> { it.status == "submitted" || it.status == "hidden" }
                                .thenBy { it.dueAt ?: Long.MAX_VALUE }
                                .thenBy { it.title },
                        )
                        item(key = "flat_due_card") {
                            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    for (item in flatItems) {
                                        ItemRow(item, ui.now, ui.settings.overrides.containsKey(item.id), s, actions)
                                    }
                                }
                            }
                        }
                    } else {
                        items(groups, key = { it.course }) { CourseCard(it, ui.now, ui.settings, s, actions) }
                    }
                }
            }
        }
    }
    ui.selectedItem?.let { item ->
        val rawItem = ui.snapshot?.items?.firstOrNull { it.id == item.id }
        ItemDetailDialog(item, rawItem, ui.now, ui.settings, s, actions)
    }
    selectedAnnouncement?.let { ann ->
        AnnouncementDetailDialog(
            ann = ann,
            s = s,
            onOpenBrowser = {
                selectedAnnouncement = null
                actions.open(ann.url)
            },
            onDismiss = { selectedAnnouncement = null },
        )
    }
}

@Composable
private fun AnnouncementsCard(
    announcements: List<CourseAnnouncement>,
    s: Strings,
    onSelect: (CourseAnnouncement) -> Unit,
) {
    val fmt = remember { DateTimeFormatter.ofPattern("M/d") }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                s.announcementsHeading,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            for (ann in announcements) {
                val dateStr = Instant.ofEpochSecond(ann.postedAt).atZone(ZoneId.systemDefault()).format(fmt)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp))
                        .clickable { onSelect(ann) }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            ann.title,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val meta = listOfNotNull(ann.course.takeIf { it.isNotBlank() }, ann.author, dateStr).joinToString(" · ")
                        Text(meta, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun AnnouncementDetailDialog(
    ann: CourseAnnouncement,
    s: Strings,
    onOpenBrowser: () -> Unit,
    onDismiss: () -> Unit,
) {
    val dateStr = Instant.ofEpochSecond(ann.postedAt).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(ann.title, fontSize = 17.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val meta = listOfNotNull(ann.course.takeIf { it.isNotBlank() }, ann.author, dateStr).joinToString(" · ")
                Text(meta, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(ann.message.ifBlank { ann.title }, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(4.dp))
                Button(onClick = onOpenBrowser, modifier = Modifier.fillMaxWidth()) {
                    Text(s.announcementOpenMoodle)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(s.close) }
        },
    )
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
private fun CourseCard(group: CourseGroup, now: Long, settings: app.homeworkwidget.core.Settings, s: Strings, actions: ScreenActions) {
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
            group.items.forEach { ItemRow(it, now, settings.overrides.containsKey(it.id), s, actions) }
        }
    }
}

@Composable
private fun ItemRow(item: Item, now: Long, isManual: Boolean, s: Strings, actions: ScreenActions) {
    val dark = isSystemInDarkTheme()
    val urgency = Present.urgency(item, now)
    val done = item.status == "submitted"
    val hidden = item.status == "hidden"
    val (mark, markColor) = when {
        done -> "✓" to if (dark) Palette.GreenOnDark else Palette.Green
        hidden -> "—" to MaterialTheme.colorScheme.onSurfaceVariant
        item.status == "unknown" -> "?" to MaterialTheme.colorScheme.onSurfaceVariant
        item.kind == "exam" -> "○" to if (dark) Palette.PurpleOnDark else Palette.Purple
        else -> "○" to MaterialTheme.colorScheme.primary
    }
    val textColor = if (done || hidden) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.fillMaxWidth().clickable { actions.selectItem(item) }.padding(horizontal = 16.dp, vertical = 8.dp),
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
            val baseMeta = when {
                hidden -> s.hiddenLabel
                done -> s.submitted
                item.status == "unknown" && item.kind != "exam" -> s.statusUnknownLong
                else -> s.kind(item.kind)
            }
            val weightText = Present.formatWeight(item.weightPercent)
            val meta = listOfNotNull(baseMeta, weightText, if (isManual) s.manualTag else null).joinToString(" · ")
            Text(meta, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        val (bg, fg) = Palette.pill(if (hidden) "done" else urgency, dark)
        Text(
            item.dueAt?.let { Present.formatRemaining(it, now, s) } ?: s.noDate,
            Modifier.background(bg, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 3.dp),
            fontSize = 13.sp, fontWeight = FontWeight.Medium, color = fg, maxLines = 1,
        )
    }
}

@Composable
private fun ItemDetailDialog(
    item: Item,
    rawItem: Item?,
    now: Long,
    settings: app.homeworkwidget.core.Settings,
    s: Strings,
    actions: ScreenActions,
) {
    val isManual = settings.overrides.containsKey(item.id)
    val statusText = when (item.status) {
        "submitted" -> s.submitted
        "hidden" -> s.hiddenLabel
        "not_submitted" -> s.statusNotSubmitted
        else -> s.statusUnknown
    }
    val rawStatusText = when (rawItem?.status ?: item.status) {
        "submitted" -> s.submitted
        "not_submitted" -> s.statusNotSubmitted
        else -> s.statusUnknown
    }
    val dueText = item.dueAt?.let { due ->
        val dt = Instant.ofEpochSecond(due).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
        "$dt (${Present.formatRemaining(due, now, s)})"
    } ?: s.detailDueTbd

    AlertDialog(
        onDismissRequest = actions::dismissItem,
        title = { Text(item.title, fontSize = 18.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("${s.detailCourse}: ${item.course}  ${item.courseName}".trim(), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("${s.detailType}: ${s.kind(item.kind)} (${item.modname})", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Present.formatWeight(item.weightPercent)?.let { w ->
                    Text("${s.detailWeight}: $w", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
                }
                item.gradeCategory?.takeIf { it.isNotBlank() }?.let { cat ->
                    Text("${s.detailCategory}: $cat", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("${s.detailDue}: $dueText", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    "${s.detailStatus}: $statusText" + if (isManual) " · ${s.manualTag}" else "",
                    fontSize = 13.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface,
                )
                if (isManual || item.status == "hidden") {
                    Text("${s.detailMoodleStatus}: $rawStatusText", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(4.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (item.status != "submitted") {
                        OutlinedButton(onClick = { actions.setItemOverride(item.id, "submitted") }, modifier = Modifier.weight(1f)) {
                            Text(s.markSubmitted, maxLines = 1)
                        }
                    }
                    if (item.status != "not_submitted") {
                        OutlinedButton(onClick = { actions.setItemOverride(item.id, "not_submitted") }, modifier = Modifier.weight(1f)) {
                            Text(s.markNotSubmitted, maxLines = 1)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (item.status != "hidden") {
                        OutlinedButton(onClick = { actions.setItemOverride(item.id, "hidden") }, modifier = Modifier.weight(1f)) {
                            Text(s.hideItem, maxLines = 1)
                        }
                    }
                    if (isManual) {
                        OutlinedButton(onClick = { actions.setItemOverride(item.id, null) }, modifier = Modifier.weight(1f)) {
                            Text(s.restoreAuto, maxLines = 1)
                        }
                    }
                }
                Button(
                    onClick = {
                        actions.dismissItem()
                        actions.open(item.url)
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(s.openInBrowser)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = actions::dismissItem) { Text(s.close) }
        },
    )
}

@Composable
fun SettingsScreen(ui: UiState, actions: ScreenActions) = Page {
    val token = rememberTextFieldState()
    var keywords by remember(ui.settings.keywords) { mutableStateOf(ui.settings.keywords.joinToString(", ")) }
    val s = ui.text
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Header(s.settings, "", {})
        Note(ui.message)
        Section(s.languageHeading) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    "system" to s.langSystem,
                    "zh-Hans" to s.langZhHans,
                    "zh-Hant" to s.langZhHant,
                    "en" to s.langEn,
                ).forEach { (code, label) ->
                    FilterChip(
                        selected = ui.settings.language == code,
                        onClick = { actions.setLanguage(code) },
                        label = { Text(label) },
                    )
                }
            }
        }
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
        if (ui.hasToken) Section(s.permHeading) {
            Text(s.permHelp, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = actions::inspectPermissions,
                enabled = !ui.checkingPermissions,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (ui.checkingPermissions) s.permChecking else s.permCheckButton)
            }
            ui.permissionError?.let { err ->
                Spacer(Modifier.height(6.dp))
                Text(err, fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
            }
        }
        Section(s.lateFilterHeading) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(s.hideLateLabel, Modifier.weight(1f), fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
                Switch(ui.settings.hideLateSubmissions, actions::setHideLateSubmissions)
            }
            Spacer(Modifier.height(4.dp))
            Text(s.hideLateHelp, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Section(s.gradesPrivacyHeading) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(s.showGradesLabel, Modifier.weight(1f), fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
                Switch(ui.settings.showGrades, actions::setShowGrades)
            }
            Spacer(Modifier.height(4.dp))
            Text(s.showGradesHelp, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Section(s.keywordsHeading) {
            Text(s.keywordsHelp, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(keywords, { keywords = it }, Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { actions.saveKeywords(keywords) }, modifier = Modifier.fillMaxWidth()) { Text(s.saveKeywords) }
        }
        Section(s.remindersHeading) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(s.remindersToggle, Modifier.weight(1f), fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
                Switch(ui.settings.remindersEnabled, actions::setRemindersEnabled)
            }
            Spacer(Modifier.height(4.dp))
            Text(s.remindersHelp, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            Text(
                if (ui.notificationsAllowed) s.notificationPermissionOk else s.notificationPermissionMissing,
                fontSize = 13.sp,
                color = if (ui.notificationsAllowed) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
            )
            if (!ui.notificationsAllowed) {
                Spacer(Modifier.height(6.dp))
                OutlinedButton(onClick = actions::requestNotificationPermission, modifier = Modifier.fillMaxWidth()) {
                    Text(s.allowNotifications)
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                if (ui.ignoringBatteryOptimizations) s.batteryOk else s.batteryMissing,
                fontSize = 13.sp,
                color = if (ui.ignoringBatteryOptimizations) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
            )
            if (!ui.ignoringBatteryOptimizations) {
                Spacer(Modifier.height(6.dp))
                OutlinedButton(onClick = actions::requestIgnoreBatteryOptimizations, modifier = Modifier.fillMaxWidth()) {
                    Text(s.allowBattery)
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = actions::sendTestReminder, modifier = Modifier.fillMaxWidth()) {
                Text(s.testReminderButton)
            }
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
    ui.permissionReport?.let { report ->
        AlertDialog(
            onDismissRequest = actions::dismissPermissions,
            title = { Text("${s.permHeading} (${report.siteName})", fontSize = 17.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        s.permSummaryLine(report.totalFunctions, report.readOnlyTotal),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    for (group in report.groups) {
                        if (group.readOnlyFunctions.isEmpty()) continue
                        Text(
                            "${s.permGroupName(group.id)} (${group.readOnlyFunctions.size})",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        for (fn in group.readOnlyFunctions) {
                            val used = fn in group.usedByApp
                            Text(
                                (if (used) "● " else "○ ") + fn,
                                fontSize = 11.sp,
                                color = if (used) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = actions::copyPermissionsSummary) { Text(s.permCopyButton) }
            },
            dismissButton = {
                TextButton(onClick = actions::dismissPermissions) { Text(s.close) }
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
