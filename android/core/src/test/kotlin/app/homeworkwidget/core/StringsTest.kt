package app.homeworkwidget.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class StringsTest {
    private val hk = ZoneId.of("Asia/Hong_Kong")
    private val cjk = Regex("[\\u4e00-\\u9fff\\u3000-\\u303f\\uff01-\\uff5e]")

    @Test fun chineseOnlyWhenThePhoneLanguageIsChinese() {
        for (tag in listOf("zh", "zh-CN", "zh-Hans", "ZH-cn")) assertSame(tag, Strings.CHINESE, Strings.forLanguage(tag))
        for (tag in listOf("zh-HK", "zh-TW", "zh-Hant", "zh-Hant-TW", "zh-MO")) assertSame(tag, Strings.TRADITIONAL, Strings.forLanguage(tag))
        for (tag in listOf("en", "en-US", "en-HK", "ja-JP", "", null)) assertSame(tag.toString(), Strings.ENGLISH, Strings.forLanguage(tag))
    }

    @Test fun englishRemainingText() {
        val en = Strings.ENGLISH
        assertEquals("45 min", Present.formatRemaining(NOW + 45 * 60, NOW, en))
        assertEquals("5 h", Present.formatRemaining(NOW + 5 * H, NOW, en))
        assertEquals("1 d 6 h", Present.formatRemaining(NOW + D + 6 * H, NOW, en))
        assertEquals("4 d", Present.formatRemaining(NOW + 4 * D + 3 * H, NOW, en))
        assertEquals("2 h overdue", Present.formatRemaining(NOW - 2 * H, NOW, en))
        assertEquals("3 d overdue", Present.formatRemaining(NOW - 3 * D, NOW, en))
        assertEquals("10 min overdue", Present.formatRemaining(NOW - 10 * 60, NOW, en))
    }

    @Test fun englishWidgetRowsAndStaleLabel() {
        val exam = Item("e", "quiz", "exam", "Midterm", "MATH2205", "Linear Algebra", NOW + 3 * D, "not_submitted", "$SITE/mod/quiz/view.php?id=2")
        val unknown = Item("u", "workshop", "assignment", "Peer review", "MATH2205", "Linear Algebra", NOW + 2 * D, "unknown", "$SITE/mod/workshop/view.php?id=3")
        val undated = Item("n", "assign", "assignment", "Essay", "COMP3015", "Databases", null, "not_submitted", "$SITE/mod/assign/view.php?id=4")
        val model = widgetModel(true, StoredState("ok", null), Snapshot(NOW - 2 * H, listOf(exam, unknown, undated)), NOW, hk, Strings.ENGLISH) as WidgetModel.Items
        assertEquals(listOf("MATH2205 · Status unknown", "MATH2205 · Exam", "COMP3015"), model.rows.map { it.meta })
        assertEquals("No date", model.rows.last().remaining)
        assertEquals("Data from 14:00", model.staleLabel)
        val older = widgetModel(true, StoredState("ok", null), Snapshot(NOW - 2 * D, listOf(exam)), NOW, hk, Strings.ENGLISH) as WidgetModel.Items
        assertEquals("Data from 12/14 16:00", older.staleLabel)
    }

    @Test fun countsInBothLanguages() {
        assertEquals("3 left", Strings.ENGLISH.leftCount(3))
        assertEquals("3 项没交", Strings.CHINESE.leftCount(3))
        assertEquals("2 more to hand in", Strings.ENGLISH.moreLeft(2))
        assertEquals("还有 2 项没交", Strings.CHINESE.moreLeft(2))
        assertEquals("Quiz", Strings.ENGLISH.kind("quiz"))
        assertEquals("Assignment", Strings.ENGLISH.kind("anything"))
    }

    @Test fun everyTextExistsInBothLanguagesAndEnglishHasNoChinese() {
        val nativeLanguageNames = setOf("getLangZhHans", "getLangZhHant")
        val getters = Strings::class.java.methods.filter { it.parameterCount == 0 && it.returnType == String::class.java && it.name.startsWith("get") }
        assert(getters.size > 30) { "only ${getters.size} texts" }
        for (g in getters) {
            val zh = g.invoke(Strings.CHINESE) as String
            val hant = g.invoke(Strings.TRADITIONAL) as String
            val en = g.invoke(Strings.ENGLISH) as String
            assert(zh.isNotBlank()) { "${g.name} zh" }
            assert(hant.isNotBlank()) { "${g.name} hant" }
            assert(en.isNotBlank()) { "${g.name} en" }
            if (g.name !in nativeLanguageNames) {
                assertFalse("${g.name}: $en", cjk.containsMatchIn(en))
            }
        }
        assertFalse(cjk.containsMatchIn(Strings.ENGLISH.tokenLog("1/2 03:04", "—", null)))
        assertFalse(cjk.containsMatchIn(Strings.ENGLISH.fetchedAt("1/2 03:04")))
    }

    @Test
    fun widgetPlacementHelpNamesTheHonorPathInBothLanguages() {
        assertTrue(Strings.CHINESE.widgetHelp.contains("经典小工具"))
        assertTrue(Strings.ENGLISH.widgetHelp.contains("Classic widgets"))
        assertTrue(Strings.CHINESE.addListWidget.contains("4×2"))
        assertTrue(Strings.ENGLISH.addNextWidget.contains("2×2"))
        assertTrue(Strings.CHINESE.loginNoReturnHelp.contains("手动粘贴"))
        assertTrue(Strings.ENGLISH.pinUnsupported.isNotBlank())
    }
}
