package app.homeworkwidget.ui

import android.content.Context
import app.homeworkwidget.core.Strings

/** The words for the language Android uses for this app (the phone's language, or a per-app choice). */
fun Context.strings(): Strings = Strings.forLanguage(resources.configuration.locales[0].toLanguageTag())
