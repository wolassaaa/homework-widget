package app.homeworkwidget.core

/** One due-soon notification to show now. */
data class ReminderAlert(
    val item: Item,
    val thresholdHours: Int,
    val remainingSeconds: Long,
    /** Keys to mark as sent (the hit threshold plus any looser thresholds skipped at the same time). */
    val markKeys: List<String>,
)

/**
 * Pure local deadline reminder logic:
 * - Only pending, non-hidden items with an explicit due date.
 * - Uses the tightest threshold already crossed (e.g. 1h beats 6h beats 24h) to avoid notification bursts.
 * - Deduplicates by "itemId@dueAt@hours", so if a deadline moves the item will remind again.
 */
object Reminders {
    private fun keyFor(itemId: String, dueAt: Long, hours: Int) = "$itemId@$dueAt@$hours"

    fun dueAlerts(items: List<Item>, settings: Settings, sentKeys: Set<String>, now: Long): List<ReminderAlert> {
        if (!settings.remindersEnabled) return emptyList()
        val thresholds = settings.reminderHours.filter { it > 0 }.distinct().sorted() // smallest (most urgent) first
        if (thresholds.isEmpty()) return emptyList()

        val resolved = Present.applySettings(items, settings)
        val alerts = mutableListOf<ReminderAlert>()
        for (item in Present.sortItems(resolved)) {
            if (!Present.isPending(item)) continue
            val dueAt = item.dueAt ?: continue
            val remaining = dueAt - now
            if (remaining <= 0) continue

            val crossed = thresholds.filter { remaining <= it * 3600L }
            if (crossed.isEmpty()) continue
            val tightest = crossed.first()
            val tightestKey = keyFor(item.id, dueAt, tightest)
            if (tightestKey in sentKeys) continue

            val markKeys = crossed.map { keyFor(item.id, dueAt, it) }
            alerts += ReminderAlert(
                item = item,
                thresholdHours = tightest,
                remainingSeconds = remaining,
                markKeys = markKeys,
            )
        }
        return alerts
    }

    /** Drops keys for items whose deadline has passed or that are no longer present. */
    fun pruneSentKeys(sentKeys: Set<String>, now: Long): Set<String> = sentKeys.filterTo(mutableSetOf()) { key ->
        val parts = key.split('@')
        val dueAt = parts.getOrNull(1)?.toLongOrNull() ?: return@filterTo false
        dueAt > now - 3600L
    }
}
