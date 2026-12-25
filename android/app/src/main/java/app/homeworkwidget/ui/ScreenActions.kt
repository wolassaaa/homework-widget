package app.homeworkwidget.ui

import app.homeworkwidget.core.Item
import app.homeworkwidget.core.ListFilter

/** Everything the two pages can ask for. MainActivity does the work; screenshot tests pass a no-op. */
interface ScreenActions {
    fun openSettings()
    fun openList()
    fun openAnalytics() = Unit
    fun openWidgets() = Unit
    fun refresh()
    fun open(url: String)
    fun schoolLogin()
    fun saveToken(token: String)
    fun saveKeywords(text: String)
    fun setDemo(on: Boolean)
    fun openAppSettings()
    /** Asks the launcher to place a widget: "list" (4×2), "next" (2×2), "strip" (4×1), "large" (4×4), or "exams" (2×2). */
    fun addWidget(kind: String)
    fun setLanguage(language: String) = Unit
    fun setGpaScale(scale: String) = Unit
    fun setShowGrades(on: Boolean) = Unit
    fun toggleHideGradeCourse(course: String) = Unit
    fun inspectPermissions() = Unit
    fun dismissPermissions() = Unit
    fun copyPermissionsSummary() = Unit
    fun openWidgetGuide()
    fun dismissWidgetGuide()
    fun setSearch(query: String)
    fun setFilter(filter: ListFilter)
    fun selectItem(item: Item)
    fun dismissItem()
    /** status: "submitted" | "not_submitted" | "hidden" | null (clear manual override). */
    fun setItemOverride(itemId: String, status: String?)
    fun setHideLateSubmissions(on: Boolean)
    fun setRemindersEnabled(on: Boolean)
    fun requestNotificationPermission()
    fun requestIgnoreBatteryOptimizations()
    fun sendTestReminder()
}
