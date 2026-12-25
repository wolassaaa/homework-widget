package app.homeworkwidget.ui

import androidx.compose.ui.graphics.Color

/** Classic Material Design 3 tonal palette (Google Blue primary + semantic error/amber/purple/green containers). */
object Palette {
    val Primary = Color(0xFF1A73E8)
    val PrimaryOnDark = Color(0xFF8AB4F8)

    val Red = Color(0xFFC5221F)
    val Amber = Color(0xFFB06000)
    val Purple = Color(0xFF7627BB)
    val Green = Color(0xFF137333)

    val BgLight = Color(0xFFF3F6FB)
    val BgDark = Color(0xFF12151B)
    val CardLight = Color(0xFFFFFFFF)
    val CardDark = Color(0xFF1E222B)
    val TileLight = Color(0xFFEFF3FA)
    val TileDark = Color(0xFF282D38)
    val DividerLight = Color(0xFFE0E5EE)
    val DividerDark = Color(0xFF313744)

    val TextLight = Color(0xFF1F1F1F)
    val TextDark = Color(0xFFE8EAED)
    val MutedLight = Color(0xFF5F6368)
    val MutedDark = Color(0xFF9AA0A6)

    val RedOnDark = Color(0xFFF28B82)
    val AmberOnDark = Color(0xFFFDD663)
    val PurpleOnDark = Color(0xFFD7AEFB)
    val GreenOnDark = Color(0xFF81C995)

    /** Classic Material 3 tonal pill (container, onContainer) per urgency, light then dark. */
    fun pill(urgency: String, dark: Boolean): Pair<Color, Color> = when (urgency) {
        "red" -> if (dark) Color(0xFF471E1D) to Color(0xFFF6AEA9) else Color(0xFFFCE8E6) to Color(0xFFA50E0E)
        "amber" -> if (dark) Color(0xFF423111) to Color(0xFFFDD663) else Color(0xFFFEF7E0) to Color(0xFF8F4E00)
        "done" -> Color.Transparent to (if (dark) MutedDark else MutedLight)
        else -> if (dark) Color(0xFF1D2C44) to Color(0xFF8AB4F8) else Color(0xFFE8F0FE) to Color(0xFF1967D2)
    }
}
