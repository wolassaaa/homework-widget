package app.homeworkwidget.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings as AndroidSettings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import app.homeworkwidget.BuildConfig
import app.homeworkwidget.R
import app.homeworkwidget.core.Strings
import app.homeworkwidget.core.Item
import app.homeworkwidget.core.Links
import app.homeworkwidget.core.ListFilter
import app.homeworkwidget.core.MOODLE_SITE
import app.homeworkwidget.core.LoginResult
import app.homeworkwidget.core.PermissionReport
import app.homeworkwidget.core.SchoolLoginFlow
import app.homeworkwidget.core.SchoolLoginSession
import app.homeworkwidget.core.Settings
import app.homeworkwidget.core.Snapshot
import app.homeworkwidget.core.StoredState
import app.homeworkwidget.core.TokenLog
import app.homeworkwidget.data.AppGraph
import app.homeworkwidget.data.RefreshWorker
import app.homeworkwidget.data.ReminderNotifier
import app.homeworkwidget.widget.ExamsWidgetReceiver
import app.homeworkwidget.widget.GradeTrendWidgetReceiver
import app.homeworkwidget.widget.HomeworkWidgetReceiver
import app.homeworkwidget.widget.HomeworkWidgets
import app.homeworkwidget.widget.LargeListWidgetReceiver
import app.homeworkwidget.widget.MiniCountdownWidgetReceiver
import app.homeworkwidget.widget.NextDueWidgetReceiver
import app.homeworkwidget.widget.SplitCountdownWidgetReceiver
import app.homeworkwidget.widget.StripWidgetReceiver
import app.homeworkwidget.widget.WeekTimelineWidgetReceiver
import app.homeworkwidget.widget.WidgetPinnedReceiver
import kotlinx.coroutines.launch

/** What the two pages draw. Rebuilt from the store after every change. */
data class UiState(
    val hasToken: Boolean = false,
    val state: StoredState = StoredState("no_token", null),
    val snapshot: Snapshot? = null,
    val settings: Settings = Settings(),
    val tokenLog: TokenLog = TokenLog(),
    val refreshing: Boolean = false,
    val loginPending: Boolean = false,
    val message: String? = null,
    val showDemo: Boolean = false,
    val listWidgetCount: Int = 0,
    val nextWidgetCount: Int = 0,
    val totalWidgetCount: Int = 0,
    val widgetPinNote: String? = null,
    val showWidgetGuide: Boolean = false,
    val searchQuery: String = "",
    val filter: ListFilter = ListFilter.ALL,
    val selectedItem: Item? = null,
    val notificationsAllowed: Boolean = false,
    val ignoringBatteryOptimizations: Boolean = false,
    val checkingPermissions: Boolean = false,
    val permissionReport: PermissionReport? = null,
    val permissionError: String? = null,
    /** Fixed when the data is read, so every countdown on the page uses the same moment. */
    val now: Long = 0,
    /** Words in the phone's language. */
    val text: Strings = Strings.CHINESE,
)

