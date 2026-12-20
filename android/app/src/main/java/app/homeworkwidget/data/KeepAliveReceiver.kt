package app.homeworkwidget.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Re-arms periodic WorkManager jobs and fallback idle alarms after reboot, app upgrade,
 * clock changes, or our own keep-alive ping.
 */
class KeepAliveReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        RefreshWorker.schedule(context)
        ReminderNotifier.checkAndNotify(context)
        if (intent.action == ACTION_KEEP_ALIVE_PING || intent.action == Intent.ACTION_BOOT_COMPLETED) {
            RefreshWorker.runNow(context)
        }
    }

    companion object {
        const val ACTION_KEEP_ALIVE_PING = "app.homeworkwidget.action.KEEP_ALIVE_PING"
    }
}
