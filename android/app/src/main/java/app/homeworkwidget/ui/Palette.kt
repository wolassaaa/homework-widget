package app.homeworkwidget.ui

import androidx.compose.ui.graphics.Color

/** Spec §8.4: fixed colours shared with the Windows widget (seal red, amber, exam purple, done green). */
object Palette {
    val Red = Color(0xFFA32D2D)
    val Amber = Color(0xFF854F0B)
    val Purple = Color(0xFF534AB7)
    val Green = Color(0xFF3B6D11)

    val BgLight = Color(0xFFF4EFEC)
    val BgDark = Color(0xFF1A1513)
    val CardLight = Color(0xFFFFF8F5)
    val CardDark = Color(0xFF2A2220)
    val TextLight = Color(0xFF231A17)
    val TextDark = Color(0xFFF3ECE8)
    val MutedLight = Color(0xFF6E625D)
    val MutedDark = Color(0xFFB5A9A3)

    val RedOnDark = Color(0xFFF09595)
    val AmberOnDark = Color(0xFFEF9F27)
    val PurpleOnDark = Color(0xFFAFA9EC)
    val GreenOnDark = Color(0xFF97C459)

    /** Countdown pill (background, text) per urgency, light then dark. */
    fun pill(urgency: String, dark: Boolean): Pair<Color, Color> = when (urgency) {
        "red" -> if (dark) Color(0xFF4A1B1B) to Color(0xFFF7C1C1) else Color(0xFFFCEBEB) to Color(0xFF791F1F)
        "amber" -> if (dark) Color(0xFF412402) to Color(0xFFFAC775) else Color(0xFFFAEEDA) to Color(0xFF633806)
        "done" -> Color.Transparent to (if (dark) MutedDark else MutedLight)
        else -> if (dark) Color(0xFF3A302C) to Color(0xFFE0D6D1) else Color(0xFFEDE6E2) to Color(0xFF4A3F3A)
    }
}
