package app.homeworkwidget.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RemindersTest {
    private val settings = Settings(remindersEnabled = true, reminderHours = listOf(24, 6, 1), hideLateSubmissions = true)

    private fun item(id: String, dueAt: Long?, status: String = "not_submitted", title: String = "HW 1") =
        Item(id, "assign", "assignment", title, "COMP3015", "Database", dueAt, status, "$SITE/mod/assign/view.php?id=1")

    @Test fun remindsOnlyPendingDatedVisibleItems() {
        val items = listOf(
            item("due_soon", NOW + 5 * H),
            item("due_later", NOW + 40 * H),
            item("submitted", NOW + 2 * H, status = "submitted"),
            item("no_due", null),
            item("late", NOW + 2 * H, title = "Lab 1 Late Submission"),
            item("hidden_manual", NOW + 2 * H),
        )
        val s = settings.copy(overrides = mapOf("hidden_manual" to "hidden"))
        val alerts = Reminders.dueAlerts(items, s, emptySet(), NOW)
        assertEquals(listOf("due_soon"), alerts.map { it.item.id })
        assertEquals(6, alerts.single().thresholdHours)
    }

    @Test fun picksTightestThresholdAndSkipsAlreadySent() {
        val hw = item("a", NOW + 30 * 60) // inside 1h, 6h, 24h
        val first = Reminders.dueAlerts(listOf(hw), settings, emptySet(), NOW)
        assertEquals(1, first.size)
        assertEquals(1, first.single().thresholdHours)
        assertEquals(3, first.single().markKeys.size)

        val second = Reminders.dueAlerts(listOf(hw), settings, first.single().markKeys.toSet(), NOW)
        assertTrue(second.isEmpty())
    }

    @Test fun movedDeadlineRemindsAgain() {
        val hw = item("a", NOW + 5 * H)
        val first = Reminders.dueAlerts(listOf(hw), settings, emptySet(), NOW)
        val sent = first.single().markKeys.toSet()

        val moved = hw.copy(dueAt = NOW + 5 * H + 3600)
        val again = Reminders.dueAlerts(listOf(moved), settings, sent, NOW)
        assertEquals(1, again.size)
    }

    @Test fun disabledSwitchProducesNoAlerts() {
        val hw = item("a", NOW + 30 * 60)
        assertTrue(Reminders.dueAlerts(listOf(hw), settings.copy(remindersEnabled = false), emptySet(), NOW).isEmpty())
    }

    @Test fun pruneDropsExpiredKeys() {
        val keys = setOf("old@${NOW - 7200}@1", "fresh@${NOW + 3600}@6")
        assertEquals(setOf("fresh@${NOW + 3600}@6"), Reminders.pruneSentKeys(keys, NOW))
    }
}
