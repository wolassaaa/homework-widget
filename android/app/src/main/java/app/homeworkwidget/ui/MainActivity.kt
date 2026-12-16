package app.homeworkwidget.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings as AndroidSettings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import app.homeworkwidget.BuildConfig
import app.homeworkwidget.core.Links
import app.homeworkwidget.core.MOODLE_SITE
import app.homeworkwidget.core.PendingLogin
import app.homeworkwidget.core.SchoolLoginException
import app.homeworkwidget.core.SchoolLoginFlow
import app.homeworkwidget.core.Settings
import app.homeworkwidget.core.Snapshot
import app.homeworkwidget.core.StoredState
import app.homeworkwidget.core.TokenLog
import app.homeworkwidget.data.AppGraph
import app.homeworkwidget.data.RefreshWorker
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
    /** Fixed when the data is read, so every countdown on the page uses the same moment. */
    val now: Long = 0,
)

class MainActivity : ComponentActivity() {
    private var ui by mutableStateOf(UiState())
    private var screen by mutableStateOf(SCREEN_LIST)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        RefreshWorker.schedule(this)
        reload()
        screen = if (!ui.hasToken || intent?.getStringExtra(EXTRA_SCREEN) == SCREEN_SETTINGS) SCREEN_SETTINGS else SCREEN_LIST
        handleCallback(intent)
        if (ui.hasToken) refresh()
        setContent {
            val dark = isSystemInDarkTheme()
            MaterialTheme(colorScheme = if (dark) darkScheme else lightScheme) {
                when (screen) {
                    SCREEN_SETTINGS -> SettingsScreen(ui, Actions())
                    else -> ListScreen(ui, Actions())
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getStringExtra(EXTRA_SCREEN) == SCREEN_SETTINGS) screen = SCREEN_SETTINGS
        handleCallback(intent)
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
            message = message, showDemo = BuildConfig.DEBUG && AppGraph.demoFixtures(this) != null,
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
                    "token_invalid" -> "令牌失效了，请重新登录"
                    "stale" -> "这次没连上 Moodle，显示的是上次的数据"
                    else -> null
                },
            )
        }
    }

    /** homeworkwidget://token=… from the school login. The URI is checked in memory and never written anywhere. */
    private fun handleCallback(intent: Intent?) {
        val uri = intent?.data?.toString() ?: return
        if (!uri.startsWith(SchoolLoginFlow.SCHEME + "://")) return
        setIntent(Intent(this, MainActivity::class.java))
        val store = AppGraph.store(this)
        val pending = store.loadPendingLogin()
        if (pending == null) {
            reload("这个登录链接已经用过或过期了，请重新点“用学校账号登录”")
            return
        }
        val text = try {
            val token = SchoolLoginFlow(MOODLE_SITE, pending.passport, pending.startedAt).complete(uri, AppGraph.now())
            store.clearPendingLogin()
            store.setToken(token)
            store.logToken("set", AppGraph.now())
            screen = SCREEN_LIST
            null
        } catch (e: SchoolLoginException) {
            when (e.code) {
                "expired_flow" -> { store.clearPendingLogin(); "登录超过 10 分钟了，请重新点“用学校账号登录”" }
                "wrong_flow" -> "这个登录链接不是这台手机发起的，已忽略"
                else -> "学校返回的登录信息看不懂，可以改用手动粘贴令牌"
            }
        }
        reload(text)
        if (text == null) refresh()
    }

    inner class Actions : ScreenActions {
        override fun openSettings() { screen = SCREEN_SETTINGS; reload(null) }
        override fun openList() { screen = SCREEN_LIST; reload(null) }
        override fun refresh() = this@MainActivity.refresh()

        override fun open(url: String) {
            if (Links.isAllowed(url)) startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }

        override fun schoolLogin() {
            val store = AppGraph.store(this@MainActivity)
            val pending = PendingLogin(SchoolLoginFlow.newPassport(), AppGraph.now())
            store.savePendingLogin(pending)
            val flow = SchoolLoginFlow(MOODLE_SITE, pending.passport, pending.startedAt)
            reload("在浏览器里登录学校账号，完成后选“打开作业”")
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(flow.launchUrl)))
        }

        override fun saveToken(token: String) {
            val store = AppGraph.store(this@MainActivity)
            if (token.isBlank()) { reload("令牌是空的"); return }
            store.setToken(token)
            store.logToken("set", AppGraph.now())
            store.clearPendingLogin()
            screen = SCREEN_LIST
            reload("已保存，正在读取…")
            this@MainActivity.refresh()
        }

        override fun saveKeywords(text: String) {
            val words = text.split(',', '，', '\n').map { it.trim() }.filter { it.isNotEmpty() }
            val store = AppGraph.store(this@MainActivity)
            store.saveSettings(store.getSettings().copy(keywords = words.ifEmpty { Settings().keywords }))
            reload("考试关键词已保存，下次刷新生效")
        }

        override fun setDemo(on: Boolean) {
            val store = AppGraph.store(this@MainActivity)
            store.saveSettings(store.getSettings().copy(demo = on))
            if (on && store.getToken() == null) store.setToken("demo")
            reload(null)
            this@MainActivity.refresh()
        }

        override fun openAppSettings() {
            startActivity(Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
    }

    companion object {
        const val EXTRA_SCREEN = "screen"
        const val SCREEN_LIST = "list"
        const val SCREEN_SETTINGS = "settings"

        private val lightScheme = lightColorScheme(
            primary = Palette.Red, onPrimary = Palette.CardLight, background = Palette.BgLight, surface = Palette.CardLight,
            onBackground = Palette.TextLight, onSurface = Palette.TextLight, onSurfaceVariant = Palette.MutedLight,
        )
        private val darkScheme = darkColorScheme(
            primary = Palette.RedOnDark, onPrimary = Palette.BgDark, background = Palette.BgDark, surface = Palette.CardDark,
            onBackground = Palette.TextDark, onSurface = Palette.TextDark, onSurfaceVariant = Palette.MutedDark,
        )
    }
}
