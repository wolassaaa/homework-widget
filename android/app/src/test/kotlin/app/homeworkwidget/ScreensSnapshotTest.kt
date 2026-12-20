package app.homeworkwidget

import app.homeworkwidget.core.Strings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import app.homeworkwidget.core.Collector
import app.homeworkwidget.core.FixtureCaller
import app.homeworkwidget.core.Item
import app.homeworkwidget.core.ListFilter
import app.homeworkwidget.core.MOODLE_SITE
import app.homeworkwidget.core.Settings
import app.homeworkwidget.core.Snapshot
import app.homeworkwidget.core.StoredState
import app.homeworkwidget.core.TokenLog
import app.homeworkwidget.ui.ListScreen
import app.homeworkwidget.ui.Palette
import app.homeworkwidget.ui.ScreenActions
import app.homeworkwidget.ui.SettingsScreen
import app.homeworkwidget.ui.UiState
import com.android.resources.NightMode
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import java.io.File

object NoActions : ScreenActions {
    override fun openSettings() {}
    override fun openList() {}
    override fun refresh() {}
    override fun open(url: String) {}
    override fun schoolLogin() {}
    override fun saveToken(token: String) {}
    override fun saveKeywords(text: String) {}
    override fun setDemo(on: Boolean) {}
    override fun openAppSettings() {}
    override fun addWidget(kind: String) {}
    override fun openWidgetGuide() {}
    override fun dismissWidgetGuide() {}
    override fun setSearch(query: String) {}
    override fun setFilter(filter: ListFilter) {}
    override fun selectItem(item: Item) {}
    override fun dismissItem() {}
    override fun setItemOverride(itemId: String, status: String?) {}
    override fun setHideLateSubmissions(on: Boolean) {}
    override fun setRemindersEnabled(on: Boolean) {}
    override fun requestNotificationPermission() {}
    override fun requestIgnoreBatteryOptimizations() {}
    override fun sendTestReminder() {}
}

/** Fixed moment (2025-12-16 16:00 HKT) so recorded screenshots can be verified on any later run. */
const val SHOT_NOW = 1765872000L

fun demoSnapshot(now: Long = SHOT_NOW): Snapshot {
    val json = File("src/debug/assets/fixtures.json").readText()
    return runBlocking { Collector.collect(FixtureCaller(json, now), MOODLE_SITE, now, Settings().keywords) }
}

@Composable
fun Themed(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    MaterialTheme(
        colorScheme = if (dark) darkColorScheme(primary = Palette.RedOnDark, background = Palette.BgDark, surface = Palette.CardDark, onSurface = Palette.TextDark, onBackground = Palette.TextDark, onSurfaceVariant = Palette.MutedDark)
        else lightColorScheme(primary = Palette.Red, background = Palette.BgLight, surface = Palette.CardLight, onSurface = Palette.TextLight, onBackground = Palette.TextLight, onSurfaceVariant = Palette.MutedLight),
        content = content,
    )
}

private val withData = UiState(now = SHOT_NOW, hasToken = true, state = StoredState("ok", null), snapshot = demoSnapshot(), tokenLog = TokenLog(1765872000, 1765900000, null))

class ScreensLightTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5, theme = "android:Theme.Material.Light.NoActionBar")

    @Test fun list() = paparazzi.snapshot { Themed { ListScreen(withData, NoActions) } }
    @Test fun listNoToken() = paparazzi.snapshot { Themed { ListScreen(UiState(), NoActions) } }
    @Test fun settings() = paparazzi.snapshot { Themed { SettingsScreen(withData.copy(message = "已保存，正在读取…"), NoActions) } }
    @Test fun settingsLoginPending() = paparazzi.snapshot { Themed { SettingsScreen(withData.copy(loginPending = true, message = "在浏览器里登录学校账号，完成后选“打开作业”"), NoActions) } }
}

private val en = Strings.ENGLISH

/** The app on a phone set to English. */
class ScreensEnglishTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5, theme = "android:Theme.Material.Light.NoActionBar")

    @Test fun list() = paparazzi.snapshot { Themed { ListScreen(withData.copy(text = en), NoActions) } }
    @Test fun listNoToken() = paparazzi.snapshot { Themed { ListScreen(UiState(text = en), NoActions) } }
    @Test fun settings() = paparazzi.snapshot { Themed { SettingsScreen(withData.copy(text = en, message = en.savedLoading), NoActions) } }
}

class ScreensDarkTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(nightMode = NightMode.NIGHT), theme = "android:Theme.Material.NoActionBar")

    @Test fun list() = paparazzi.snapshot { Themed { ListScreen(withData, NoActions) } }
}
