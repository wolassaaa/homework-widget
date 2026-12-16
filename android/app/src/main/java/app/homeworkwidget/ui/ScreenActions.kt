package app.homeworkwidget.ui

/** Everything the two pages can ask for. MainActivity does the work; screenshot tests pass a no-op. */
interface ScreenActions {
    fun openSettings()
    fun openList()
    fun refresh()
    fun open(url: String)
    fun schoolLogin()
    fun saveToken(token: String)
    fun saveKeywords(text: String)
    fun setDemo(on: Boolean)
    fun openAppSettings()
}
