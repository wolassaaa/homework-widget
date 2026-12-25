package app.homeworkwidget.ui

import android.content.Context
import app.homeworkwidget.core.Strings
import app.homeworkwidget.data.AppGraph

/** The words for the chosen in-app language, or Android's locale when set to "system". */
fun Context.strings(): Strings {
    val pref = runCatching { AppGraph.store(this).getSettings().language }.getOrDefault("system")
    val tag = if (pref == "system" || pref.isBlank()) resources.configuration.locales[0].toLanguageTag() else pref
    return Strings.forLanguage(tag)
}
