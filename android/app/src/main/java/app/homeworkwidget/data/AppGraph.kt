package app.homeworkwidget.data

import android.content.Context
import android.os.SystemClock
import app.homeworkwidget.BuildConfig
import app.homeworkwidget.core.Collector
import app.homeworkwidget.core.FixtureCaller
import app.homeworkwidget.core.HttpPost
import app.homeworkwidget.core.MOODLE_SITE
import app.homeworkwidget.core.MoodleCaller
import app.homeworkwidget.core.MoodleClient
import app.homeworkwidget.core.MoodlePermissions
import app.homeworkwidget.core.PermissionReport
import app.homeworkwidget.core.RefreshResult
import app.homeworkwidget.core.Refresher
import app.homeworkwidget.core.Store
import app.homeworkwidget.widget.HomeworkWidgets
import kotlinx.coroutines.delay
import java.io.File

/** One store and one refresher per process, shared by the app, the widgets and the background job. */
object AppGraph {
    @Volatile private var store: Store? = null
    @Volatile private var refresher: Refresher? = null

    fun now(): Long = System.currentTimeMillis() / 1000

    fun store(context: Context): Store = store ?: synchronized(this) {
        store ?: Store(File(context.applicationContext.filesDir, "data"), KeystoreCipher()).also { store = it }
    }

    /** Debug builds only: the shared test fixtures stand in for Moodle. Release builds carry no fixtures. */
    fun demoFixtures(context: Context): String? =
        if (!BuildConfig.DEBUG) null else runCatching { context.assets.open("fixtures.json").bufferedReader().use { it.readText() } }.getOrNull()

    private fun refresher(context: Context): Refresher = refresher ?: synchronized(this) {
        refresher ?: run {
            val app = context.applicationContext
            val s = store(app)
            Refresher(s, { token ->
                val settings = s.getSettings()
                val fixtures = if (settings.demo) demoFixtures(app) else null
                val caller: MoodleCaller = fixtures?.let { FixtureCaller(it, now()) }
                    ?: MoodleClient(MOODLE_SITE, token, HttpPost::post, { delay(it) }, { SystemClock.elapsedRealtime() })
                Collector.collect(caller, MOODLE_SITE, now(), settings.keywords)
            }, ::now).also { refresher = it }
        }
    }

    suspend fun refresh(context: Context): RefreshResult {
        val result = refresher(context).refresh()
        val app = context.applicationContext
        HomeworkWidgets.updateAll(app)
        ReminderNotifier.checkAndNotify(app)
        return result
    }

    /** Read-only probe of core_webservice_get_site_info to inspect which functions this Moodle key can call. */
    suspend fun inspectPermissions(context: Context): Result<PermissionReport> = runCatching {
        val app = context.applicationContext
        val s = store(app)
        val token = s.getToken() ?: error("no_token")
        val settings = s.getSettings()
        val fixtures = if (settings.demo) demoFixtures(app) else null
        val caller: MoodleCaller = fixtures?.let { FixtureCaller(it, now()) }
            ?: MoodleClient(MOODLE_SITE, token, HttpPost::post, { delay(it) }, { SystemClock.elapsedRealtime() })
        val siteInfo = caller.call("core_webservice_get_site_info")
        MoodlePermissions.parse(siteInfo)
    }
}
