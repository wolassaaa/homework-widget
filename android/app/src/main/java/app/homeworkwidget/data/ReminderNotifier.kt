package app.homeworkwidget.data

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import app.homeworkwidget.R
import app.homeworkwidget.core.Present
import app.homeworkwidget.core.Reminders
import app.homeworkwidget.ui.MainActivity
import app.homeworkwidget.ui.strings

object ReminderNotifier {
    private const val CHANNEL_ID = "deadline_reminders"

    fun hasNotificationPermission(context: Context): Boolean {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!nm.areNotificationsEnabled()) return false
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val s = context.strings()
        val channel = NotificationChannel(
            CHANNEL_ID,
            s.reminderChannelName,
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = s.reminderChannelDesc
            enableVibration(true)
        }
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(channel)
    }

    private fun openAppIntent(context: Context, requestCode: Int): PendingIntent = PendingIntent.getActivity(
        context,
        requestCode,
        Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun show(context: Context, id: Int, title: String, body: String) {
        ensureChannel(context)
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(context, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(context)
        }
        val notification = builder
            .setSmallIcon(R.drawable.ic_ring)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setContentIntent(openAppIntent(context, id))
            .setAutoCancel(true)
            .build()
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        runCatching { nm.notify(id, notification) }
    }

    /** Evaluates the latest stored snapshot and posts local notifications for newly crossed thresholds. */
    fun checkAndNotify(context: Context) {
        if (!hasNotificationPermission(context)) return
        val store = AppGraph.store(context)
        val settings = store.getSettings()
        val snapshot = store.loadSnapshot() ?: return
        val now = AppGraph.now()
        val sent = Reminders.pruneSentKeys(store.loadSentReminders(), now).toMutableSet()
        val alerts = Reminders.dueAlerts(snapshot.items, settings, sent, now)
        if (alerts.isEmpty()) {
            store.saveSentReminders(sent)
            return
        }
        val s = context.strings()
        for (alert in alerts) {
            val dueAt = alert.item.dueAt ?: continue
            val remaining = Present.formatRemaining(dueAt, now, s)
            val title = s.reminderTitle(remaining)
            val body = "${alert.item.course} · ${alert.item.title}"
            show(context, alert.item.id.hashCode(), title, body)
            sent.addAll(alert.markKeys)
        }
        store.saveSentReminders(sent)
    }

    fun sendTest(context: Context): Boolean {
        if (!hasNotificationPermission(context)) return false
        val s = context.strings()
        show(context, 999901, s.testReminderTitle, s.testReminderBody)
        return true
    }
}
