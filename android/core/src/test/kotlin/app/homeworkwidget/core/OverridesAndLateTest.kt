package app.homeworkwidget.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class OverridesAndLateTest {
    private val hk = ZoneId.of("Asia/Hong_Kong")

    private val normal = Item("assign:1", "assign", "assignment", "Case Study 1 Report Submission", "SCIE1006", "Science", null, "submitted", "$SITE/mod/assign/view.php?id=1")
    private val lateMatched = Item("turnitintooltwo:2", "turnitintooltwo", "assignment", "Case Study 1 Report Late Submission (will be penalised)", "SCIE1006", "Science", null, "unknown", "$SITE/mod/turnitintooltwo/view.php?id=2")
    private val lateStandalone = Item("assign:3", "assign", "assignment", "Lab 3 Late Submission (will be penalised)", "SCIE1006", "Science", null, "not_submitted", "$SITE/mod/assign/view.php?id=3")
    private val htmlTitle = Item("quiz:4", "quiz", "quiz", "Honor Declaration &amp; Acknowledgement", "UCLC1008", "English", NOW + 2 * D, "not_submitted", "$SITE/mod/quiz/view.php?id=4")

    @Test fun decodesHtmlEntitiesInTitles() {
        assertEquals("Honor Declaration & Acknowledgement", Present.decodeHtmlEntities("Honor Declaration &amp; Acknowledgement"))
        val snap = Snapshot(NOW, listOf(htmlTitle))
        val view = listViewState(snap)
        assertEquals("Honor Declaration & Acknowledgement", view.groups.single().items.single().title)
    }

    @Test fun hidesLateSubmissionsByDefaultAndHidesMatchedEvenWhenSwitchIsOff() {
        val snap = Snapshot(NOW, listOf(normal, lateMatched, lateStandalone, htmlTitle))
        // Default: hideLateSubmissions = true
        val defaultView = listViewState(snap, Settings(hideLateSubmissions = true))
        assertEquals(ListCounts(all = 2, pending = 1, submitted = 1, hidden = 2), defaultView.counts)
        assertEquals(listOf("turnitintooltwo:2", "assign:3"), listViewState(snap, Settings(hideLateSubmissions = true), ListFilter.HIDDEN).groups.flatMap { it.items }.map { it.id })

        // Switch off: standalone late item comes back, but matched late item stays hidden because normal is submitted
        val offSettings = Settings(hideLateSubmissions = false)
        val offView = listViewState(snap, offSettings)
        assertEquals(ListCounts(all = 3, pending = 2, submitted = 1, hidden = 1), offView.counts)
        assertEquals(listOf("turnitintooltwo:2"), listViewState(snap, offSettings, ListFilter.HIDDEN).groups.flatMap { it.items }.map { it.id })
    }

    @Test fun manualOverrideWinsForListAndWidget() {
        val snap = Snapshot(NOW, listOf(normal, lateStandalone, htmlTitle))
        val settings = Settings(
            overrides = mapOf(
                "quiz:4" to "submitted",
                "assign:3" to "not_submitted",
            ),
            hideLateSubmissions = true,
        )
        val pending = listViewState(snap, settings, ListFilter.PENDING).groups.flatMap { it.items }
        assertEquals(listOf("assign:3"), pending.map { it.id })

        val widget = widgetModel(true, StoredState("ok", null), snap, NOW, hk, Strings.CHINESE, settings) as WidgetModel.Items
        assertEquals(1, widget.pending)
        assertEquals(listOf("Lab 3 Late Submission (will be penalised)"), widget.rows.map { it.title })
    }

    @Test fun searchAndStatusFilterWorkTogether() {
        val snap = Snapshot(NOW, listOf(normal, lateMatched, lateStandalone, htmlTitle))
        val settings = Settings(hideLateSubmissions = true)
        val found = listViewState(snap, settings, ListFilter.ALL, query = "declaration").groups.flatMap { it.items }
        assertEquals(listOf("quiz:4"), found.map { it.id })

        val hiddenSearch = listViewState(snap, settings, ListFilter.HIDDEN, query = "lab 3").groups.flatMap { it.items }
        assertEquals(listOf("assign:3"), hiddenSearch.map { it.id })
    }

    @Test fun widgetReturnsAllDoneWhenOnlyHiddenItemsRemain() {
        val snap = Snapshot(NOW, listOf(lateStandalone))
        val model = widgetModel(true, StoredState("ok", null), snap, NOW, hk, Strings.CHINESE, Settings(hideLateSubmissions = true))
        assertTrue(model is WidgetModel.AllDone)
        assertFalse(Present.isPending(lateStandalone.copy(status = "hidden")))
    }
}