class MainActivity : ComponentActivity() {
    private var ui by mutableStateOf(UiState())
    private var screen by mutableStateOf(SCREEN_LIST)

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        reload()
        if (granted) ReminderNotifier.checkAndNotify(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Dark status-bar icons on the light theme, light ones on the dark theme (Android 15+ draws edge to edge).
        enableEdgeToEdge()
        RefreshWorker.schedule(this)
        reload()
        screen = when {
            !ui.hasToken -> SCREEN_SETTINGS
            intent?.getStringExtra(EXTRA_SCREEN) == SCREEN_SETTINGS -> SCREEN_SETTINGS
            intent?.getStringExtra(EXTRA_SCREEN) == SCREEN_ANALYTICS -> if (ui.settings.showGrades) SCREEN_ANALYTICS else SCREEN_SETTINGS
            else -> SCREEN_LIST
        }
        handleWidgetItemIntent(intent)
        handleCallback(intent)
        if (ui.hasToken) refresh()
        setContent {
            val dark = isSystemInDarkTheme()
            val s = ui.text
            MaterialTheme(colorScheme = if (dark) darkScheme else lightScheme) {
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    bottomBar = {
                        NavigationBar {
                            NavigationBarItem(
                                selected = screen == SCREEN_LIST,
                                onClick = { screen = SCREEN_LIST; reload(null) },
                                icon = { Icon(painterResource(R.drawable.ic_nav_tasks), contentDescription = s.navTasks) },
                                label = { Text(s.navTasks) },
                            )
                            if (ui.hasToken && ui.settings.showGrades) {
                                NavigationBarItem(
                                    selected = screen == SCREEN_ANALYTICS,
                                    onClick = { screen = SCREEN_ANALYTICS; reload(null) },
                                    icon = { Icon(painterResource(R.drawable.ic_nav_grades), contentDescription = s.navGrades) },
                                    label = { Text(s.navGrades) },
                                )
                            }
                            NavigationBarItem(
                                selected = screen == SCREEN_WIDGETS,
                                onClick = { screen = SCREEN_WIDGETS; reload(null) },
                                icon = { Icon(painterResource(R.drawable.ic_nav_widgets), contentDescription = s.navWidgets) },
                                label = { Text(s.navWidgets) },
                            )
                            NavigationBarItem(
                                selected = screen == SCREEN_SETTINGS,
                                onClick = { screen = SCREEN_SETTINGS; reload(null) },
                                icon = { Icon(painterResource(R.drawable.ic_nav_settings), contentDescription = s.navSettings) },
                                label = { Text(s.navSettings) },
                            )
                        }
                    },
                ) { innerPadding ->
                    Box(Modifier.padding(innerPadding)) {
                        when (screen) {
                            SCREEN_SETTINGS -> SettingsScreen(ui, Actions())
                            SCREEN_ANALYTICS -> AnalyticsScreen(ui, Actions())
                            SCREEN_WIDGETS -> WidgetsGalleryScreen(ui, Actions())
                            else -> ListScreen(ui, Actions())
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        when (intent.getStringExtra(EXTRA_SCREEN)) {
            SCREEN_SETTINGS -> screen = SCREEN_SETTINGS
            SCREEN_ANALYTICS -> screen = if (ui.hasToken && ui.settings.showGrades) SCREEN_ANALYTICS else SCREEN_SETTINGS
            else -> handleWidgetItemIntent(intent)
        }
        handleCallback(intent)
    }

    private fun handleWidgetItemIntent(intent: Intent?) {
        val itemId = intent?.getStringExtra(EXTRA_ITEM_ID)?.takeIf { it.isNotBlank() } ?: return
        if (!ui.hasToken) return
        screen = SCREEN_LIST
        val resolved = app.homeworkwidget.core.Present.applySettings(ui.snapshot?.items.orEmpty(), ui.settings)
        val matched = resolved.firstOrNull { it.id == itemId }
        if (matched != null) ui = ui.copy(selectedItem = matched)
    }

    override fun onResume() {
        super.onResume()
        reload()
    }

    private fun reload(message: String? = ui.message) {
        val store = AppGraph.store(this)
        ui = ui.copy(
            hasToken = store.getToken() != null, state = store.loadState(), snapshot = store.loadSnapshot(),
            settings = store.getSettings(), tokenLog = store.tokenLog(), loginPending = store.loadPendingLogin() != null,
            message = message, text = strings(), showDemo = BuildConfig.DEBUG && AppGraph.demoFixtures(this) != null,
            listWidgetCount = HomeworkWidgets.placedCount(this, "list"),
            nextWidgetCount = HomeworkWidgets.placedCount(this, "next"),
            totalWidgetCount = HomeworkWidgets.totalPlacedCount(this),
            notificationsAllowed = ReminderNotifier.hasNotificationPermission(this),
            ignoringBatteryOptimizations = run {
                val pm = getSystemService(POWER_SERVICE) as PowerManager
                Build.VERSION.SDK_INT < Build.VERSION_CODES.M || pm.isIgnoringBatteryOptimizations(packageName)
            },
            now = AppGraph.now(),
        )
    }

    private fun refresh() {
        if (ui.refreshing) return
        ui = ui.copy(refreshing = true)
        lifecycleScope.launch {
            val result = AppGraph.refresh(this@MainActivity)
            ui = ui.copy(refreshing = false)
            reload(
                when (result.state) {
                    "token_invalid" -> strings().tokenInvalidMessage
                    "stale" -> strings().staleMessage
                    else -> null
                },
            )
        }
    }

    /** homeworkwidget://token=… from the school login. The URI is checked in memory and never written anywhere. */
    private fun handleCallback(intent: Intent?) {
        val uri = intent?.data?.toString() ?: return
        if (!uri.startsWith(SchoolLoginFlow.SCHEME + "://")) return
        // Reopened from Recents: Android hands back the old callback, which was already used.
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        setIntent(Intent(this, MainActivity::class.java))
        val text = when (SchoolLoginSession.finish(AppGraph.store(this), MOODLE_SITE, uri, AppGraph.now())) {
            LoginResult.Ok -> { screen = SCREEN_LIST; null }
            LoginResult.NoPendingLogin -> strings().loginUsed
            LoginResult.Expired -> strings().loginExpired
            LoginResult.WrongFlow -> strings().loginWrongFlow
            LoginResult.Invalid -> strings().loginInvalid
        }
        reload(text)
        if (text == null) refresh()
    }

    inner class Actions : ScreenActions {
        override fun openSettings() { screen = SCREEN_SETTINGS; reload(null) }
        override fun openList() { screen = SCREEN_LIST; reload(null) }
        override fun openAnalytics() { screen = SCREEN_ANALYTICS; reload(null) }
        override fun openWidgets() { screen = SCREEN_WIDGETS; reload(null) }
        override fun refresh() = this@MainActivity.refresh()

        override fun open(url: String) {
            if (Links.isAllowed(url)) startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }

        override fun schoolLogin() {
            val flow = SchoolLoginSession.start(AppGraph.store(this@MainActivity), MOODLE_SITE, AppGraph.now())
            reload(strings().loginStarted)
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(flow.launchUrl)))
        }

        override fun saveToken(token: String) {
            if (token.isBlank()) { reload(strings().tokenEmpty); return }
            SchoolLoginSession.savePasted(AppGraph.store(this@MainActivity), token, AppGraph.now())
            screen = SCREEN_LIST
            reload(strings().savedLoading)
            this@MainActivity.refresh()
        }

        override fun saveKeywords(text: String) {
            val words = text.split(',', '，', '\n').map { it.trim() }.filter { it.isNotEmpty() }
            val store = AppGraph.store(this@MainActivity)
            store.saveSettings(store.getSettings().copy(keywords = words.ifEmpty { Settings().keywords }))
            reload(strings().keywordsSaved)
        }

        override fun setDemo(on: Boolean) {
            val store = AppGraph.store(this@MainActivity)
            store.saveSettings(store.getSettings().copy(demo = on))
            if (on && store.getToken() == null) store.setToken("demo")
            reload(null)
            this@MainActivity.refresh()
        }

        override fun addWidget(kind: String) {
            val manager = AppWidgetManager.getInstance(this@MainActivity)
            val (receiver, reqCode) = when (kind) {
                "next" -> NextDueWidgetReceiver::class.java to 2
                "strip" -> StripWidgetReceiver::class.java to 3
                "large" -> LargeListWidgetReceiver::class.java to 4
                "exams" -> ExamsWidgetReceiver::class.java to 5
                "mini" -> MiniCountdownWidgetReceiver::class.java to 6
                "split" -> SplitCountdownWidgetReceiver::class.java to 7
                "timeline" -> WeekTimelineWidgetReceiver::class.java to 8
                "grade_trend" -> GradeTrendWidgetReceiver::class.java to 9
                else -> HomeworkWidgetReceiver::class.java to 1
            }
            val callback = PendingIntent.getBroadcast(
                this@MainActivity, reqCode,
                Intent(this@MainActivity, WidgetPinnedReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val placed = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && manager.isRequestPinAppWidgetSupported &&
                runCatching { manager.requestPinAppWidget(ComponentName(this@MainActivity, receiver), null, callback) }.getOrDefault(false)
            ui = if (!placed) {
                ui.copy(widgetPinNote = strings().pinUnsupported, showWidgetGuide = true)
            } else {
                ui.copy(widgetPinNote = strings().pinRequested)
            }
        }

        override fun setLanguage(language: String) {
            val store = AppGraph.store(this@MainActivity)
            store.saveSettings(store.getSettings().copy(language = language))
            reload(null)
            lifecycleScope.launch { HomeworkWidgets.updateAll(this@MainActivity) }
        }

        override fun setGpaScale(scale: String) {
            val store = AppGraph.store(this@MainActivity)
            store.saveSettings(store.getSettings().copy(gpaScale = scale))
            reload(null)
            lifecycleScope.launch { HomeworkWidgets.updateAll(this@MainActivity) }
        }

        override fun setShowGrades(on: Boolean) {
            val store = AppGraph.store(this@MainActivity)
            store.saveSettings(store.getSettings().copy(showGrades = on))
            if (!on && screen == SCREEN_ANALYTICS) screen = SCREEN_LIST
            reload(null)
            lifecycleScope.launch { HomeworkWidgets.updateAll(this@MainActivity) }
        }

        override fun toggleHideGradeCourse(course: String) {
            val store = AppGraph.store(this@MainActivity)
            val current = store.getSettings()
            val updated = current.hiddenGradeCourses.toMutableList().apply {
                if (contains(course)) remove(course) else add(course)
            }
            store.saveSettings(current.copy(hiddenGradeCourses = updated))
            reload(null)
            lifecycleScope.launch { HomeworkWidgets.updateAll(this@MainActivity) }
        }

        override fun inspectPermissions() {
            if (ui.checkingPermissions) return
            ui = ui.copy(checkingPermissions = true, permissionError = null)
            lifecycleScope.launch {
                val res = AppGraph.inspectPermissions(this@MainActivity)
                ui = res.fold(
                    onSuccess = { ui.copy(checkingPermissions = false, permissionReport = it, permissionError = null) },
                    onFailure = { ui.copy(checkingPermissions = false, permissionError = it.message ?: "Failed") },
                )
            }
        }

        override fun dismissPermissions() {
            ui = ui.copy(permissionReport = null)
        }

        override fun copyPermissionsSummary() {
            val report = ui.permissionReport ?: return
            val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("Moodle Permissions", report.toSummaryText()))
            Toast.makeText(this@MainActivity, strings().permCopiedToast, Toast.LENGTH_SHORT).show()
        }

        override fun openWidgetGuide() { ui = ui.copy(showWidgetGuide = true) }
        override fun dismissWidgetGuide() { ui = ui.copy(showWidgetGuide = false) }
        override fun setSearch(query: String) { ui = ui.copy(searchQuery = query) }
        override fun setFilter(filter: ListFilter) { ui = ui.copy(filter = filter) }
        override fun selectItem(item: Item) { ui = ui.copy(selectedItem = item) }
        override fun dismissItem() { ui = ui.copy(selectedItem = null) }

        override fun setItemOverride(itemId: String, status: String?) {
            val store = AppGraph.store(this@MainActivity)
            val current = store.getSettings()
            val updated = current.overrides.toMutableMap().apply {
                if (status == null) remove(itemId) else put(itemId, status)
            }
            store.saveSettings(current.copy(overrides = updated))
            reload(null)
            ui = ui.copy(selectedItem = null)
            lifecycleScope.launch { HomeworkWidgets.updateAll(this@MainActivity) }
        }

        override fun setHideLateSubmissions(on: Boolean) {
            val store = AppGraph.store(this@MainActivity)
            store.saveSettings(store.getSettings().copy(hideLateSubmissions = on))
            reload(null)
            lifecycleScope.launch { HomeworkWidgets.updateAll(this@MainActivity) }
        }

        override fun setRemindersEnabled(on: Boolean) {
            val store = AppGraph.store(this@MainActivity)
            store.saveSettings(store.getSettings().copy(remindersEnabled = on))
            reload(null)
            if (on) {
                RefreshWorker.schedule(this@MainActivity)
                if (!ReminderNotifier.hasNotificationPermission(this@MainActivity)) requestNotificationPermission()
                else ReminderNotifier.checkAndNotify(this@MainActivity)
            }
        }

        override fun requestNotificationPermission() {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                val intent = Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                    putExtra(AndroidSettings.EXTRA_APP_PACKAGE, packageName)
                }
                runCatching { startActivity(intent) }.onFailure { openAppSettings() }
            }
        }

        @SuppressLint("BatteryLife")
        override fun requestIgnoreBatteryOptimizations() {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val intent = Intent(AndroidSettings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:$packageName")
                }
                runCatching { startActivity(intent) }.onFailure { openAppSettings() }
            } else {
                openAppSettings()
            }
        }

        override fun sendTestReminder() {
            if (ReminderNotifier.sendTest(this@MainActivity)) {
                Toast.makeText(this@MainActivity, strings().testReminderSent, Toast.LENGTH_SHORT).show()
            } else {
                requestNotificationPermission()
            }
        }

        override fun openAppSettings() {
            startActivity(Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
    }

    companion object {
        const val EXTRA_SCREEN = "screen"
        const val EXTRA_ITEM_ID = "item_id"
        const val SCREEN_LIST = "list"
        const val SCREEN_ANALYTICS = "analytics"
        const val SCREEN_WIDGETS = "widgets"
        const val SCREEN_SETTINGS = "settings"

        private val lightScheme = lightColorScheme(
            primary = Palette.Primary, onPrimary = Color.White,
            primaryContainer = Color(0xFFD3E3FD), onPrimaryContainer = Color(0xFF041E49),
            background = Palette.BgLight, surface = Palette.CardLight,
            surfaceVariant = Palette.TileLight,
            onBackground = Palette.TextLight, onSurface = Palette.TextLight, onSurfaceVariant = Palette.MutedLight,
        )
        private val darkScheme = darkColorScheme(
            primary = Palette.PrimaryOnDark, onPrimary = Color(0xFF062E6F),
            primaryContainer = Color(0xFF1D2C44), onPrimaryContainer = Color(0xFFD3E3FD),
            background = Palette.BgDark, surface = Palette.CardDark,
            surfaceVariant = Palette.TileDark,
            onBackground = Palette.TextDark, onSurface = Palette.TextDark, onSurfaceVariant = Palette.MutedDark,
        )
    }
}
